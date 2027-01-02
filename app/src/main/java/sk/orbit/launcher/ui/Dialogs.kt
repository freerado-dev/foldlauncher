package sk.orbit.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.orbit.launcher.data.Agenda
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.CoreStyle
import sk.orbit.launcher.data.LookTheme
import sk.orbit.launcher.data.Orb
import sk.orbit.launcher.data.OrbStyles
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.Store
import sk.orbit.launcher.data.Weather
import sk.orbit.launcher.data.norm
import sk.orbit.launcher.data.rememberIcon

// ======================= ZÁKLAD =======================

/** Sklenené dialógové okno nad plochou. */
@Composable
fun HoloDialog(onDismiss: () -> Unit, maxWidth: Dp = 460.dp, tall: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val acc = LocalAccent.current
    BackHandler(onBack = onDismiss)
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(220)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = a.value }.background(H.Scrim).tap(onDismiss)
            .safeDrawingPadding().imePadding().padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = maxWidth).fillMaxWidth()
                .then(if (tall) Modifier.fillMaxHeight(0.88f) else Modifier)
                .graphicsLayer { val k = 0.92f + 0.08f * a.value; scaleX = k; scaleY = k }
                .background(tint(Color(0xEB051113)), RoundedCornerShape(24.dp))
                .glass(acc, 24.dp)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(18.dp),
            content = content,
        )
    }
}

@Composable
fun MenuRow(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) {
    val acc = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (danger) H.Red else acc, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        T(text, 14.sp, if (danger) H.Red else H.Text)
    }
}

@Composable
fun DialogTitle(text: String, sub: String? = null, iconKey: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
        if (iconKey != null) {
            val ic = rememberIcon(iconKey)
            if (ic != null) { Image(ic, null, Modifier.size(36.dp)); Spacer(Modifier.width(12.dp)) }
        }
        Column {
            T(text, 18.sp, H.Text, weight = FontWeight.Light)
            if (sub != null) T(sub, 11.sp, H.Dim)
        }
    }
}

@Composable
fun GlassField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val acc = LocalAccent.current
    Box(
        modifier.fillMaxWidth().soft(14.dp, tint(Color(0x33103236)), acc.copy(alpha = 0.3f), inset = true, depth = 3.dp).padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) T(hint, 14.sp, H.Faint)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = H.Text, fontSize = 14.sp),
            cursorBrush = SolidColor(acc), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun Pill(text: String, selected: Boolean, color: Color? = null, onClick: () -> Unit) {
    val acc = LocalAccent.current
    val c = color ?: acc
    Row(
        Modifier.padding(vertical = if (flatState.value != null) 6.dp else 0.dp)
            .soft(50.dp, if (selected) c.copy(alpha = 0.22f) else tint(Color(0x22103236)), c.copy(alpha = if (selected) 0.8f else 0.2f), inset = selected)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (color != null) { Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp)) }
        T(text, 12.sp, if (selected && color == null && flatState.value != null) acc else if (selected) H.Text else H.Dim,
            weight = if (selected && flatState.value != null) FontWeight.Medium else FontWeight.Normal)
    }
}

// ======================= MENU =======================

@Composable
fun HomeMenu(onDismiss: () -> Unit, onAddApp: () -> Unit, onAddFolder: () -> Unit, onDrawer: () -> Unit, onSettings: () -> Unit,
             onAddWidget: () -> Unit, onEditLayout: () -> Unit, onShopping: () -> Unit) {
    HoloDialog(onDismiss, 380.dp) {
        DialogTitle("Plocha", "Pridaj si vlastné orby a widgety")
        MenuRow(Icons.Filled.Workspaces, "Pridať orb s aplikáciou", onClick = onAddApp)
        MenuRow(Icons.Filled.CreateNewFolder, "Pridať orb – priečinok", onClick = onAddFolder)
        MenuRow(Icons.Filled.Widgets, "Pridať widget", onClick = onAddWidget)
        MenuRow(Icons.Filled.ShoppingCart, "Nákupný zoznam", onClick = onShopping)
        MenuRow(Icons.Filled.Edit, "Upraviť rozloženie a widgety", onClick = onEditLayout)
        val st by Store.settings.collectAsState()
        MenuRow(Icons.Filled.Workspaces, if (st.rotateOrbs) "Zastaviť otáčanie orbov" else "Spustiť otáčanie orbov") {
            Store.update { it.copy(rotateOrbs = !it.rotateOrbs) }; onDismiss()
        }
        val ctx0 = androidx.compose.ui.platform.LocalContext.current
        MenuRow(Icons.Filled.Save, "Uložiť polohu orbov ako východziu") {
            SphereBus.saveHome()
            android.widget.Toast.makeText(ctx0, "Východzia poloha uložená – orby sa do nej budú vracať", android.widget.Toast.LENGTH_SHORT).show()
            onDismiss()
        }
        if (st.homePose.size == 9) MenuRow(Icons.Filled.Workspaces, if (st.homePoseOn) "Vypnúť východziu polohu (voľné orby)" else "Zapnúť východziu polohu") {
            Store.update { it.copy(homePoseOn = !it.homePoseOn) }; onDismiss()
        }
        MenuRow(Icons.Filled.Palette, if (st.theme == LookTheme.HOLO) "Prepnúť na plochú tému" else "Prepnúť na tému Hologram") {
            Store.update { if (it.theme == LookTheme.HOLO) it.copy(theme = it.lastFlat) else it.copy(theme = LookTheme.HOLO, lastFlat = it.theme) }
            onDismiss()
        }
        MenuRow(Icons.Filled.Apps, "Zoznam aplikácií", onClick = onDrawer)
        MenuRow(Icons.Filled.Settings, "Nastavenia launchera", onClick = onSettings)
    }
}

@Composable
fun OrbMenu(o: Orb, onDismiss: () -> Unit, onOpen: () -> Unit, onEdit: () -> Unit, onMove: (Int) -> Unit, onInfo: () -> Unit, onDelete: () -> Unit) {
    val dyn = sk.orbit.launcher.data.Dyn.isDyn(o)
    val st by Store.settings.collectAsState()
    // v plochom kruhu majú orby pevné rozostupy, tam sa mení iba poradie
    val free = flatState.value == null || !st.flatRing
    val apps by Apps.list.collectAsState()
    val name = o.name.ifBlank { apps.firstOrNull { it.key == o.app }?.label ?: "Orb" }
    HoloDialog(onDismiss, 380.dp) {
        DialogTitle(name, if (dyn) "Dočasný orb" else if (o.folder) "Priečinok · ${itemsText(o.apps.size)}" else "Aplikácia", if (o.folder) null else o.app)
        MenuRow(Icons.Filled.OpenInNew, "Otvoriť", onClick = onOpen)
        if (free) MenuRow(Icons.Filled.TouchApp, "Presunúť prstom po čiare") { SphereBus.moving.value = o.id; onDismiss() }
        if (free && o.id in st.orbPos) MenuRow(Icons.Filled.Restore, "Vrátiť na pôvodné miesto") {
            Store.update { it.copy(orbPos = it.orbPos - o.id) }; onDismiss()
        }
        if (dyn) return@HoloDialog
        MenuRow(Icons.Filled.Edit, "Upraviť (názov, farba, animácia)", onClick = onEdit)
        MenuRow(Icons.AutoMirrored.Filled.ArrowBack, "Posunúť proti smeru", onClick = { onMove(-1) })
        MenuRow(Icons.AutoMirrored.Filled.ArrowForward, "Posunúť v smere hodín", onClick = { onMove(1) })
        if (!o.folder) MenuRow(Icons.Filled.Info, "Informácie o aplikácii", onClick = onInfo)
        MenuRow(Icons.Filled.Delete, "Odstrániť orb", danger = true, onClick = onDelete)
    }
}

/** Menu aplikácie zo zoznamu alebo z priečinka (skratky, orb, premenovať, skryť…). */
@Composable
fun AppMenu(
    key: String, folderId: String?, folders: List<Orb>, onDismiss: () -> Unit,
    onAddOrb: () -> Unit, onAddTo: (Orb) -> Unit, onRemoveFromFolder: () -> Unit, onInfo: () -> Unit, onUninstall: () -> Unit,
    onRename: () -> Unit, onHide: () -> Unit,
) {
    val a = Apps.find(key)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val st by Store.settings.collectAsState()
    val shortcuts = remember(key) { a?.let { Apps.shortcuts(it) } ?: emptyList() }
    HoloDialog(onDismiss, 420.dp) {
        DialogTitle(a?.let { sk.orbit.launcher.data.labelOf(it, st) } ?: "Aplikácia", a?.pkg, key)
        Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            shortcuts.forEach { sc ->
                val icon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, sc.id) { value = Apps.shortcutIcon(ctx, sc) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { Apps.startShortcut(ctx, sc); onDismiss() }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(22.dp)) { icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
                    Spacer(Modifier.width(14.dp))
                    T(sc.shortLabel?.toString() ?: sc.id, 14.sp, H.Text)
                }
            }
            if (shortcuts.isNotEmpty()) Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(LocalAccent.current.copy(alpha = 0.15f)))
            MenuRow(Icons.Filled.Workspaces, "Pridať ako samostatný orb", onClick = onAddOrb)
            if (folderId != null) MenuRow(Icons.Filled.RemoveCircleOutline, "Odobrať z priečinka", onClick = onRemoveFromFolder)
            folders.filter { it.id != folderId }.forEach { f ->
                MenuRow(Icons.Filled.CreateNewFolder, "Pridať do „${f.name.ifBlank { "Priečinok" }}“", onClick = { onAddTo(f) })
            }
            MenuRow(Icons.Filled.Edit, "Premenovať", onClick = onRename)
            MenuRow(Icons.Filled.VisibilityOff, "Skryť zo zoznamu", onClick = onHide)
            MenuRow(Icons.Filled.Info, "Informácie o aplikácii", onClick = onInfo)
            MenuRow(Icons.Filled.DeleteForever, "Odinštalovať", danger = true, onClick = onUninstall)
        }
    }
}

/** Premenovanie aplikácie (platí v zozname aj na orboch). */
@Composable
fun RenameDialog(key: String, onDismiss: () -> Unit) {
    val st by Store.settings.collectAsState()
    val a = Apps.find(key)
    var name by remember { mutableStateOf(st.renames[key] ?: a?.label ?: "") }
    HoloDialog(onDismiss, 420.dp) {
        DialogTitle("Premenovať", a?.label, key)
        GlassField(name, { name = it }, a?.label ?: "Názov")
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("Pôvodný", modifier = Modifier.weight(1f)) {
                Store.update { it.copy(renames = it.renames - key) }; onDismiss()
            }
            GlassButton("Uložiť", Icons.Filled.Check, primary = true, modifier = Modifier.weight(1f)) {
                val n = name.trim()
                Store.update { it.copy(renames = if (n.isBlank() || n == a?.label) it.renames - key else it.renames + (key to n)) }
                onDismiss()
            }
        }
    }
}

/** Zoznam skrytých aplikácií s možnosťou ich znova zobraziť. */
@Composable
fun HiddenAppsDialog(onDismiss: () -> Unit) {
    val st by Store.settings.collectAsState()
    val apps by Apps.list.collectAsState()
    HoloDialog(onDismiss, 460.dp) {
        DialogTitle("Skryté aplikácie", "${st.hidden.size}")
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            if (st.hidden.isEmpty()) T("Žiadne skryté aplikácie. Skryť ich môžeš podržaním v zozname aplikácií.", 13.sp, H.Dim, lines = 3)
            st.hidden.forEach { k ->
                val a = apps.firstOrNull { it.key == k }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ic = rememberIcon(k)
                    Box(Modifier.size(34.dp)) { if (ic != null) Image(ic, null, Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(12.dp))
                    T(a?.label ?: k.substringBefore('/'), 14.sp, H.Text, Modifier.weight(1f))
                    GlassButton("Zobraziť") { Store.update { it.copy(hidden = it.hidden - k) } }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        GlassButton("Hotovo", Icons.Filled.Check, primary = true, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

// ======================= VÝBER APLIKÁCIÍ =======================

@Composable
fun AppPicker(title: String, multi: Boolean, initial: List<String>, onDismiss: () -> Unit, onDone: (List<String>) -> Unit) {
    val acc = LocalAccent.current
    val all by Apps.list.collectAsState()
    var q by remember { mutableStateOf("") }
    val sel = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    val nq = norm(q.trim())
    val list = remember(all, nq) { if (nq.isEmpty()) all else all.filter { norm(it.label).contains(nq) } }
    HoloDialog(onDismiss, 480.dp, tall = true) {
        DialogTitle(title, if (multi) "Vybrané: ${sel.size}" else "Ťukni na aplikáciu")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, null, tint = acc, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            GlassField(q, { q = it }, "Hľadať…")
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.key }) { a ->
                val on = a.key in sel
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (on) acc.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable {
                            if (!multi) onDone(listOf(a.key))
                            else if (on) sel.remove(a.key) else sel.add(a.key)
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ic = rememberIcon(a.key)
                    Box(Modifier.size(38.dp)) { if (ic != null) Image(ic, null, Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(12.dp))
                    T(a.label + if (a.work) " (práca)" else "", 14.sp, H.Text, Modifier.weight(1f))
                    if (multi) Box(
                        Modifier.size(22.dp).clip(CircleShape).background(if (on) acc else Color.Transparent)
                            .border(1.5.dp, acc.copy(alpha = if (on) 1f else 0.4f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(Icons.Filled.Check, null, tint = H.Bg, modifier = Modifier.size(15.dp)) }
                }
            }
        }
        if (multi) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton("Zrušiť", modifier = Modifier.weight(1f), onClick = onDismiss)
                GlassButton("Hotovo (${sel.size})", Icons.Filled.Check, primary = true, modifier = Modifier.weight(1f)) { onDone(sel.toList()) }
            }
        }
    }
}

// ======================= ÚPRAVA ORBU =======================

@Composable
fun OrbEditor(orig: Orb, isNew: Boolean, onDismiss: () -> Unit, onSave: (Orb) -> Unit) {
    val global = LocalAccent.current
    val apps by Apps.list.collectAsState()
    var name by remember { mutableStateOf(orig.name) }
    var app by remember { mutableStateOf(orig.app) }
    val keys = remember { mutableStateListOf<String>().apply { addAll(orig.apps) } }
    var color by remember { mutableStateOf(orig.color) }
    var style by remember { mutableStateOf(orig.style) }
    var picking by remember { mutableStateOf(false) }
    HoloDialog(onDismiss, 480.dp) {
        DialogTitle(
            when { isNew && orig.folder -> "Nový priečinok"; isNew -> "Nový orb"; orig.folder -> "Upraviť priečinok"; else -> "Upraviť orb" },
            if (orig.folder) "Orb, ktorý po ťuknutí otvorí okno s aplikáciami" else "Orb, ktorý po ťuknutí spustí aplikáciu",
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            T("Názov", 11.sp, H.Dim)
            Spacer(Modifier.height(4.dp))
            GlassField(name, { name = it }, if (orig.folder) "Napr. Hry, Práca…" else (apps.firstOrNull { it.key == app }?.label ?: "Názov"))
            if (!orig.folder) {
                Spacer(Modifier.height(12.dp))
                T("Aplikácia", 11.sp, H.Dim)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val ic = rememberIcon(app)
                    Box(Modifier.size(34.dp)) { if (ic != null) Image(ic, null, Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(10.dp))
                    T(apps.firstOrNull { it.key == app }?.label ?: "Nevybraná", 14.sp, H.Text, Modifier.weight(1f))
                    GlassButton("Zmeniť") { picking = true }
                }
            }
            Spacer(Modifier.height(14.dp))
            T("Farba", 11.sp, H.Dim)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Téma", color < 0, global) { color = -1 }
                Accents.forEachIndexed { i, c -> Pill(AccentNames[i], color == i, c) { color = i } }
            }
            Spacer(Modifier.height(14.dp))
            T("Animácia", 11.sp, H.Dim)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Automaticky", style < 0) { style = -1 }
                OrbStyles.forEachIndexed { i, n -> Pill(n, style == i) { style = i } }
            }
            if (orig.folder) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Aplikácie v priečinku (${keys.size})", 11.sp, H.Dim, Modifier.weight(1f))
                    GlassButton("Pridať", Icons.Filled.Add) { picking = true }
                }
                Spacer(Modifier.height(6.dp))
                keys.toList().forEach { k ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        val ic = rememberIcon(k)
                        Box(Modifier.size(28.dp)) { if (ic != null) Image(ic, null, Modifier.fillMaxSize()) }
                        Spacer(Modifier.width(10.dp))
                        T(apps.firstOrNull { it.key == k }?.label ?: k.substringBefore('/'), 13.sp, H.Text, Modifier.weight(1f))
                        Icon(Icons.Filled.Close, "Odobrať", tint = H.Dim,
                            modifier = Modifier.size(30.dp).clip(CircleShape).clickable { keys.remove(k) }.padding(6.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("Zrušiť", modifier = Modifier.weight(1f), onClick = onDismiss)
            GlassButton("Uložiť", Icons.Filled.Check, primary = true, modifier = Modifier.weight(1f)) {
                if (!orig.folder && app == null) picking = true
                else onSave(orig.copy(name = name.trim(), app = app, apps = keys.toList(), color = color, style = style))
            }
        }
    }
    if (picking) AppPicker(
        if (orig.folder) "Aplikácie v priečinku" else "Vyber aplikáciu", orig.folder, if (orig.folder) keys.toList() else emptyList(),
        onDismiss = { picking = false },
    ) { res ->
        if (orig.folder) { keys.clear(); keys.addAll(res) } else app = res.firstOrNull()
        picking = false
    }
}

// ======================= NASTAVENIA =======================

@Composable
internal fun Section(title: String) {
    Spacer(Modifier.height(18.dp))
    T(title.uppercase(), 11.sp, LocalAccent.current, weight = FontWeight.Medium, spacing = 2.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
internal fun Toggle(title: String, sub: String? = null, value: Boolean, onChange: (Boolean) -> Unit) {
    val acc = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(value, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(title, 14.sp, H.Text)
            if (sub != null) T(sub, 11.sp, H.Dim, lines = 2)
        }
        if (flatState.value != null) {
            Spacer(Modifier.width(12.dp))
            FlatSwitch(value)
        } else Switch(
            value, onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = H.Bg, checkedTrackColor = acc, uncheckedThumbColor = H.Dim,
                uncheckedTrackColor = tint(Color(0x33103236)), uncheckedBorderColor = acc.copy(alpha = 0.3f),
            ),
        )
    }
}

@Composable
internal fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, label: String, onChange: (Float) -> Unit) {
    val acc = LocalAccent.current
    Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
        Row {
            T(title, 14.sp, H.Text, Modifier.weight(1f))
            T(label, 12.sp, H.Dim)
        }
        if (flatState.value != null) FlatSlider(value, range, onChange = onChange)
        else Slider(value, onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = acc, activeTrackColor = acc, inactiveTrackColor = acc.copy(alpha = 0.18f)))
    }
}

/** Prepínač v plochej téme – vtlačená dráha a farebná bodka (klik rieši celý riadok). */
@Composable
private fun FlatSwitch(on: Boolean) {
    val p = flatState.value ?: return
    val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, label = "sw")
    androidx.compose.foundation.Canvas(Modifier.size(52.dp, 30.dp).well(p, 15.dp, 3.dp)) {
        val r = 10.dp.toPx()
        val x = size.height / 2 + (size.width - size.height) * k
        drawCircle(androidx.compose.ui.graphics.lerp(p.faint, p.accent, k), r, Offset(x, size.height / 2))
    }
}

/** Posuvník v plochej téme – vtlačená dráha a vystúpený jazdec. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun FlatSlider(value: Float, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    val p = flatState.value ?: return
    Slider(
        value, onChange, modifier, valueRange = range,
        thumb = { Box(Modifier.size(26.dp).raised(p, 13.dp, 2.5.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(8.dp).clip(CircleShape).background(p.accent)) } },
        track = { _ ->
            val f = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(12.dp).well(p, 6.dp, 2.5.dp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth(f).padding(horizontal = 3.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.accent))
            }
        },
    )
}

/** Interaktívny výber farby: štvorec sýtosť/jas + dúhový pruh odtieňa. */
@Composable
internal fun ColorPicker(initial: Color, onChange: (Color) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    fun cur() = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)))
    fun emit() = onChange(cur())
    Column(Modifier.padding(horizontal = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(cur()).border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape))
            Spacer(Modifier.width(10.dp))
            T("Ťahaj prstom po ploche a po dúhovom pruhu", 12.sp, H.Dim)
        }
        Spacer(Modifier.height(10.dp))
        val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, 1f)))
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    fun upd(o: Offset) {
                        sat = (o.x / size.width).coerceIn(0f, 1f); v = 1f - (o.y / size.height).coerceIn(0f, 1f); emit()
                    }
                    awaitEachGesture {
                        val d = awaitFirstDown(); d.consume(); upd(d.position)
                        while (true) {
                            val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: break
                            if (!ch.pressed) break
                            ch.consume(); upd(ch.position)
                        }
                    }
                }
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val p = Offset(sat * size.width, (1f - v) * size.height)
            drawCircle(Color.Black.copy(alpha = 0.5f), 13.dp.toPx(), p, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
            drawCircle(Color.White, 12.dp.toPx(), p, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
        }
        Spacer(Modifier.height(12.dp))
        val rainbow = remember { (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) } }
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(17.dp))
                .pointerInput(Unit) {
                    fun upd(o: Offset) { h = (o.x / size.width).coerceIn(0f, 1f) * 359.9f; emit() }
                    awaitEachGesture {
                        val d = awaitFirstDown(); d.consume(); upd(d.position)
                        while (true) {
                            val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: break
                            if (!ch.pressed) break
                            ch.consume(); upd(ch.position)
                        }
                    }
                }
        ) {
            drawRect(Brush.horizontalGradient(rainbow))
            val x = h / 360f * size.width
            drawCircle(hueColor, size.height * 0.36f, Offset(x, size.height / 2))
            drawCircle(Color.White, size.height * 0.40f, Offset(x, size.height / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
        }
    }
}

@Composable
fun SettingsScreen(
    profile: String, onClose: () -> Unit, onAskCalendar: () -> Unit, onAskLocation: () -> Unit, onDefaultLauncher: () -> Unit, onResetOrbs: () -> Unit,
    onEditLayout: () -> Unit,
) {
    val s by Store.settings.collectAsState()
    val layouts by Store.layouts.collectAsState()
    val lay = layouts[profile] ?: Store.layout(profile)
    var showHidden by remember { mutableStateOf(false) }
    val bctx = androidx.compose.ui.platform.LocalContext.current
    val backupL = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching { bctx.contentResolver.openOutputStream(uri)?.use { it.write(Store.exportJson().toByteArray()) } }.isSuccess
            android.widget.Toast.makeText(bctx, if (ok) "Záloha uložená" else "Zálohu sa nepodarilo uložiť", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val restoreL = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { bctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
            val ok = text != null && Store.importJson(bctx, text)
            if (ok) Apps.reload()
            android.widget.Toast.makeText(bctx, if (ok) "Záloha obnovená" else "Súbor nie je záloha Orbit Launchera", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val werr by Weather.error.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val acc = LocalAccent.current
    val flat = s.theme != LookTheme.HOLO
    var confirmReset by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<String?>(null) }
    var pickCore by remember { mutableStateOf<Boolean?>(null) } // true = dvojité, false = jedno ťuknutie
    val pageTitle = when (page) {
        "look" -> "Guľa a animácie"; "layout" -> "Rozloženie a panely"; "clock" -> "Hodiny a počasie"
        "drawer" -> "Zoznam aplikácií"; "notif" -> "Notifikácie"; "gest" -> "Gestá a zamykanie"
        "theme" -> "Téma vzhľadu"; "perm" -> "Povolenia"; "backup" -> "Záloha"; "about" -> "Launcher"; else -> "Nastavenia"
    }
    BackHandler { if (page != null) page = null else onClose() }
    Box(Modifier.fillMaxSize().background(tint(Color(0xE0020809))).safeDrawingPadding().padding(12.dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().background(tint(Color(0xCC051113)), RoundedCornerShape(26.dp)).glass(acc, 26.dp)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Späť", Icons.AutoMirrored.Filled.ArrowBack) { if (page != null) page = null else onClose() }
                Spacer(Modifier.width(14.dp))
                T(pageTitle, 20.sp, H.Text, weight = FontWeight.Light)
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = true).padding(horizontal = 18.dp).padding(bottom = 30.dp)) {
                when (page) {
                    null -> {
                        SettingsCategory(Icons.Filled.Palette, "Téma vzhľadu", s.theme.label + " · farba pozadia, vypuklosť") { page = "theme" }
                        SettingsCategory(Icons.Filled.Workspaces, "Guľa a animácie", "Farba, jadro, otáčanie orbov, spojnice, rýchlosť") { page = "look" }
                        SettingsCategory(Icons.Filled.Dashboard, "Rozloženie a panely", "Veľkosti, mriežka, panely, horný widget, spodné lišty") { page = "layout" }
                        SettingsCategory(Icons.Filled.WbSunny, "Hodiny a počasie", "Sekundy, počasie, mesto") { page = "clock" }
                        SettingsCategory(Icons.Filled.Apps, "Zoznam aplikácií", "Štýl, zoradenie, abeceda, skryté aplikácie") { page = "drawer" }
                        SettingsCategory(Icons.Filled.Notifications, "Notifikácie", "Odznaky a text pri ikonách") { page = "notif" }
                        SettingsCategory(Icons.Filled.TouchApp, "Gestá a zamykanie", "Dvojité ťuknutie, služba zamknutia") { page = "gest" }
                        SettingsCategory(Icons.Filled.Security, "Povolenia", "Kalendár") { page = "perm" }
                        SettingsCategory(Icons.Filled.Save, "Záloha", "Vytvoriť a obnoviť zálohu") { page = "backup" }
                        SettingsCategory(Icons.Filled.Info, "Launcher", "Predvolený launcher, obnovenie orbov") { page = "about" }
                    }
                    "theme" -> ThemePage(s)
                    "look" -> {
                        Toggle("Východzia poloha orbov", if (s.homePose.size == 9) "Zapnuté: po otočení sa orby po chvíli vrátia do uloženej polohy. Vypnuté: ostanú tak, ako ich necháš. Gesto späť (švihnutie z boku) ich vráti hneď." else "Najprv ulož polohu tlačidlom nižšie", s.homePoseOn) { v ->
                    if (v && s.homePose.size != 9) SphereBus.saveHome()
                    else Store.update { it.copy(homePoseOn = v) }
                }
                MenuRow(Icons.Filled.Save, if (s.homePose.size == 9) "Uložiť aktuálnu polohu ako východziu (prepísať)" else "Uložiť aktuálnu polohu ako východziu") {
                    SphereBus.saveHome()
                    android.widget.Toast.makeText(ctx, "Východzia poloha orbov uložená", android.widget.Toast.LENGTH_SHORT).show()
                }
                Toggle("Otáčanie orbov okolo stredu", "Vypnuté: orby stoja na mieste, stred, galaxia aj animácie bežia ďalej. Prstom sa guľa dá otočiť stále.", s.rotateOrbs) { v -> Store.update { it.copy(rotateOrbs = v) } }
                        Spacer(Modifier.height(6.dp))
                        T("Farba témy", 14.sp, H.Text, Modifier.padding(start = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Accents.forEachIndexed { i, c -> Pill(AccentNames[i], s.accent == i, c) { Store.update { it.copy(accent = i) } } }
                            Pill("Vlastná", s.accent == CUSTOM_ACCENT, Color(s.customAccent)) { Store.update { it.copy(accent = CUSTOM_ACCENT) } }
                        }
                        if (s.accent == CUSTOM_ACCENT) {
                            Spacer(Modifier.height(10.dp))
                            ColorPicker(Color(s.customAccent)) { c -> Store.update { it.copy(customAccent = c.toArgb()) } }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (!flat) SliderRow("Sila osvetlenia farbou", s.glow, 0f..3f, "${(s.glow * 100).toInt()} %") { v -> Store.update { it.copy(glow = v) } }
                        Spacer(Modifier.height(14.dp))
                        T("Stredové jadro", 14.sp, H.Text, Modifier.padding(start = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CoreStyle.entries.forEach { c -> Pill(c.label, s.core == c) { Store.update { it.copy(core = c) } } }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (!flat) Toggle("Spojnice k orbom", "Svetelné lúče z jadra s putujúcimi impulzmi", s.orbLines) { v -> Store.update { it.copy(orbLines = v) } }
                        if (!flat && s.orbLines) SliderRow("Sila spojníc", s.lineStrength, 0.2f..2f, "${(s.lineStrength * 100).toInt()} %") { v -> Store.update { it.copy(lineStrength = v) } }
                        Toggle("Otáčanie ikon v priečinkoch", "Miniatúry aplikácií krúžia vo vnútri orbu priečinka", s.spinFolderIcons) { v -> Store.update { it.copy(spinFolderIcons = v) } }
                        Toggle("Holografické ikony", "Ikony aplikácií v jednej farbe orbu", s.holoIcons) { v -> Store.update { it.copy(holoIcons = v) } }
                        SliderRow("Rýchlosť animácií", s.speed, 0.2f..2.5f, "${"%.1f".format(s.speed)}×") { v -> Store.update { it.copy(speed = v) } }
                        T("Plynulosť animácií (šetrenie batérie)", 14.sp, H.Text, Modifier.padding(start = 6.dp, top = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Max (120 Hz)", 60 to "60 fps", 30 to "30 fps – úsporné").forEach { (v, l) ->
                                Pill(l, s.fpsCap == v) { Store.update { it.copy(fpsCap = v) } }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (!flat) SliderRow("Množstvo hviezd a častíc", s.particles, 0.3f..2f, "${"%.1f".format(s.particles)}×") { v -> Store.update { it.copy(particles = v) } }
                        SliderRow("Rozostup orbov (veľkosť gule)", lay.spread, 0.6f..2.2f, "${(lay.spread * 100).toInt()} %") { v -> Store.editLayout(profile) { it.copy(spread = v) } }
                        T("Platí pre: ${sk.orbit.launcher.data.Profiles.label(profile)}. Každý displej a orientácia má vlastný rozostup. Pri väčšom rozostupe orby zasahujú aj nad panely.",
                            11.sp, H.Faint, Modifier.padding(horizontal = 6.dp), lines = 3)
                        SliderRow("Veľkosť orbov", s.orbScale, 0.6f..1.5f, "${(s.orbScale * 100).toInt()} %") { v -> Store.update { it.copy(orbScale = v) } }

                    }
                    "layout" -> {
                        Section("Rozloženie panelov")
                        MenuRow(Icons.Filled.Edit, "Upraviť veľkosť panelov a widgetov", onClick = onEditLayout)
                        T("Úprava platí pre aktuálny displej a orientáciu: ${sk.orbit.launcher.data.Profiles.label(profile)}.", 11.sp, H.Faint, Modifier.padding(horizontal = 6.dp), lines = 2)
                        Toggle("Prichytávať k mriežke", "Pri zmene veľkosti sa rozmery zarovnajú na mriežku", s.snapGrid) { v -> Store.update { it.copy(snapGrid = v) } }
                        if (s.snapGrid) Row(Modifier.padding(horizontal = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(8f, 12f, 16f, 24f, 32f).forEach { g -> Pill("${g.toInt()} dp", s.gridStep == g) { Store.update { it.copy(gridStep = g) } } }
                        }

                        Section("Na šírku (rozložený Fold)")
                        Toggle("Horná lišta", "Logo, stavové čipy, hodiny", s.topBar) { v -> Store.update { it.copy(topBar = v) } }
                        Toggle("Ľavý panel „Dnes“", "Hodiny, počasie, batéria, udalosti, naposledy", s.leftPanel) { v -> Store.update { it.copy(leftPanel = v) } }
                        Toggle("Pravý panel", "Poznámka, prehľad, log", s.rightPanel) { v -> Store.update { it.copy(rightPanel = v) } }

                        Section("Na výšku")
                        Toggle("Horný widget", "Hodiny, počasie, batéria, najbližšia udalosť", s.topWidget) { v -> Store.update { it.copy(topWidget = v) } }

                        Section("Spodné lišty (obe orientácie)")
                        Toggle("Lišta vyhľadávania aplikácií", "Ťuknutím do nej sa otvorí zoznam všetkých aplikácií", s.searchBar) { v -> Store.update { it.copy(searchBar = v) } }
                        Toggle("Lišta posledných aplikácií", null, s.recentBar) { v -> Store.update { it.copy(recentBar = v) } }

                    }
                    "clock" -> {
                        Toggle("Zobraziť sekundy", null, s.seconds) { v -> Store.update { it.copy(seconds = v) } }
                        Toggle("Počasie", "Open-Meteo, bez účtu", s.weather) { v -> Store.update { it.copy(weather = v) } }
                        if (s.weather) {
                            var city by remember { mutableStateOf(s.city) }
                            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                GlassField(city, { city = it }, "Mesto (prázdne = poloha)", Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                GlassButton("Uložiť", primary = true) {
                                    Store.update { it.copy(city = city.trim()) }
                                    Weather.state.value = null
                                }
                            }
                            if (s.city.isBlank() && !Weather.hasLocation(ctx)) {
                                Spacer(Modifier.height(6.dp))
                                GlassButton("Povoliť polohu pre počasie", modifier = Modifier.padding(horizontal = 6.dp), onClick = onAskLocation)
                            }
                            if (werr != null) T(werr ?: "", 11.sp, H.Orange, Modifier.padding(6.dp))
                        }

                    }
                    "drawer" -> {
                        T("Štýl", 14.sp, H.Text, Modifier.padding(start = 6.dp))
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            sk.orbit.launcher.data.DrawerStyle.entries.forEach { v -> Pill(v.label, s.drawerStyle == v) { Store.update { it.copy(drawerStyle = v) } } }
                        }
                        Spacer(Modifier.height(10.dp))
                        T("Zoradiť", 14.sp, H.Text, Modifier.padding(start = 6.dp))
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.padding(horizontal = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            sk.orbit.launcher.data.DrawerSort.entries.forEach { v -> Pill(v.label, s.drawerSort == v) { Store.update { it.copy(drawerSort = v) } } }
                        }
                        Spacer(Modifier.height(6.dp))
                        Toggle("Naposledy použité hore", null, s.drawerRecent) { v -> Store.update { it.copy(drawerRecent = v) } }
                        Toggle("Aplikácie pracovného profilu", null, s.showWork) { v -> Store.update { it.copy(showWork = v) } }
                        Toggle("Abecedný posuvník", "S vlnou písmen; ovládať sa dá aj z ľavého okraja", s.alphabet) { v -> Store.update { it.copy(alphabet = v) } }
                        Toggle("Hneď zobraziť klávesnicu", null, s.autoKeyboard) { v -> Store.update { it.copy(autoKeyboard = v) } }
                        Toggle("Vyhľadávanie dole", "Lišta na hľadanie a ikona nastavení v spodnej časti zoznamu aplikácií", s.drawerSearchBottom) { v -> Store.update { it.copy(drawerSearchBottom = v) } }
                        SliderRow("Veľkosť ikon", s.drawerIconSize, 28f..64f, "${s.drawerIconSize.toInt()} dp") { v -> Store.update { it.copy(drawerIconSize = Math.round(v).toFloat()) } }
                        MenuRow(Icons.Filled.VisibilityOff, "Skryté aplikácie (${s.hidden.size})") { showHidden = true }

                    }
                    "notif" -> {
                        val nOn = sk.orbit.launcher.data.Badges.enabled(ctx)
                        MenuRow(Icons.Filled.Settings, if (nOn) "Prístup k notifikáciám: povolený" else "Povoliť prístup k notifikáciám") {
                            sk.orbit.launcher.data.Badges.openAccess(ctx)
                        }
                        Toggle("Odznaky s počtom", "Na orboch, priečinkoch, v zozname a lište", s.badges) { v -> Store.update { it.copy(badges = v) } }
                        Toggle("Krátky text pod orbom", "Text notifikácie pod orbom na ploche", s.notifTextOrb) { v -> Store.update { it.copy(notifTextOrb = v) } }
                        Toggle("Krátky text v priečinku a zozname", "V otvorenom priečinku a v zozname aplikácií", s.notifText) { v -> Store.update { it.copy(notifText = v) } }
                        Toggle("Orb notifikácií", "Objaví sa len keď prídu notifikácie; ťuknutím zobrazí ich zoznam", s.notifOrb) { v -> Store.update { it.copy(notifOrb = v) } }
                        Toggle("Spotify orb pri slúchadlách", "Objaví sa po pripojení slúchadiel, po odpojení zmizne", s.headphoneOrb) { v -> Store.update { it.copy(headphoneOrb = v) } }
                        Toggle("Orb nákupného zoznamu", "Objaví sa, keď je v zozname položka; nové číta z udalosti „Nákupný zoznam“ v kalendári", s.shopOrb) { v -> Store.update { it.copy(shopOrb = v) } }

                    }
                    "gest" -> {
                        CoreActionRow("Jedno ťuknutie na stred gule", s.coreTap) { pickCore = false }
                        CoreActionRow("Dvojité ťuknutie na stred gule", s.coreAction) { pickCore = true }
                        Toggle("Gesto späť vráti orby do východzej polohy", "Švihnutie z boku (krok späť) na ploche otočí orby hneď domov", s.backHome) { v -> Store.update { it.copy(backHome = v) } }
                        Toggle("Potiahnutie nadol otvorí notifikácie", "Ťah nadol na prázdnom mieste mimo gule", s.pullDownNotif) { v -> Store.update { it.copy(pullDownNotif = v) } }
                        Toggle("Dvojité ťuknutie zamkne obrazovku", "Na prázdne miesto plochy, mimo orbov a stredu", s.doubleTapLock) { v -> Store.update { it.copy(doubleTapLock = v) } }
                        if (s.doubleTapLock) {
                            MenuRow(Icons.Filled.Settings,
                                if (sk.orbit.launcher.data.Lock.serviceOn) "Služba zamknutia (Dostupnosť): zapnutá" else "Zapnúť službu zamknutia – biometria ostane") {
                                sk.orbit.launcher.data.Lock.openAccessibility(ctx)
                            }
                            MenuRow(Icons.Filled.Settings,
                                if (sk.orbit.launcher.data.Lock.enabled(ctx)) "Záložné zamykanie (správca zariadenia): povolené" else "Záložné zamykanie cez správcu zariadenia") {
                                sk.orbit.launcher.data.Lock.requestAdmin(ctx)
                            }
                            T("Služba Dostupnosti zamyká ako tlačidlo – odtlačok a tvár potom fungujú. Správca zariadenia sa použije, len keď služba nie je zapnutá, a po ňom systém pýta PIN.",
                                11.sp, H.Faint, Modifier.padding(horizontal = 6.dp), lines = 3)
                        }

                    }
                    "perm" -> {
                        Toggle("Kalendár", "Udalosti v paneli a widgete", Agenda.hasPermission(ctx)) { onAskCalendar() }

                    }
                    "backup" -> {
                        MenuRow(Icons.Filled.Save, "Vytvoriť zálohu launchera a nastavení") {
                            backupL.launch("orbit-zaloha-" + java.time.LocalDate.now() + ".json")
                        }
                        MenuRow(Icons.Filled.Restore, "Obnoviť zo zálohy") { restoreL.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                        T("Záloha obsahuje orby, priečinky, poradie aplikácií, rozloženie panelov pre každý displej, všetky nastavenia, premenovania, skryté aplikácie aj poznámku.",
                            11.sp, H.Faint, Modifier.padding(horizontal = 6.dp), lines = 3)

                    }
                    "about" -> {
                        MenuRow(Icons.Filled.Settings, "Nastaviť Orbit ako predvolený launcher", onClick = onDefaultLauncher)
                        MenuRow(Icons.Filled.Workspaces, "Obnoviť orby podľa Fold Launchera", danger = true) { confirmReset = true }
                        Spacer(Modifier.height(10.dp))
                        T("Orbit Launcher · ťahaj prstom = otáčanie gule orbov · podrž prázdne miesto = pridať orb · podrž orb = menu · dvakrát ťukni na jadro = hlasový asistent · ťukni do vyhľadávania = všetky aplikácie",
                            11.sp, H.Faint, Modifier.padding(6.dp), lines = 4)
                    }
                }
            }
        }
    }
    if (showHidden) HiddenAppsDialog { showHidden = false }
    pickCore?.let { dbl -> CorePicker(dbl) { pickCore = null } }
    if (confirmReset) HoloDialog({ confirmReset = false }, 380.dp) {
        DialogTitle("Obnoviť orby?", "Orby sa nahradia priečinkami Ai grafika, Smart home, Práca, Financie, Socky a aplikáciami Galéria, Fotoaparát, Brave, Telefón.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("Zrušiť", modifier = Modifier.weight(1f)) { confirmReset = false }
            GlassButton("Obnoviť", primary = true, modifier = Modifier.weight(1f)) { confirmReset = false; onResetOrbs() }
        }
    }
}

private val FlatColors = listOf(
    "Svetlosivá" to 0xFFE0E5EC.toInt(), "Piesková" to 0xFFEADFD3.toInt(), "Mätová" to 0xFFC9DCD3.toInt(),
    "Petrolejová" to 0xFF24535A.toInt(), "Fialová" to 0xFF3B3557.toInt(), "Tmavosivá" to 0xFF2A2D33.toInt(),
)

/** Farba pozadia určuje aj to, či ide o svetlú alebo tmavú plochú tému. */
private fun setFlatBg(c: Int) {
    val th = if (Color(c).luminance() < 0.2f) LookTheme.FLAT_DARK else LookTheme.FLAT_LIGHT
    Store.update { it.copy(flatBg = c, theme = th, lastFlat = th) }
}

/** Výber témy: Hologram (pôvodný vzhľad) alebo plochá svetlá / tmavá s vlastnou farbou pozadia. */
@Composable
private fun ThemePage(s: Settings) {
    val flat = s.theme != LookTheme.HOLO
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LookTheme.entries.forEach { th -> ThemeCard(th, s, Modifier.weight(1f)) }
    }
    if (!flat) {
        Spacer(Modifier.height(16.dp))
        T("Hologram je pôvodný vzhľad so sklom, žiarou a vesmírom v pozadí. Všetky jeho nastavenia ostali zachované v časti Guľa a animácie.",
            12.sp, H.Dim, Modifier.padding(horizontal = 6.dp), lines = 4)
        return
    }
    val cur = if (s.flatBg != 0) s.flatBg else if (s.theme == LookTheme.FLAT_LIGHT) FLAT_WHITE.toArgb() else FLAT_DARK.toArgb()
    var custom by remember { mutableStateOf(FlatColors.none { it.second == cur }) }
    Section("Farba pozadia")
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlatColors.forEach { (n, c) -> Pill(n, !custom && cur == c, Color(c)) { custom = false; setFlatBg(c) } }
        Pill("Vlastná", custom) { custom = true }
    }
    if (custom) {
        Spacer(Modifier.height(8.dp))
        ColorPicker(Color(cur)) { c -> setFlatBg(c.toArgb()) }
    }
    T("Svetlo, tiene a farba textu sa prispôsobia samy. Farbu zvýraznenia zmeníš v časti Guľa a animácie.", 11.sp, H.Faint, Modifier.padding(6.dp), lines = 3)
    SliderRow("Vypuklosť", s.flatDepth, 0f..1.8f, "${(s.flatDepth * 100).toInt()} %") { v -> Store.update { it.copy(flatDepth = v) } }
    SliderRow("Jas pozadia", s.flatShade, -1f..1f, "${(s.flatShade * 100).toInt()}") { v -> Store.update { it.copy(flatShade = if (kotlin.math.abs(v) < 0.04f) 0f else v) } }
    Section("Orby")
    Toggle("Plochý kruh", "Orby idú v kruhu okolo stredu namiesto 3D gule", s.flatRing) { v -> Store.update { it.copy(flatRing = v) } }
    Toggle("Drážky dráhy", "Vytlačené čiary, po ktorých idú orby", s.flatGrooves) { v -> Store.update { it.copy(flatGrooves = v) } }
    Toggle("Rám okolo widgetov", "Widgety iných aplikácií sú vo vypuklom boxe ako ostatné prvky", s.flatWidgets) { v -> Store.update { it.copy(flatWidgets = v) } }
    Toggle("Farebné ikony", "Vypnuté: ikony v jednej farbe orbu", !s.holoIcons) { v -> Store.update { it.copy(holoIcons = !v) } }
}

@Composable
private fun ThemeCard(th: LookTheme, s: Settings, modifier: Modifier) {
    val on = s.theme == th
    val acc = LocalAccent.current
    Column(
        modifier.soft(20.dp, if (on) acc.copy(alpha = 0.18f) else tint(Color(0x22103236)), acc.copy(alpha = if (on) 0.8f else 0.16f), inset = on, depth = 4.dp)
            .clickable {
                Store.update { it.copy(theme = th, lastFlat = if (th == LookTheme.HOLO) (if (it.theme == LookTheme.HOLO) it.lastFlat else it.theme) else th,
                    flatBg = if (th == LookTheme.HOLO || th == it.theme) it.flatBg else if (it.theme == LookTheme.HOLO && th == it.lastFlat) it.flatBg else 0) }
            }
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(13.dp))) {
            val c = Offset(size.width / 2, size.height / 2)
            val spots = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)
            val dx = minOf(size.width * 0.3f, 30.dp.toPx()); val dy = 27.dp.toPx(); val r = 9.dp.toPx()
            if (th == LookTheme.HOLO) {
                val a = themeAccent(s)
                drawRect(Color(0xFF02080B))
                drawCircle(Brush.radialGradient(listOf(a.copy(alpha = 0.35f), Color.Transparent), c, 40.dp.toPx()), 40.dp.toPx(), c)
                spots.forEach { (x, y) ->
                    val o = c + Offset(x * dx, y * dy)
                    drawLine(a.copy(alpha = 0.4f), c, o, 1.dp.toPx())
                    drawCircle(Color(0xFF06161A), r, o)
                    drawCircle(a, r, o, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }
                drawCircle(a, 9.dp.toPx(), c)
            } else {
                val p = flatPalOf(if (th == LookTheme.FLAT_LIGHT) FLAT_WHITE else FLAT_DARK, themeAccent(s), s.flatDepth)
                drawRect(p.base)
                spots.forEach { (x, y) -> raisedCircle(p, c + Offset(x * dx, y * dy), r, 2.5.dp.toPx()) }
                drawCircle(p.accent, 9.dp.toPx(), c)
            }
        }
        Spacer(Modifier.height(8.dp))
        T(th.label, 12.sp, if (on) acc else H.Text, weight = if (on) FontWeight.Medium else FontWeight.Normal)
    }
}

/** Akcia pre ťuknutie na stred gule (jedno alebo dvojité). */
@Composable
private fun CoreActionRow(title: String, key: String, onPick: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val label = remember(key) {
        when (key) {
            sk.orbit.launcher.data.Sys.NONE -> "Žiadna akcia"
            sk.orbit.launcher.data.Sys.HOME -> "Návrat orbov do východzej polohy"
            else -> sk.orbit.launcher.data.Apps.labelForKey(ctx, key.ifBlank { sk.orbit.launcher.data.Apps.DEFAULT_CORE }) ?: "Asistent"
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 14.sp, H.Text)
            T(label, 12.sp, H.Dim)
        }
        GlassButton("Zmeniť", onClick = onPick)
    }
}

/** Výber akcie pre stred gule: žiadna, návrat orbov, asistent alebo ľubovoľná aplikácia. */
@Composable
private fun CorePicker(double: Boolean, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val st by Store.settings.collectAsState()
    val targets = remember { sk.orbit.launcher.data.Apps.voiceTargets(ctx) }
    var apps by remember { mutableStateOf(false) }
    val cur = if (double) st.coreAction.ifBlank { sk.orbit.launcher.data.Apps.DEFAULT_CORE } else st.coreTap
    val set: (String) -> Unit = { k -> Store.update { if (double) it.copy(coreAction = k) else it.copy(coreTap = k) } }
    if (apps) {
        AppPicker("Aplikácia pre stred gule", false, emptyList(), { apps = false }) { keys ->
            keys.firstOrNull()?.let(set)
            onDismiss()
        }
        return
    }
    HoloDialog(onDismiss, 460.dp) {
        DialogTitle(if (double) "Dvojité ťuknutie na stred gule" else "Jedno ťuknutie na stred gule", "Vyber, čo sa má stať")
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            @Composable
            fun Opt(key: String, label: String, icon: androidx.compose.ui.graphics.ImageBitmap?, vector: ImageVector?) {
                val on = key == cur
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (on) LocalAccent.current.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable { set(key); onDismiss() }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        if (icon != null) Image(icon, null, Modifier.fillMaxSize())
                        else if (vector != null) Icon(vector, null, tint = LocalAccent.current, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    T(label, 14.sp, H.Text, Modifier.weight(1f), lines = 2)
                    if (on) Icon(Icons.Filled.Check, null, tint = LocalAccent.current, modifier = Modifier.size(18.dp))
                }
            }
            Opt(sk.orbit.launcher.data.Sys.NONE, "Žiadna akcia", null, Icons.Filled.Close)
            Opt(sk.orbit.launcher.data.Sys.HOME, "Návrat orbov do východzej polohy", null, Icons.Filled.Workspaces)
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(LocalAccent.current.copy(alpha = 0.15f)))
            targets.forEach { e -> Opt(e.key, e.label, e.icon, null) }
            MenuRow(Icons.Filled.Apps, "Inú aplikáciu…") { apps = true }
        }
    }
}

/** Riadok hlavného menu nastavení – ťuknutím sa otvorí daná časť. */
@Composable
private fun SettingsCategory(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val acc = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = if (flatState.value != null) 9.dp else 4.dp)
            .soft(18.dp, tint(Color(0x22103236)), acc.copy(alpha = 0.14f), depth = 3.5.dp).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(acc.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = acc, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(title, 15.sp, H.Text, weight = FontWeight.Medium)
            T(sub, 11.sp, H.Dim)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = H.Dim, modifier = Modifier.size(18.dp))
    }
}

// ======================= PÁD =======================

@Composable
fun CrashDialog(text: String, onDismiss: () -> Unit) {
    val clip = LocalClipboardManager.current
    HoloDialog(onDismiss, 560.dp, tall = true) {
        DialogTitle("Launcher minule spadol", "Výpis chyby – môžeš ho skopírovať a poslať")
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x33000000)).padding(10.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                androidx.compose.material3.Text(text, color = H.Dim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("Kopírovať", Icons.Filled.ContentCopy, modifier = Modifier.weight(1f)) { clip.setText(AnnotatedString(text)) }
            GlassButton("Zavrieť", primary = true, modifier = Modifier.weight(1f), onClick = onDismiss)
        }
    }
}


// ======================= NASTAVENIA PANELOV (podržanie) =======================

enum class PanelKind(val title: String) {
    LEFT("Panel „Dnes“"), RIGHT("Pravý panel"), TOP_BAR("Horná lišta"), PORTRAIT_TOP("Horný widget"),
    RECENT("Lišta posledných aplikácií"), SEARCH("Lišta vyhľadávania"),
}

@Composable
fun PanelSettings(kind: PanelKind, onDismiss: () -> Unit, onAskCalendar: () -> Unit, onAskLocation: () -> Unit, onAllSettings: () -> Unit, onEditLayout: () -> Unit) {
    val s by Store.settings.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun up(f: (Settings) -> Settings) = Store.update(f)
    var picking by remember { mutableStateOf<String?>(null) }
    HoloDialog(onDismiss, 460.dp) {
        DialogTitle(kind.title, "Nastavenia tohto panelu")
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            MenuRow(Icons.Filled.Edit, "Zmeniť veľkosť (voľne alebo podľa mriežky)", onClick = onEditLayout)
            if (kind == PanelKind.LEFT || kind == PanelKind.PORTRAIT_TOP || kind == PanelKind.TOP_BAR) {
                TapAppRow("Ťuknutie na hodiny otvorí", s.clockApp, "Budíky (Hodiny)") { picking = "clock" }
                TapAppRow("Ťuknutie na počasie otvorí", s.weatherApp, "Počasie (automaticky)") { picking = "weather" }
            }
            when (kind) {
                PanelKind.LEFT -> {
                    Toggle("Hodiny a dátum", null, s.lpClock) { v -> up { it.copy(lpClock = v) } }
                    Toggle("Počasie", null, s.lpWeather) { v -> up { it.copy(lpWeather = v) } }
                    Toggle("Batéria, úložisko a RAM", null, s.lpDevice) { v -> up { it.copy(lpDevice = v) } }
                    SliderRow("Udalosti z kalendára", s.lpEvents.toFloat(), 0f..6f, if (s.lpEvents == 0) "skryté" else "${s.lpEvents}") { v -> up { it.copy(lpEvents = Math.round(v)) } }
                    Toggle("Budík", null, s.lpAlarm) { v -> up { it.copy(lpAlarm = v) } }
                    SliderRow("Naposledy spustené", s.lpRecent.toFloat(), 0f..8f, if (s.lpRecent == 0) "skryté" else "${s.lpRecent}") { v -> up { it.copy(lpRecent = Math.round(v)) } }
                    if (!Agenda.hasPermission(ctx)) MenuRow(Icons.Filled.Settings, "Povoliť kalendár", onClick = onAskCalendar)
                    if (s.city.isBlank() && !Weather.hasLocation(ctx)) MenuRow(Icons.Filled.Settings, "Povoliť polohu pre počasie", onClick = onAskLocation)
                    PanelCommon(s, ::up)
                    Toggle("Zobraziť tento panel", null, s.leftPanel) { v -> up { it.copy(leftPanel = v) } }
                }
                PanelKind.RIGHT -> {
                    Toggle("Poznámka", null, s.rpNote) { v -> up { it.copy(rpNote = v) } }
                    Toggle("Prehľad", null, s.rpStats) { v -> up { it.copy(rpStats = v) } }
                    SliderRow("Riadky logu", s.rpLog.toFloat(), 0f..14f, if (s.rpLog == 0) "skrytý" else "${s.rpLog}") { v -> up { it.copy(rpLog = Math.round(v)) } }
                    PanelCommon(s, ::up)
                    Toggle("Zobraziť tento panel", null, s.rightPanel) { v -> up { it.copy(rightPanel = v) } }
                }
                PanelKind.TOP_BAR -> {
                    Toggle("Stavové čipy", "Batéria, Wi-Fi, počasie, budík…", s.topChips) { v -> up { it.copy(topChips = v) } }
                    Toggle("Sekundy", null, s.seconds) { v -> up { it.copy(seconds = v) } }
                    Toggle("Zobraziť hornú lištu", null, s.topBar) { v -> up { it.copy(topBar = v) } }
                }
                PanelKind.PORTRAIT_TOP -> {
                    Toggle("Počasie", null, s.ptWeather) { v -> up { it.copy(ptWeather = v) } }
                    Toggle("Batéria", null, s.ptBattery) { v -> up { it.copy(ptBattery = v) } }
                    Toggle("Udalosť a budík", null, s.ptChips) { v -> up { it.copy(ptChips = v) } }
                    Toggle("Sekundy", null, s.seconds) { v -> up { it.copy(seconds = v) } }
                    if (s.city.isBlank() && !Weather.hasLocation(ctx)) MenuRow(Icons.Filled.Settings, "Povoliť polohu pre počasie", onClick = onAskLocation)
                    if (flatState.value == null) SliderRow("Priehľadnosť skla", s.panelAlpha, 0.2f..1.8f, "${(s.panelAlpha * 100).toInt()} %") { v -> up { it.copy(panelAlpha = v) } }
                    Toggle("Zobraziť horný widget", null, s.topWidget) { v -> up { it.copy(topWidget = v) } }
                }
                PanelKind.RECENT -> {
                    SliderRow("Počet aplikácií", s.recentCount.toFloat(), 3f..10f, "${s.recentCount}") { v -> up { it.copy(recentCount = Math.round(v)) } }
                    Toggle("Zobraziť lištu", null, s.recentBar) { v -> up { it.copy(recentBar = v) } }
                }
                PanelKind.SEARCH -> {
                    Toggle("Tlačidlo hlasového asistenta", null, s.searchMic) { v -> up { it.copy(searchMic = v) } }
                    Toggle("Zobraziť lištu", "Bez nej otvoríš zoznam aplikácií podržaním prázdneho miesta", s.searchBar) { v -> up { it.copy(searchBar = v) } }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("Všetky nastavenia", Icons.Filled.Settings, modifier = Modifier.weight(1f), onClick = onAllSettings)
            GlassButton("Hotovo", Icons.Filled.Check, primary = true, modifier = Modifier.weight(1f), onClick = onDismiss)
        }
    }
    val pk = picking
    if (pk != null && !pk.endsWith(":app")) HoloDialog({ picking = null }, 420.dp) {
        DialogTitle(if (pk == "clock") "Hodiny" else "Počasie", "Čo sa má otvoriť po ťuknutí")
        MenuRow(Icons.Filled.Check, if (pk == "clock") "Predvolené – budíky (Hodiny)" else "Predvolené – aplikácia počasia") {
            up { if (pk == "clock") it.copy(clockApp = "") else it.copy(weatherApp = "") }; picking = null
        }
        if (pk == "weather") {
            val ctx2 = androidx.compose.ui.platform.LocalContext.current
            val extras = remember { Apps.hiddenWeatherApps(ctx2) }
            extras.forEach { e ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { up { it.copy(weatherApp = e.key) }; picking = null }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp)) { e.icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
                    Spacer(Modifier.width(14.dp))
                    T(e.label, 14.sp, H.Text, Modifier.weight(1f))
                }
            }
        }
        MenuRow(Icons.Filled.Apps, "Vybrať inú aplikáciu…") { picking = pk + ":app" }
    }
    if (pk != null && pk.endsWith(":app")) AppPicker(if (pk.startsWith("clock")) "Aplikácia pre hodiny" else "Aplikácia pre počasie", false, emptyList(), { picking = null }) { keys ->
        val k = keys.firstOrNull() ?: ""
        up { if (pk.startsWith("clock")) it.copy(clockApp = k) else it.copy(weatherApp = k) }
        picking = null
    }
}

@Composable
private fun TapAppRow(title: String, key: String, default: String, onPick: () -> Unit) {
    val apps by Apps.list.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val a = apps.firstOrNull { it.key == key }
    val extraLabel = remember(key) { if (key.startsWith(Apps.ACT)) Apps.labelForKey(ctx, key) else null }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 14.sp, H.Text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (a != null) {
                    val ic = rememberIcon(a.key)
                    Box(Modifier.size(18.dp)) { if (ic != null) Image(ic, null, Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(6.dp))
                }
                T(a?.label ?: extraLabel ?: default, 12.sp, H.Dim)
            }
        }
        GlassButton("Zmeniť", onClick = onPick)
    }
}

@Composable
private fun PanelCommon(s: Settings, up: ((Settings) -> Settings) -> Unit) {
    SliderRow("Šírka bočných panelov", s.panelWidth, 0.7f..1.4f, "${(s.panelWidth * 100).toInt()} %") { v -> up { it.copy(panelWidth = v) } }
    if (flatState.value == null) SliderRow("Priehľadnosť skla", s.panelAlpha, 0.2f..1.8f, "${(s.panelAlpha * 100).toInt()} %") { v -> up { it.copy(panelAlpha = v) } }
}
