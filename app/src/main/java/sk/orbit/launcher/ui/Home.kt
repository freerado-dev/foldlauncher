package sk.orbit.launcher.ui

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sk.orbit.launcher.App
import sk.orbit.launcher.data.Agenda
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.Device
import sk.orbit.launcher.data.Orb
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.Store
import sk.orbit.launcher.data.Sys
import sk.orbit.launcher.data.Weather
import sk.orbit.launcher.data.rememberBattery
import sk.orbit.launcher.data.rememberNow
import java.io.File

/** Udalosti z aktivity (stlačenie tlačidla Domov). */
object Bus {
    val home = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
}

private sealed class Ov {
    data object None : Ov()
    data object HomeMenu : Ov()
    data object Settings : Ov()
    class OrbMenu(val o: Orb) : Ov()
    class Edit(val o: Orb, val isNew: Boolean) : Ov()
    class Pick(val title: String, val multi: Boolean, val initial: List<String>, val onDone: (List<String>) -> Unit) : Ov()
    class AppMenu(val key: String, val folderId: String?) : Ov()
    class Crash(val text: String) : Ov()
}

@Composable
fun OrbitRoot() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val s by Store.settings.collectAsState()
    val orbs by Store.orbs.collectAsState()
    val history by Store.history.collectAsState()
    val apps by Apps.list.collectAsState()
    val weather by Weather.state.collectAsState()
    val events by Agenda.events.collectAsState()
    val acc = Accents.getOrElse(s.accent) { Accents[0] }

    // ---------- čas animácií (beží len keď je launcher viditeľný) ----------
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lstate by lifecycle.currentStateFlow.collectAsState()
    val visible = lstate.isAtLeast(Lifecycle.State.STARTED)
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { n ->
                var t = time.floatValue + ((n - last) / 1e9f).coerceAtMost(0.1f)
                if (t > 20000f) t -= 20000f
                time.floatValue = t
                last = n
            }
        }
    }

    // ---------- údaje ----------
    val now = rememberNow()
    val battery by rememberBattery()
    var stats by remember { mutableStateOf(Device.read(ctx)) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        var n = 0
        while (true) {
            stats = withContext(Dispatchers.IO) { Device.read(ctx) }
            if (n % 5 == 0) Agenda.refresh(ctx)
            Weather.refresh(ctx)
            n++
            delay(60_000)
        }
    }
    LaunchedEffect(s.city, s.weather) { Weather.refresh(ctx, force = true) }
    val galaxy = remember(s.particles) { Galaxy((1100 * s.particles).toInt().coerceAtLeast(200)) }

    // ---------- stav ----------
    var ov by remember { mutableStateOf<Ov>(Ov.None) }
    var folderId by remember { mutableStateOf<String?>(null) }
    val folder = orbs.firstOrNull { it.id == folderId && it.folder }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val drawer = remember { Animatable(0f) }
    val drawerShown by remember { derivedStateOf { drawer.value > 0.001f } }
    var heightPx by remember { mutableFloatStateOf(2000f) }

    LaunchedEffect(Unit) {
        val f = File(ctx.filesDir, App.CRASH_FILE)
        if (f.exists()) ov = Ov.Crash(runCatching { f.readText() }.getOrDefault(""))
    }

    fun dragDrawer(dy: Float) {
        scope.launch { drawer.snapTo((drawer.value - dy / heightPx).coerceIn(0f, 1f)) }
    }
    fun resetSearch() {
        query = ""
        focusManager.clearFocus()
        keyboard?.hide()
    }
    fun settle(v: Float) {
        scope.launch {
            val target = when {
                v < -900f -> 1f
                v > 900f -> 0f
                drawer.value > 0.4f -> 1f
                else -> 0f
            }
            if (target == 0f) resetSearch()
            drawer.animateTo(target, spring(dampingRatio = 0.86f, stiffness = 420f), initialVelocity = -v / heightPx)
        }
    }
    fun openDrawer(search: Boolean) {
        scope.launch {
            if (search) runCatching { focus.requestFocus() }
            drawer.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f))
            if (search) runCatching { focus.requestFocus(); keyboard?.show() }
        }
    }
    fun closeDrawer(instant: Boolean = false) {
        resetSearch()
        scope.launch { if (instant) drawer.snapTo(0f) else drawer.animateTo(0f, tween(260)) }
    }
    fun launch(key: String?) {
        Apps.launch(ctx, key)
        scope.launch {
            delay(350)
            if (drawer.value > 0f) closeDrawer(instant = true)
            folderId = null
        }
    }

    LaunchedEffect(Unit) {
        Bus.home.collect {
            ov = Ov.None
            folderId = null
            if (drawer.value > 0f) closeDrawer()
        }
    }

    // ---------- povolenia ----------
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { scope.launch { Agenda.refresh(ctx) } }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { scope.launch { Weather.refresh(ctx, true) } }
    val roleL = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val askCalendar = { calPerm.launch(android.Manifest.permission.READ_CALENDAR) }
    val askLocation = { locPerm.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION) }
    val makeDefault = {
        val rm = ctx.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            roleL.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            Unit
        }
    }

    val data = PanelData(now, battery, stats, weather, events, history, orbs, apps.size)

    val blocked by rememberUpdatedState(ov != Ov.None || folder != null)

    BackHandler(true) { }
    BackHandler(drawerShown) { closeDrawer() }
    BackHandler(folder != null) { folderId = null }

    CompositionLocalProvider(LocalAccent provides acc) {
        MaterialTheme(colorScheme = darkColorScheme(primary = acc)) {
            BoxWithConstraints(Modifier.fillMaxSize().background(H.Bg)) {
                val landscape = maxWidth > maxHeight * 1.05f
                val fullW = maxWidth
                heightPx = constraints.maxHeight.toFloat()
                SpaceBackground(time, acc, s.particles, Modifier.fillMaxSize())

                // ----- plocha -----
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = drawer.value
                            alpha = 1f - 0.45f * p
                            val k = 1f - 0.05f * p
                            scaleX = k; scaleY = k
                            renderEffect = if (p > 0.01f && Build.VERSION.SDK_INT >= 31) BlurEffect(28f * p * density, 28f * p * density, TileMode.Decal) else null
                        }
                        .pointerInput(Unit) {
                            val tracker = VelocityTracker()
                            var mode = 0
                            var total = 0f
                            detectVerticalDragGestures(
                                onDragStart = { mode = 0; total = 0f; tracker.resetTracking() },
                                onDragEnd = { if (mode == 1) settle(tracker.calculateVelocity().y) },
                                onDragCancel = { if (mode == 1) settle(0f) },
                            ) { change, dy ->
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (blocked) return@detectVerticalDragGestures
                                total += dy
                                if (mode == 0) mode = if (dy < 0) 1 else 2
                                if (mode == 1) { change.consume(); dragDrawer(dy) }
                                else if (mode == 2 && total > 70.dp.toPx()) { Sys.expandNotifications(ctx); mode = 3 }
                            }
                        }
                        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                ) {
                    val stage: @Composable (Modifier) -> Unit = { m ->
                        CenterStage(
                            m, orbs, folder, s, time, galaxy,
                            onOrb = { o -> if (o.folder) folderId = o.id else launch(o.app) },
                            onOrbLong = { o -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.OrbMenu(o) },
                            onCore = { openDrawer(false) },
                            onEmptyLong = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.HomeMenu },
                            onCloseFolder = { folderId = null },
                            onLaunch = { launch(it) },
                            onFolderAppLong = { k -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.AppMenu(k, folderId) },
                            onFolderAdd = {
                                val f = Store.orbs.value.firstOrNull { it.id == folderId }
                                if (f != null) ov = Ov.Pick("Aplikácie v priečinku", true, f.apps) { keys ->
                                    Store.orbs.value.firstOrNull { it.id == f.id }?.let { Store.saveOrb(it.copy(apps = keys)) }
                                    ov = Ov.None
                                }
                            },
                            onFolderEdit = { folder?.let { ov = Ov.Edit(it, false) } },
                        )
                    }
                    if (landscape) {
                        val panelW: Dp = (fullW * 0.24f).coerceIn(210.dp, 310.dp)
                        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) {
                            if (s.topBar) TopBar(s, data, time) { ov = Ov.Settings }
                            Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp)) {
                                if (s.leftPanel) {
                                    LeftPanel(s, data, time, Modifier.width(panelW).fillMaxHeight(), askCalendar)
                                    Spacer(Modifier.width(10.dp))
                                }
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    stage(Modifier.weight(1f).fillMaxWidth())
                                    if (s.bottomBar) {
                                        Spacer(Modifier.height(8.dp))
                                        SearchPill(time, Modifier.fillMaxWidth(), { openDrawer(true) }, { Sys.voice(ctx) })
                                    }
                                }
                                if (s.rightPanel) {
                                    Spacer(Modifier.width(10.dp))
                                    RightPanel(data, time, Modifier.width(panelW).fillMaxHeight())
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
                            if (s.topWidget) {
                                PortraitTop(s, data, time, Modifier.fillMaxWidth(), { ov = Ov.Settings }, askCalendar)
                                Spacer(Modifier.height(6.dp))
                            }
                            stage(Modifier.weight(1f).fillMaxWidth())
                            if (s.bottomWidget) {
                                Spacer(Modifier.height(6.dp))
                                PortraitBottom(data, time, Modifier.fillMaxWidth(), { openDrawer(true) }, { Sys.voice(ctx) })
                            }
                        }
                    }
                }

                // ----- zoznam aplikácií -----
                if (drawerShown) Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - drawer.value) * size.height }) {
                    AppDrawer(
                        drawer, heightPx, query, { query = it }, focus, s.holoIcons,
                        onDrag = { dragDrawer(it) }, onSettle = { settle(it) },
                        onLaunch = { a -> launch(a.key) },
                        onLong = { a -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.AppMenu(a.key, null) },
                    )
                }

                // ----- dialógy -----
                Overlays(ov, { ov = it }, orbs, askCalendar, askLocation, makeDefault, onOpenFolder = { folderId = it }, onLaunch = { launch(it) },
                    onDrawer = { openDrawer(false) })
            }
        }
    }
}

/** Stred plochy – orby a nad nimi okno otvoreného priečinka. */
@Composable
private fun CenterStage(
    modifier: Modifier, orbs: List<Orb>, folder: Orb?, s: Settings, time: FloatState, galaxy: Galaxy,
    onOrb: (Orb) -> Unit, onOrbLong: (Orb) -> Unit, onCore: () -> Unit, onEmptyLong: () -> Unit,
    onCloseFolder: () -> Unit, onLaunch: (String) -> Unit, onFolderAppLong: (String) -> Unit, onFolderAdd: () -> Unit, onFolderEdit: () -> Unit,
) {
    val blur = animateFloatAsState(if (folder != null) 1f else 0f, tween(320), label = "blur")
    var last by remember { mutableStateOf(folder) }
    if (folder != null) last = folder
    Box(modifier) {
        OrbitArea(
            orbs, s, time, galaxy,
            Modifier.fillMaxSize().graphicsLayer {
                val b = blur.value
                alpha = 1f - 0.55f * b
                renderEffect = if (b > 0.01f && Build.VERSION.SDK_INT >= 31) BlurEffect(18f * b * density, 18f * b * density, TileMode.Decal) else null
            },
            onOrb, onOrbLong, onCore, onEmptyLong,
        )
        if (orbs.isEmpty()) EmptyHint(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
        AnimatedVisibility(
            folder != null, Modifier.fillMaxSize(),
            enter = fadeIn(tween(220)) + scaleIn(tween(320), initialScale = 0.82f),
            exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = 0.9f),
        ) {
            last?.let { f ->
                FolderWindow(f, time, s.speed, s.holoIcons, Modifier.fillMaxSize().padding(4.dp),
                    onClose = onCloseFolder, onLaunch = onLaunch, onLong = onFolderAppLong, onAdd = onFolderAdd, onEdit = onFolderEdit)
            }
        }
    }
}

@Composable
private fun Overlays(
    ov: Ov, set: (Ov) -> Unit, orbs: List<Orb>,
    askCalendar: () -> Unit, askLocation: () -> Unit, makeDefault: () -> Unit,
    onOpenFolder: (String) -> Unit, onLaunch: (String) -> Unit, onDrawer: () -> Unit,
) {
    val ctx = LocalContext.current
    val close = { set(Ov.None) }
    fun toast(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()
    when (ov) {
        Ov.None -> {}
        Ov.HomeMenu -> HomeMenu(
            close,
            onAddApp = {
                set(Ov.Pick("Vyber aplikáciu pre nový orb", false, emptyList()) { keys ->
                    keys.firstOrNull()?.let { Store.addOrb(Orb(app = it)) }
                    set(Ov.None)
                })
            },
            onAddFolder = { set(Ov.Edit(Orb(folder = true, name = ""), true)) },
            onDrawer = { set(Ov.None); onDrawer() },
            onSettings = { set(Ov.Settings) },
        )
        Ov.Settings -> SettingsScreen(
            close, askCalendar, askLocation, makeDefault,
            onResetOrbs = {
                Store.setOrbs(emptyList())
                Store.update { it.copy(initialized = false) }
                Apps.reload()
            },
        )
        is Ov.OrbMenu -> OrbMenu(
            ov.o, close,
            onOpen = { set(Ov.None); if (ov.o.folder) onOpenFolder(ov.o.id) else onLaunch(ov.o.app ?: "") },
            onEdit = { set(Ov.Edit(ov.o, false)) },
            onMove = { d -> Store.moveOrb(ov.o.id, d) },
            onInfo = { set(Ov.None); ov.o.app?.let { Apps.details(ctx, it) } },
            onDelete = { Store.removeOrb(ov.o.id); set(Ov.None) },
        )
        is Ov.Edit -> OrbEditor(ov.o, ov.isNew, close) { o ->
            Store.saveOrb(o)
            set(Ov.None)
        }
        is Ov.Pick -> AppPicker(ov.title, ov.multi, ov.initial, close, ov.onDone)
        is Ov.AppMenu -> AppMenu(
            ov.key, ov.folderId, orbs.filter { it.folder }, close,
            onAddOrb = { Store.addOrb(Orb(app = ov.key)); toast("Orb pridaný na plochu"); set(Ov.None) },
            onAddTo = { f -> Store.addToFolder(f.id, listOf(ov.key)); toast("Pridané do „${f.name.ifBlank { "Priečinok" }}“"); set(Ov.None) },
            onRemoveFromFolder = { ov.folderId?.let { Store.removeFromFolder(it, ov.key) }; set(Ov.None) },
            onInfo = { set(Ov.None); Apps.details(ctx, ov.key) },
            onUninstall = { set(Ov.None); Apps.uninstall(ctx, ov.key) },
        )
        is Ov.Crash -> CrashDialog(ov.text) {
            runCatching { File(ctx.filesDir, App.CRASH_FILE).delete() }
            set(Ov.None)
        }
    }
}
