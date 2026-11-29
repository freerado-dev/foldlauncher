package sk.fold.launcher.ui

import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sk.fold.launcher.MainActivity
import sk.fold.launcher.data.Apps
import sk.fold.launcher.data.GestureAction
import sk.fold.launcher.data.HomeItem
import sk.fold.launcher.data.ItemType
import sk.fold.launcher.data.Screen
import sk.fold.launcher.data.Store
import sk.fold.launcher.data.SysActions
import sk.fold.launcher.data.Widgets

sealed interface Sheet {
    data object Widgets : Sheet
    data object AddApps : Sheet
    data object Settings : Sheet
    data object Favorites : Sheet
    data class Folder(val id: Long) : Sheet
    data class FolderApps(val id: Long) : Sheet
    data class Rename(val key: String) : Sheet
    data class RenameItem(val id: Long) : Sheet
    data object RemovePage : Sheet
    data object ClockSettings : Sheet
    data object AssistantSettings : Sheet
    data object Agenda : Sheet
    data object FeedWidgets : Sheet
    data class FavFolder(val id: String) : Sheet
    data class FavFolderApps(val id: String) : Sheet
    data class RenameFavFolder(val id: String) : Sheet
}

/** Stav používateľského rozhrania launchera. */
class LauncherUi(val activity: MainActivity) {
    var screen by mutableStateOf(Screen.COVER)
    var drawerOpen by mutableStateOf(false)
    var searchFocus by mutableStateOf(false)
    var editMode by mutableStateOf(false)
    var selectedId by mutableStateOf<Long?>(null)
    var sheet by mutableStateOf<Sheet?>(null)
    var page by mutableIntStateOf(0)
    var requestPage by mutableStateOf<Int?>(null)
    var homeSignal by mutableIntStateOf(0)
    var resumeTick by mutableIntStateOf(0)
    var homeScale by mutableFloatStateOf(1f)
    /** true, keď je zobrazený feed (svetlé pozadie → tmavé ikony v stavovom riadku). */
    var feedVisible by mutableStateOf(false)
    var cellW by mutableFloatStateOf(70f)
    var cellH by mutableFloatStateOf(70f)

    fun showPage(p: Int) { requestPage = p }

    /** 0 = zatvorený, 1 = otvorený zoznam aplikácií. Riadi sa prstom aj pružinou. */
    val drawerAnim = Animatable(0f)

    /** Rozsah z kompozície – obsahuje hodiny snímok potrebné pre animácie. */
    var scope: CoroutineScope? = null

    /** true, kým prst ťahá zoznam aplikácií (a krátko po tom). */
    var dragging by mutableStateOf(false)
    private var lastDrag = 0L
    /** Prst je práve na displeji (nastavuje MainActivity). */
    @Volatile var fingerDown = false
    // Generácia: oneskorené „snapTo“ z ťahania nesmú prepísať novšiu animáciu (inak zoznam ostane visieť napr. na 3 %).
    @Volatile private var gen = 0

    private fun animateDrawer(target: Float, velocity: Float) {
        gen++
        dragging = false
        val sc = scope
        if (sc == null) {
            activity.lifecycleScope.launch { runCatching { drawerAnim.snapTo(target) } }
            return
        }
        val spec = spring<Float>(dampingRatio = 0.82f, stiffness = Store.settings.value.animSpeed.stiffness)
        sc.launch {
            try {
                drawerAnim.animateTo(target, spec, velocity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                drawerAnim.snapTo(target)
            }
        }
    }

    fun openDrawer(search: Boolean = false, velocity: Float = 0f) {
        sk.fold.launcher.data.Diag.log("otváram zoznam aplikácií (hľadanie=$search)")
        searchFocus = search
        drawerOpen = true
        animateDrawer(1f, velocity)
    }

    /** Skryje klávesnicu na úrovni okna (oboma spôsobmi – niektoré klávesnice reagujú len na jeden). */
    fun hideKeyboard() {
        runCatching {
            androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        runCatching {
            val imm = activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
    }

    fun closeDrawer(velocity: Float = 0f) {
        if (!drawerOpen && drawerAnim.value == 0f) return
        sk.fold.launcher.data.Diag.log("zatváram zoznam aplikácií")
        drawerOpen = false
        searchFocus = false
        hideKeyboard()
        animateDrawer(0f, velocity)
    }

    /** Ťahanie prstom – progres 0..1. */
    fun dragDrawer(p: Float) {
        val sc = scope ?: activity.lifecycleScope
        dragging = true
        lastDrag = android.os.SystemClock.uptimeMillis()
        val g = gen
        sc.launch { if (g == gen) runCatching { drawerAnim.snapTo(p.coerceIn(0f, 1f)) } }
    }

    /**
     * Poistka: ak ťahanie skončilo bez pustenia prsta (napr. ho prerušila horná lišta alebo iné okno),
     * zoznam by ostal neviditeľne „visieť“ nad plochou a chytal by dotyky. Vtedy ho dorovnáme.
     */
    fun fixStuckDrawer(force: Boolean = false) {
        if (drawerAnim.isRunning) return
        val idle = force || (!fingerDown && android.os.SystemClock.uptimeMillis() - lastDrag > 600)
        if (!idle) return
        val v = drawerAnim.value
        if (!drawerOpen && (v != 0f || dragging)) {
            sk.fold.launcher.data.Diag.log("oprava zaseknutého zoznamu (hodnota=$v)")
            if (v > 0.4f && !force) openDrawer() else animateDrawer(0f, 0f)
        } else if (drawerOpen && v < 0.999f && dragging) {
            animateDrawer(1f, 0f)
        }
    }

    /** Pustenie prsta – rozhodne podľa polohy a rýchlosti (rýchlosť v progrese za sekundu, + = otvárať). */
    fun settleDrawer(velocity: Float) {
        val open = if (kotlin.math.abs(velocity) > 1.2f) velocity > 0 else drawerAnim.value > 0.4f
        if (open) openDrawer(velocity = velocity) else closeDrawer(velocity = velocity)
    }

    fun startEdit(select: Long? = null) {
        if (Store.settings.value.lockLayout) {
            activity.toast("Rozloženie je zamknuté (Nastavenia → Plocha)")
            return
        }
        editMode = true
        selectedId = select
    }

    fun stopEdit() {
        editMode = false
        selectedId = null
    }

    fun back() {
        when {
            sheet != null -> sheet = null
            drawerOpen -> closeDrawer()
            editMode -> stopEdit()
            // Gesto späť na inej stránke alebo vo feede vráti na hlavnú stránku.
            else -> homeSignal++
        }
    }

    fun home() {
        if (sheet != null || drawerOpen || editMode) {
            sheet = null; closeDrawer(); stopEdit()
        } else homeSignal++
    }

    fun gesture(a: GestureAction) {
        when (a) {
            GestureAction.NONE -> {}
            GestureAction.DRAWER -> openDrawer()
            GestureAction.SEARCH -> openDrawer(search = true)
            GestureAction.NOTIFICATIONS -> SysActions.expand(activity, false)
            GestureAction.QUICK_SETTINGS -> SysActions.expand(activity, true)
            GestureAction.LOCK -> SysActions.lock(activity)
            GestureAction.EDIT -> startEdit()
            GestureAction.SETTINGS -> sheet = Sheet.Settings
            GestureAction.VOICE -> openAssistant()
        }
    }

    fun tap(item: HomeItem) {
        when (item.type) {
            ItemType.APP -> Apps.find(item.app)?.let { Apps.launch(activity, it) }
                ?: activity.toast("Aplikácia nie je nainštalovaná")
            ItemType.SHORTCUT -> {
                val u = Apps.userFor(item.serial)
                if (u != null && item.pkg != null && item.shortcutId != null) Apps.startShortcut(activity, item.pkg, item.shortcutId, u)
            }
            ItemType.FOLDER -> sheet = Sheet.Folder(item.id)
            ItemType.CLOCK -> openClock()
            ItemType.SEARCH -> openDrawer(search = true)
            ItemType.ASSISTANT, ItemType.HOLO_RING -> openAssistant()
            else -> {}
        }
    }

    /** Spustí zvoleného hlasového asistenta, inak predvoleného asistenta systému. */
    fun openAssistant() {
        val k = Store.settings.value.assistantKey
        if (k.isNotEmpty() && Apps.launchKey(activity, k)) return
        for (action in listOf(Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST, "android.speech.action.VOICE_SEARCH_HANDS_FREE")) {
            if (runCatching { activity.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
        activity.toast("Nenašiel sa žiadny hlasový asistent")
    }

    fun openClock() {
        val k = Store.settings.value.clockApp
        if (k.isNotEmpty() && Apps.launchKey(activity, k)) return
        runCatching {
            activity.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openWeather() {
        val s = Store.settings.value
        if (s.weatherApp.isNotEmpty() && Apps.launchKey(activity, s.weatherApp)) return
        val place = sk.fold.launcher.data.Weather.state.value?.place?.takeIf { it.isNotBlank() } ?: s.weatherCity
        val q = android.net.Uri.encode("počasie $place".trim())
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$q"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // ---------- pridávanie ----------

    fun addApp(key: String) {
        Store.lastPage = page
        showPage(Store.addApp(screen, key, page))
    }

    fun addElement(type: ItemType) {
        Store.lastPage = page
        val (w, h) = Store.defaultSpan(screen, type)
        val item = HomeItem(Store.newId(), type, page, 0, 0, w, h, label = if (type == ItemType.FOLDER) "Priečinok" else null)
        showPage(Store.add(screen, item, page))
        if (type == ItemType.FOLDER) sheet = Sheet.FolderApps(item.id)
    }

    /** Listovanie stránok plochy (nastaví HomeScreen) – volá ho aj widget pri vodorovnom potiahnutí. */
    var swipePage: ((Int) -> Unit)? = null

    fun addFeedWidget(info: android.appwidget.AppWidgetProviderInfo) {
        sheet = null
        activity.widgetToFeed = true
        activity.startAddWidget(info)
    }

    fun addWidget(info: android.appwidget.AppWidgetProviderInfo) {
        activity.widgetToFeed = false
        Store.lastPage = page
        sheet = null
        activity.startAddWidget(info)
    }

    fun pinShortcut(sc: android.content.pm.ShortcutInfo) {
        if (!Apps.pinShortcut(sc)) { activity.toast("Skratku sa nepodarilo pripnúť – nastav Fold Launcher ako predvolený"); return }
        Store.lastPage = page
        val (w, h) = Store.appSpan(screen)
        showPage(Store.add(screen, HomeItem(Store.newId(), ItemType.SHORTCUT, page, 0, 0, w, h,
            shortcutId = sc.id, pkg = sc.`package`, serial = Apps.serialOf(sc.userHandle), label = sc.shortLabel?.toString()), page))
    }

    /** Ikona pustená na inú ikonu → nový priečinok (s výzvou na názov), na priečinok → pridá sa doň. */
    fun dropIntoFolder(dragged: HomeItem, target: HomeItem) {
        val app = dragged.app ?: return
        if (target.type == ItemType.FOLDER) {
            Store.editLayout(screen) { l -> l.remove(dragged.id).update(target.id) { f -> f.copy(apps = (f.apps + app).distinct()) } }
            activity.toast("Pridané do priečinka ${target.label ?: ""}".trim())
        } else {
            val id = Store.newId()
            val folder = HomeItem(id, ItemType.FOLDER, target.page, target.x, target.y, target.w, target.h,
                label = "Priečinok", apps = listOfNotNull(target.app, app).distinct())
            Store.editLayout(screen) { l -> l.remove(dragged.id).remove(target.id).let { it.copy(items = it.items + folder) } }
            selectedId = id
            sheet = Sheet.RenameItem(id)
        }
    }

    /** Zapne plávajúce tlačidlo asistenta na aktuálnej stránke. */
    fun enableFloatingAssistant() {
        Store.editSettings {
            if (screen.isCover) it.copy(floatAssist = true, floatCoverPage = page)
            else it.copy(floatAssist = true, floatInnerPage = page)
        }
    }

    fun enableFloatingRing() {
        Store.editSettings {
            if (screen.isCover) it.copy(floatRing = true, floatRingCoverPage = page)
            else it.copy(floatRing = true, floatRingInnerPage = page)
        }
    }

    fun remove(item: HomeItem) {
        if (item.type == ItemType.WIDGET) Widgets.release(item.widgetId, item.id)
        Store.editLayout(screen) { it.remove(item.id) }
        if (selectedId == item.id) selectedId = null
    }

    fun moveToPage(item: HomeItem, target: Int) {
        if (target < 0) return
        var ok = false
        Store.editLayout(screen) { l -> l.moveToPage(item.id, target)?.also { ok = true } ?: l }
        if (ok) showPage(target) else activity.toast("Na stránke nie je miesto")
    }
}
