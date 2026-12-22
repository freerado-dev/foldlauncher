package sk.orbit.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sk.orbit.launcher.data.OrbitWidgetView
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.WidgetItem
import sk.orbit.launcher.data.Widgets
import sk.orbit.launcher.data.norm
import kotlin.math.roundToInt

/** Widgety iných aplikácií na ploche – voľne umiestnené, v režime úprav sa dajú presúvať a meniť ich veľkosť. */
@Composable
fun AppWidgetsLayer(profile: String, edit: Boolean, s: Settings, onMenu: (WidgetItem) -> Unit) {
    val items by Widgets.items.collectAsState()
    Box(Modifier.fillMaxSize()) {
        items.filter { it.profile == profile }.forEach { w -> key(w.id) { FloatingWidget(w, edit, s, onMenu) } }
    }
}

@Composable
private fun FloatingWidget(item: WidgetItem, edit: Boolean, s: Settings, onMenu: (WidgetItem) -> Unit) {
    val acc = LocalAccent.current
    var lx by remember { mutableStateOf<Float?>(null) }
    var ly by remember { mutableStateOf<Float?>(null) }
    var lw by remember { mutableStateOf<Float?>(null) }
    var lh by remember { mutableStateOf<Float?>(null) }
    val x = lx ?: item.x; val y = ly ?: item.y; val w = lw ?: item.w; val h = lh ?: item.h
    val menu by rememberUpdatedState(onMenu)
    val cur by rememberUpdatedState(item)
    fun snap(v: Float) = if (s.snapGrid) (v / s.gridStep).roundToInt() * s.gridStep else v
    fun commit() {
        val n = cur.copy(x = snap(lx ?: cur.x), y = snap(ly ?: cur.y), w = snap(lw ?: cur.w).coerceAtLeast(60f), h = snap(lh ?: cur.h).coerceAtLeast(40f))
        lx = null; ly = null; lw = null; lh = null
        Widgets.update(n)
    }
    val info = remember(item.id) { Widgets.info(item.id) }
    // plochá téma: vypuklý je priamo okraj widgetu – jeho veľkosť ani obsah sa nemenia
    val frame = if (s.flatWidgets) flatState.value else null
    val ctx = LocalContext.current
    val corner = remember(ctx) {
        val sys = if (android.os.Build.VERSION.SDK_INT >= 31) runCatching {
            ctx.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / ctx.resources.displayMetrics.density
        }.getOrDefault(0f) else 0f
        if (sys > 0f) sys.coerceIn(12f, 32f) else 22f
    }
    Box(Modifier.offset(x.dp, y.dp).size(w.dp, h.dp)) {
        // pozadie podľa témy: vlastné pozadie widgetu sa odstráni a pod ním je box v štýle launchera
        val themed = item.themed && info != null
        if ((frame != null || themed) && info != null) {
            // systém necháva okolo obsahu widgetu vlastný okraj; box musí sedieť presne na obsahu
            val dens = ctx.resources.displayMetrics.density
            val own = remember(item.id) {
                runCatching { android.appwidget.AppWidgetHostView.getDefaultPaddingForWidget(ctx, info.provider, null) }.getOrNull() ?: android.graphics.Rect()
            }
            Box(Modifier.fillMaxSize().padding((own.left / dens).dp, (own.top / dens).dp, (own.right / dens).dp, (own.bottom / dens).dp).then(
                if (frame != null) Modifier.raised(frame, corner.dp)
                else Modifier.background(tint(Color(0xC0030A0C)), RoundedCornerShape(corner.dp)).then(if (flatState.value == null) Modifier.glass(acc, corner.dp) else Modifier)
            ))
        }
        val wStyle = if (themed) sk.orbit.launcher.data.WidgetStyle(H.Bg.toArgb(), H.Text.toArgb()) else null
        if (info == null) {
            Box(Modifier.fillMaxSize().glass(acc, 18.dp).clickable { menu(cur) }, contentAlignment = Alignment.Center) {
                T("Widget nie je dostupný – ťukni", 12.sp, H.Dim)
            }
        } else {
            AndroidView(
                factory = { c ->
                    Widgets.host.createView(c, item.id, info).also { v ->
                        (v as? OrbitWidgetView)?.onLong = { menu(cur) }
                    }
                },
                update = { v ->
                    (v as? OrbitWidgetView)?.editing = edit
                    (v as? OrbitWidgetView)?.style = wStyle
                    (v as? OrbitWidgetView)?.onLong = { menu(cur) }
                    Widgets.applySize(v as android.appwidget.AppWidgetHostView, w, h)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (edit) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    acc.copy(alpha = 0.9f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
            }
            // presun – chyť stred
            Row(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(10.dp)).background(tint(Color(0xCC020809)))
                    .border(1.dp, acc.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(onDragEnd = { commit() }, onDragCancel = { lx = null; ly = null }) { ch, d ->
                            ch.consume()
                            lx = (lx ?: cur.x) + d.x / density
                            ly = (ly ?: cur.y) + d.y / density
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.OpenWith, null, tint = acc, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                T("${w.roundToInt()} × ${h.roundToInt()}", 12.sp, H.Text, weight = FontWeight.Medium)
            }
            // zmena veľkosti – pravý dolný roh
            Box(
                Modifier.align(Alignment.BottomEnd).offset((-6).dp, (-6).dp).size(36.dp).clip(CircleShape)
                    .background(acc.copy(alpha = 0.35f)).border(1.5.dp, acc, CircleShape)
                    .pointerInput(Unit) {
                        detectDragGestures(onDragEnd = { commit() }, onDragCancel = { lw = null; lh = null }) { ch, d ->
                            ch.consume()
                            lw = ((lw ?: cur.w) + d.x / density).coerceAtLeast(60f)
                            lh = ((lh ?: cur.h) + d.y / density).coerceAtLeast(40f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { T("⤡", 16.sp, H.Text, weight = FontWeight.Bold) }
            // odstrániť
            Box(
                Modifier.align(Alignment.TopEnd).offset((-6).dp, 6.dp).size(30.dp).clip(CircleShape).background(H.Red.copy(alpha = 0.85f))
                    .clickable { Widgets.remove(cur.id) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, "Odstrániť", tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
    }
}

/** Výber widgetu zo všetkých nainštalovaných aplikácií (s náhľadom). */
@Composable
fun WidgetPicker(onDismiss: () -> Unit, onPick: (AppWidgetProviderInfo) -> Unit) {
    val ctx = LocalContext.current
    val acc = LocalAccent.current
    val pm = ctx.packageManager
    var q by remember { mutableStateOf("") }
    val all = remember {
        runCatching { Widgets.manager.installedProviders }.getOrDefault(emptyList()).map { info ->
            val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() }.getOrDefault(info.provider.packageName)
            Triple(info, app, runCatching { info.loadLabel(pm) }.getOrDefault(info.provider.className))
        }.sortedWith(compareBy({ it.second.lowercase() }, { it.third.lowercase() }))
    }
    val nq = norm(q.trim())
    val list = remember(all, nq) { if (nq.isEmpty()) all else all.filter { norm(it.second).contains(nq) || norm(it.third).contains(nq) } }
    HoloDialog(onDismiss, 520.dp, tall = true) {
        DialogTitle("Pridať widget", "${all.size} widgetov z aplikácií")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, null, tint = acc, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            GlassField(q, { q = it }, "Hľadať widget alebo aplikáciu…")
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.first.provider.flattenToString() }) { (info, app, label) ->
                val dpi = ctx.resources.displayMetrics.densityDpi
                val icon by produceState<ImageBitmap?>(null, info) {
                    value = withContext(Dispatchers.IO) { runCatching { info.loadIcon(ctx, dpi)?.toBitmap(72, 72)?.asImageBitmap() }.getOrNull() }
                }
                val preview by produceState<ImageBitmap?>(null, info) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            info.loadPreviewImage(ctx, dpi)?.let { d ->
                                val ww = d.intrinsicWidth.coerceIn(1, 600); val hh = d.intrinsicHeight.coerceIn(1, 600)
                                d.toBitmap(ww, hh).asImageBitmap()
                            }
                        }.getOrNull()
                    }
                }
                val dens = ctx.resources.displayMetrics.density
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                        .background(tint(Color(0x22103236))).clickable { onPick(info) }.padding(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp)) { icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            T(label, 14.sp, H.Text, weight = FontWeight.Medium)
                            T("$app · ${(info.minWidth / dens).roundToInt()} × ${(info.minHeight / dens).roundToInt()} dp", 11.sp, H.Dim)
                        }
                    }
                    preview?.let {
                        Spacer(Modifier.height(8.dp))
                        Image(it, null, Modifier.fillMaxWidth().heightIn(max = 140.dp), contentScale = ContentScale.Fit)
                    }
                }
            }
        }
    }
}
