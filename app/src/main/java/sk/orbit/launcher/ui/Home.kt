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
import androidx.compose.ui.zIndex
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import sk.orbit.launcher.data.Profiles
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
    /** Aktuálny profil displeja (pre pridanie widgetu). */
    @Volatile var profile: String = "outP"
    /** Spustí pridanie widgetu (nastaví MainActivity). */
    var addWidget: ((android.appwidget.AppWidgetProviderInfo) -> Unit)? = null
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
    class Panel(val kind: PanelKind) : Ov()
    class Rename(val key: String) : Ov()
    data object WidgetPick : Ov()
    class WidgetMenu(val item: sk.orbit.launcher.data.WidgetItem) : Ov()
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
    val layouts by Store.layouts.collectAsState()
    var editMode by remember { mutableStateOf(false) }
    // plochá téma: paleta sa nastaví skôr, než sa čokoľvek vykreslí
    val pal = remember(s.theme, s.flatBg, s.flatShade, s.flatDepth, s.accent, s.customAccent) { flatPal(s) }
    if (flatState.value != pal) flatState.value = pal
    val acc = pal?.accent ?: themeAccent(s)
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        themeTintState.value = themeAccent(s)
        // tmavé ikony stavového riadku na svetlom pozadí
        (ctx as? android.app.Activity)?.window?.let { w ->
            val c = androidx.core.view.WindowCompat.getInsetsController(w, view)
            val lightBg = pal != null && !pal.isDark
            c.isAppearanceLightStatusBars = lightBg
            c.isAppearanceLightNavigationBars = lightBg
        }
    }

    // ---------- čas animácií (beží len keď je launcher viditeľný) ----------
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lstate by lifecycle.currentStateFlow.collectAsState()
    val visible = lstate.isAtLeast(Lifecycle.State.STARTED)
    val time = remember { mutableFloatStateOf(0f) }
    // pod nastaveniami (cez celú obrazovku) animácie stoja – šetrí batériu
    val animPaused = remember { mutableStateOf(false) }
    val fpsCap by rememberUpdatedState(s.fpsCap)
    LaunchedEffect(visible, animPaused.value) {
        if (!visible || animPaused.value) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { n ->
                // obmedzenie snímok (60/30 fps) – menej prekresľovania gule
                val cap = fpsCap
                if (cap > 0 && n - last < 1_000_000_000L / cap - 3_000_000L) return@withFrameNanos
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
    val galaxy = remember(s.particles) { Galaxy((1800 * s.particles).toInt().coerceAtLeast(300)) }

    // ---------- stav ----------
    var ov by remember { mutableStateOf<Ov>(Ov.None) }
    androidx.compose.runtime.SideEffect { animPaused.value = ov == Ov.Settings }
    var folderId by remember { mutableStateOf<String?>(null) }
    val allOrbs = sk.orbit.launcher.data.rememberAllOrbs(orbs, s)
    val folder = allOrbs.firstOrNull { it.id == folderId && it.folder }
        // nákupný zoznam sa dá otvoriť z ponuky plochy aj prázdny (vtedy orb nie je)
        ?: sk.orbit.launcher.data.Dyn.shopOrb.takeIf { folderId == it.id }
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
            val kb = search && s.autoKeyboard
            if (kb) runCatching { focus.requestFocus() }
            drawer.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f))
            if (kb) runCatching { focus.requestFocus(); keyboard?.show() }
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
            editMode = false
            SphereBus.moving.value = null
            if (drawer.value > 0f) closeDrawer()
            // Domov: orby hneď späť do východzej polohy (ak je zapnutá)
            if (Store.settings.value.homePoseOn) SphereBus.goHome()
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

    val hold = { k: PanelKind -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.Panel(k) }
    val data = PanelData(now, battery, stats, weather, events, history, orbs, apps.size)

    // gesto späť (švihnutie z boku) na ploche = orby hneď do východzej polohy
    BackHandler(true) { if (Store.settings.value.backHome) SphereBus.goHome() }
    BackHandler(drawerShown) { closeDrawer() }
    BackHandler(folder != null) { folderId = null }
    BackHandler(editMode) { editMode = false }
    val movingOrb = SphereBus.moving.value
    BackHandler(movingOrb != null) { SphereBus.moving.value = null }
    // orb medzitým zmizol (napr. vybavený nákup)
    LaunchedEffect(movingOrb, allOrbs) { if (movingOrb != null && allOrbs.none { it.id == movingOrb }) SphereBus.moving.value = null }

    CompositionLocalProvider(LocalAccent provides acc) {
        MaterialTheme(colorScheme = if (pal != null && !pal.isDark) androidx.compose.material3.lightColorScheme(primary = acc) else darkColorScheme(primary = acc)) {
            BoxWithConstraints(Modifier.fillMaxSize().background(H.Bg)) {
                val landscape = maxWidth > maxHeight * 1.05f
                val fullW = maxWidth
                val inner = LocalConfiguration.current.smallestScreenWidthDp >= 600
                val profile = Profiles.key(inner, landscape)
                val lay = layouts[profile] ?: Store.layout(profile)
                Bus.profile = profile
                val fullH = maxHeight
                // vnútorný displej: zoznam aplikácií a okno priečinka sú menšie (2/3 výšky, užšie)
                val panelWin = if (inner) minOf(fullW, if (landscape) 640.dp else 560.dp) else fullW
                val panelHin = if (inner) fullH * (2f / 3f) else fullH
                heightPx = with(LocalDensity.current) { panelHin.toPx() }
                SpaceBackground(time, acc, s.particles, Modifier.fillMaxSize(), s.glow)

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
                        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                ) {
                    val stage: @Composable (Modifier) -> Unit = { m ->
                        CenterStage(
                            m, allOrbs, folder, s, time, galaxy, editMode, profile, lay,
                            // orb notifikácií vždy otvorí zoznam (aj pri jednej notifikácii)
                            onOrb = { o -> if (o.folder) folderId = o.id else launch(o.app) },
                            onOrbLong = { o -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.OrbMenu(o) },
                            onCore = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Sys.core(ctx) },
                            onEmptyLong = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.HomeMenu },
                            onEmptyDoubleTap = { if (s.doubleTapLock) sk.orbit.launcher.data.Lock.lock(ctx) },
                            onPullDown = { Sys.expandNotifications(ctx) },
                        )
                    }
                    if (editMode) GridOverlay(s, Modifier.fillMaxSize())
                    val commitBars = { w: Float, _: Float, x: Float -> Store.editLayout(profile) { it.copy(barsW = w, barsX = x) } }
                    val bars: @Composable () -> Unit = {
                        if (s.recentBar) {
                            Spacer(Modifier.height(if (pal != null) 14.dp else 8.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                ResizeBox(editMode, s, lay.barsW, 0f, null, Dp.Unspecified, Edge.RIGHT or Edge.LEFT, xDp = lay.barsX, movable = true, minW = 160f, onCommit = commitBars) {
                                    RecentBar(s, data, Modifier.fillMaxWidth()) { hold(PanelKind.RECENT) }
                                }
                            }
                        }
                        if (s.searchBar) {
                            Spacer(Modifier.height(if (pal != null) 14.dp else 8.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                ResizeBox(editMode, s, lay.barsW, 0f, null, Dp.Unspecified, Edge.RIGHT or Edge.LEFT, xDp = lay.barsX, movable = true, minW = 160f, onCommit = commitBars) {
                                    SearchPill(s, time, Modifier.fillMaxWidth(), { openDrawer(true) }, { Sys.mic(ctx) },
                                        onUp = { dragDrawer(it) }, onUpEnd = { settle(it) }) { hold(PanelKind.SEARCH) }
                                }
                            }
                        }
                    }
                    // Guľa orbov vypĺňa celú plochu – panely, lišty a widgety sú nad ňou (guľa sa pod nimi nezmenšuje).
                    if (landscape) {
                        val panelW: Dp = (fullW * 0.24f).coerceIn(210.dp, 310.dp) * s.panelWidth
                        val leftW = if (lay.leftW > 0f) lay.leftW.dp else panelW
                        val rightW = if (lay.rightW > 0f) lay.rightW.dp else panelW
                        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) {
                            if (s.topBar) TopBar(s, data, time, { ov = Ov.Settings }) { hold(PanelKind.TOP_BAR) }
                            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp)) {
                                stage(Modifier.fillMaxSize())
                                if (s.leftPanel) ResizeBox(editMode, s, lay.leftW, lay.leftH, panelW, null, Edge.RIGHT or Edge.BOTTOM,
                                    Modifier.align(Alignment.TopStart), minW = 160f,
                                    onCommit = { w, h, _ -> Store.editLayout(profile) { it.copy(leftW = w, leftH = h) } }) {
                                    LeftPanel(s, data, time, Modifier.fillMaxSize(), askCalendar) { hold(PanelKind.LEFT) }
                                }
                                if (s.rightPanel) ResizeBox(editMode, s, lay.rightW, lay.rightH, panelW, null, Edge.LEFT or Edge.BOTTOM,
                                    Modifier.align(Alignment.TopEnd), minW = 160f,
                                    onCommit = { w, h, _ -> Store.editLayout(profile) { it.copy(rightW = w, rightH = h) } }) {
                                    RightPanel(s, data, time, Modifier.fillMaxSize()) { hold(PanelKind.RIGHT) }
                                }
                                Column(
                                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(
                                        start = if (s.leftPanel) leftW + (if (pal != null) 20.dp else 10.dp) else 0.dp, end = if (s.rightPanel) rightW + (if (pal != null) 20.dp else 10.dp) else 0.dp,
                                    )
                                ) { bars() }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
                            stage(Modifier.fillMaxSize())
                            if (s.topWidget) Box(Modifier.align(Alignment.TopStart).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                ResizeBox(editMode, s, lay.topW, lay.topH, null, Dp.Unspecified, Edge.RIGHT or Edge.LEFT or Edge.BOTTOM,
                                    xDp = lay.topX, movable = true, minW = 160f, minH = 60f,
                                    onCommit = { w, h, x -> Store.editLayout(profile) { it.copy(topW = w, topH = h, topX = x) } }) {
                                    PortraitTop(s, data, time, if (lay.topH > 0f) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                                        { ov = Ov.Settings }, askCalendar, fixedHeight = lay.topH > 0f) { hold(PanelKind.PORTRAIT_TOP) }
                                }
                            }
                            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) { bars() }
                        }
                    }
                    // widgety iných aplikácií – pre každý displej a orientáciu zvlášť
                    AppWidgetsLayer(profile, editMode, s) { item -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); ov = Ov.WidgetMenu(item) }
                    // okno priečinka nad všetkým (aj nad widgetmi)
                    FolderLayer(
                        folder, s, time,
                        // okno priečinka: na oboch displejoch 2/3 výšky, na vnútornom aj užšie
                        if (inner) Modifier.align(Alignment.Center).width(panelWin).height(panelHin)
                        else Modifier.align(Alignment.Center).fillMaxWidth().height(fullH * (2f / 3f)).padding(horizontal = 10.dp),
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

                // ----- zoznam aplikácií -----
                if (drawerShown && inner) Box(
                    Modifier.fillMaxSize().graphicsLayer { alpha = drawer.value }.background(if (pal != null) pal.base.copy(alpha = 0.5f) else Color(0x66000000)).tap { closeDrawer() }
                )
                if (drawerShown) Box(
                    Modifier.align(Alignment.BottomCenter).width(panelWin).height(panelHin)
                        .graphicsLayer { translationY = (1f - drawer.value) * size.height }
                ) {
                    AppDrawer(
                        drawer, query, { query = it }, focus, s, full = !inner,
                        onDrag = { dragDrawer(it) }, onSettle = { settle(it) },
                        onLaunch = { a -> launch(a.key) },
                        onLong = { a -> ov = Ov.AppMenu(a.key, null) },
                        onSettings = { ov = Ov.Settings },
                    )
                }

                if (editMode) EditToolbar(s, profile, lay, Modifier.align(Alignment.Center).padding(horizontal = 12.dp)) { editMode = false }

                if (movingOrb != null) Row(
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(start = 12.dp, end = 12.dp, bottom = 84.dp)
                        .background(tint(Color(0xE6020809)), RoundedCornerShape(20.dp)).glass(acc, 20.dp).tap { }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T("Ťahaj orb po čiare", 14.sp, H.Text)
                    Spacer(Modifier.width(14.dp))
                    GlassButton("Hotovo", primary = true, onClick = { SphereBus.moving.value = null })
                }

                // ----- dialógy -----
                Overlays(ov, { ov = it }, orbs, profile, { editMode = true; folderId = null }, askCalendar, askLocation, makeDefault, onOpenFolder = { folderId = it }, onLaunch = { launch(it) },
                    onDrawer = { openDrawer(false) })
            }
        }
    }
}

/** Stred plochy – guľa orbov (posúvateľná v režime úprav). */
@Composable
private fun CenterStage(
    modifier: Modifier, orbs: List<Orb>, folder: Orb?, s: Settings, time: FloatState, galaxy: Galaxy,
    edit: Boolean, profile: String, lay: sk.orbit.launcher.data.Layout,
    onOrb: (Orb) -> Unit, onOrbLong: (Orb) -> Unit, onCore: () -> Unit, onEmptyLong: () -> Unit,
    onEmptyDoubleTap: () -> Unit, onPullDown: () -> Unit,
) {
    val blur = animateFloatAsState(if (folder != null) 1f else 0f, tween(320), label = "blur")
    val acc = LocalAccent.current
    var liveX by remember { mutableStateOf<Float?>(null) }
    var liveY by remember { mutableStateOf<Float?>(null) }
    val ox = liveX ?: lay.orbX
    val oy = liveY ?: lay.orbY
    val cur by rememberUpdatedState(lay)
    Box(modifier) {
        OrbitArea(
            orbs, s, time, galaxy, lay.spread,
            Modifier.fillMaxSize().graphicsLayer {
                val b = blur.value
                alpha = 1f - 0.55f * b
                renderEffect = if (b > 0.01f && Build.VERSION.SDK_INT >= 31) BlurEffect(18f * b * density, 18f * b * density, TileMode.Decal) else null
            },
            onOrb, onOrbLong, onCore, onEmptyLong, ox, oy, onEmptyDoubleTap, onPullDown,
        )
        if (orbs.isEmpty()) EmptyHint(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
        if (edit) {
            // úchyt na presun celej gule – zvlášť pre každý displej a orientáciu
            Row(
                Modifier.align(Alignment.Center).offset(ox.dp, oy.dp)
                    .clip(RoundedCornerShape(14.dp)).background(tint(Color(0xDD020809)))
                    .border(1.5.dp, acc, RoundedCornerShape(14.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                fun snap(v: Float) = if (s.snapGrid) Math.round(v / s.gridStep) * s.gridStep else v
                                val nx = snap(liveX ?: cur.orbX); val ny = snap(liveY ?: cur.orbY)
                                liveX = null; liveY = null
                                Store.editLayout(profile) { it.copy(orbX = nx, orbY = ny) }
                            },
                            onDragCancel = { liveX = null; liveY = null },
                        ) { ch, d ->
                            ch.consume()
                            liveX = (liveX ?: cur.orbX) + d.x / density
                            liveY = (liveY ?: cur.orbY) + d.y / density
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.OpenWith, null, tint = acc, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                T("Presunúť guľu", 13.sp, H.Text, weight = FontWeight.Medium)
            }
        }
    }
}

/** Okno otvoreného priečinka – vždy nad panelmi, lištami aj widgetmi. */
@Composable
private fun FolderLayer(
    folder: Orb?, s: Settings, time: FloatState, modifier: Modifier,
    onCloseFolder: () -> Unit, onLaunch: (String) -> Unit, onFolderAppLong: (String) -> Unit, onFolderAdd: () -> Unit, onFolderEdit: () -> Unit,
) {
    var last by remember { mutableStateOf(folder) }
    if (folder != null) last = folder
    AnimatedVisibility(
        folder != null, modifier,
        enter = fadeIn(tween(220)) + scaleIn(tween(320), initialScale = 0.82f),
        exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = 0.9f),
    ) {
        last?.let { f ->
            if (f.id == sk.orbit.launcher.data.Dyn.NOTIF) NotifWindow(time, s.speed, Modifier.fillMaxSize(), onClose = onCloseFolder)
            else if (f.id == sk.orbit.launcher.data.Dyn.SHOP) ShoppingWindow(Modifier.fillMaxSize(), onClose = onCloseFolder)
            else FolderWindow(f, time, s.speed, s.holoIcons, Modifier.fillMaxSize(),
                onClose = onCloseFolder, onLaunch = onLaunch, onLong = onFolderAppLong, onAdd = onFolderAdd, onEdit = onFolderEdit)
        }
    }
}

@Composable
private fun Overlays(
    ov: Ov, set: (Ov) -> Unit, orbs: List<Orb>, profile: String, onEditLayout: () -> Unit,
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
            onShopping = { set(Ov.None); onOpenFolder(sk.orbit.launcher.data.Dyn.SHOP) },
            onAddWidget = { set(Ov.WidgetPick) },
            onEditLayout = { set(Ov.None); onEditLayout() },
        )
        Ov.Settings -> SettingsScreen(
            profile, close, askCalendar, askLocation, makeDefault,
            onResetOrbs = {
                Store.update { it.copy(presetV = 0) }
                Apps.reload()
            },
            onEditLayout = { set(Ov.None); onEditLayout() },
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
            onRename = { set(Ov.Rename(ov.key)) },
            onHide = {
                Store.update { it.copy(hidden = it.hidden + ov.key) }
                toast("Skryté – zobrazíš v Nastavenia → Skryté aplikácie")
                set(Ov.None)
            },
        )
        is Ov.Rename -> RenameDialog(ov.key, close)
        Ov.WidgetPick -> WidgetPicker(close) { info -> set(Ov.None); Bus.addWidget?.invoke(info) }
        is Ov.WidgetMenu -> HoloDialog(close, 380.dp) {
            DialogTitle(sk.orbit.launcher.data.Widgets.info(ov.item.id)?.loadLabel(ctx.packageManager) ?: "Widget", "Widget na ploche")
            MenuRow(androidx.compose.material.icons.Icons.Filled.OpenWith, "Presunúť a zmeniť veľkosť") { set(Ov.None); onEditLayout() }
            MenuRow(androidx.compose.material.icons.Icons.Filled.Palette, if (ov.item.themed) "Vrátiť pôvodné pozadie widgetu" else "Pozadie podľa témy launchera") {
                sk.orbit.launcher.data.Widgets.setThemed(ov.item.id, !ov.item.themed); set(Ov.None)
            }
            MenuRow(androidx.compose.material.icons.Icons.Filled.Close, "Odstrániť widget", danger = true) {
                sk.orbit.launcher.data.Widgets.remove(ov.item.id); set(Ov.None)
            }
        }
        is Ov.Panel -> PanelSettings(ov.kind, close, askCalendar, askLocation, { set(Ov.Settings) }) { set(Ov.None); onEditLayout() }
        is Ov.Crash -> CrashDialog(ov.text) {
            runCatching { File(ctx.filesDir, App.CRASH_FILE).delete() }
            set(Ov.None)
        }
    }
}
