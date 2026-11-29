package sk.fold.launcher

import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import sk.fold.launcher.data.HomeItem
import sk.fold.launcher.data.ItemType
import sk.fold.launcher.data.Store
import sk.fold.launcher.data.Widgets
import sk.fold.launcher.ui.FoldTheme
import sk.fold.launcher.ui.LauncherRoot
import sk.fold.launcher.ui.LauncherUi

class MainActivity : ComponentActivity() {
    var ui: LauncherUi? = null
    private var pendingWidget: Pair<Int, AppWidgetProviderInfo>? = null
    /** true = práve pridávaný widget ide do feedu, nie na plochu. */
    var widgetToFeed = false

    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val p = pendingWidget ?: return@registerForActivityResult
        if (r.resultCode == RESULT_OK) configureOrPlace(p.first, p.second)
        else { Widgets.delete(p.first); pendingWidget = null }
    }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(Store.exportJson().toByteArray()) }
            toast("Záloha uložená")
        }.onFailure { toast("Zálohu sa nepodarilo uložiť") }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
            val old = text?.let { Store.importJson(it) }
            if (old == null) toast("Súbor nie je platná záloha")
            else { old.forEach { Widgets.delete(it) }; toast("Obnovené (widgety treba pridať znova)") }
        }
    }

    private val locationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) lifecycleScope.launch { sk.fold.launcher.data.Weather.refresh(this@MainActivity, force = true) }
        else toast("Bez polohy zadaj mesto v nastaveniach hodín")
        ui?.let { it.resumeTick++ }
        // po návrate z inej aplikácie nesmie klávesnica ostať na ploche
        ui?.let { if (!it.drawerOpen && it.sheet == null) it.hideKeyboard() }
    }

    private val calendarLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        ui?.let { it.resumeTick++ }
    }

    private val beamImageLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val land = beamPickLand
            val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { sk.fold.launcher.wall.BeamImage.importAndDetect(this@MainActivity, uri, land) }
            if (r != null) {
                Store.editSettings {
                    if (land) it.copy(beamLDir = r.dir, beamLPeriod = r.period, beamLPhase = r.phase, beamLBands = r.bands, beamShift = 0f)
                    else it.copy(beamDir = r.dir, beamPeriod = r.period, beamPhase = r.phase, beamShift = 0f, beamBands = r.bands)
                }
                toast("Obrázok uložený – drážky nájdené")
            } else toast("Obrázok uložený, drážky sa nenašli – doladíš ich posuvníkmi")
            ui?.let { it.resumeTick++ }
        }
    }

    private var beamPickLand = false

    fun pickBeamImage(land: Boolean = false) = run { beamPickLand = land }.let { beamImageLauncher.launch(
        androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    ) }

    fun requestCalendar() = calendarLauncher.launch(android.Manifest.permission.READ_CALENDAR)

    fun requestLocation() = locationLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        ui?.resumeTick = (ui?.resumeTick ?: 0) + 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        sk.fold.launcher.data.Badges.rebind(this)
        setContent {
            val settings by Store.settings.collectAsState()
            val state = remember { LauncherUi(this) }
            ui = state
            FoldTheme(settings) { LauncherRoot(state) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sk.fold.launcher.data.Diag.log("onNewIntent action=${intent.action} cat=${intent.categories} flags=0x${Integer.toHexString(intent.flags)}")
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) ui?.home()
    }

    override fun onStart() {
        super.onStart()
        sk.fold.launcher.data.Diag.log("onStart")
        runCatching { Widgets.host.startListening() }
    }

    override fun onStop() {
        super.onStop()
        sk.fold.launcher.data.Diag.log("onStop")
        runCatching { Widgets.host.stopListening() }
    }

    override fun onResume() {
        super.onResume()
        sk.fold.launcher.data.Diag.log("onResume")
        ui?.let { it.resumeTick++ }
        sk.fold.launcher.data.Badges.rebind(this)
    }

    override fun onPause() {
        super.onPause()
        ui?.fixStuckDrawer(force = true)
        sk.fold.launcher.data.Diag.log("onPause")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // stratené/získané zameranie (horná lišta, iná aplikácia) môže prerušiť ťahanie zoznamu
        ui?.fixStuckDrawer(force = true)
        // po získaní zamerania znova skontrolovať klávesnicu (strážca v Root)
        if (hasFocus) ui?.let { it.resumeTick++ }
        sk.fold.launcher.data.Diag.log("okno zameranie=$hasFocus, zameraný view=${currentFocus?.javaClass?.simpleName}")
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        ui?.fingerDown = ev.actionMasked != android.view.MotionEvent.ACTION_UP && ev.actionMasked != android.view.MotionEvent.ACTION_CANCEL
        // Systémové gesto „domov“ (potiahnutie zdola z inej aplikácie) pošle launcheru začiatok ťahu a potom ho zruší.
        // Ťah zoznamu by tak ostal nedokončený – po zrušení ho hneď dorovnáme.
        if (ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
            window.decorView.postDelayed({ ui?.fixStuckDrawer(force = true) }, 60)
        }
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> sk.fold.launcher.data.Diag.log("dotyk DOLE x=${ev.x.toInt()} y=${ev.y.toInt()}")
            android.view.MotionEvent.ACTION_UP -> sk.fold.launcher.data.Diag.log("dotyk HORE x=${ev.x.toInt()} y=${ev.y.toInt()}")
            android.view.MotionEvent.ACTION_CANCEL -> sk.fold.launcher.data.Diag.log("dotyk ZRUŠENÝ")
        }
        return super.dispatchTouchEvent(ev)
    }

    fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    fun isDefaultLauncher(): Boolean =
        runCatching { getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME) }.getOrDefault(false)

    fun requestDefaultLauncher() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            runCatching { roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                .onFailure { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        } else runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
    }

    fun exportBackup() = exportLauncher.launch("fold-launcher-zaloha.json")
    fun importBackup() = importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))

    // ---------- pridávanie widgetu ----------

    fun startAddWidget(info: AppWidgetProviderInfo) {
        val id = Widgets.host.allocateAppWidgetId()
        pendingWidget = id to info
        val ok = runCatching { Widgets.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)
        if (ok) configureOrPlace(id, info)
        else bindLauncher.launch(
            Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        )
    }

    private fun configureOrPlace(id: Int, info: AppWidgetProviderInfo) {
        val optional = (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        if (info.configure != null && !optional) {
            try {
                Widgets.host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null)
                return
            } catch (e: Exception) {
                // niektoré widgety konfiguráciu nespustia – pridáme ho rovno
            }
        }
        place(id, info)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CONFIG) {
            val p = pendingWidget ?: return
            if (resultCode == RESULT_OK) place(p.first, p.second)
            else { Widgets.delete(p.first); pendingWidget = null }
        }
    }

    private fun place(id: Int, info: AppWidgetProviderInfo) {
        pendingWidget = null
        if (widgetToFeed) {
            widgetToFeed = false
            Store.addFeed(id, (info.minHeight / resources.displayMetrics.density + 24f).coerceAtLeast(140f))
            return
        }
        val screen = ui?.screen ?: Store.lastScreen
        val (w, h) = Widgets.span(screen, info, resources.displayMetrics.density)
        val page = Store.add(screen, HomeItem(Store.newId(), ItemType.WIDGET, Store.lastPage, 0, 0, w, h, widgetId = id))
        ui?.showPage(page)
    }

    companion object { const val REQ_CONFIG = 4711 }
}
