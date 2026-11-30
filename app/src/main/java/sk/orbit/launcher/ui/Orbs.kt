package sk.orbit.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.Orb
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.rememberIcon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()

/** Geometria rozloženia orbov okolo jadra (v pixeloch). */
class OrbitGeom(w: Float, h: Float, val n: Int, scale: Float, dens: Float) {
    val label = 36f * dens
    private val pad = 6f * dens
    val d: Float
    val rx: Float
    val ry: Float
    val center: Offset
    val coreR: Float
    val rings = if (n > 12) 2 else 1
    private val outerN = if (rings == 2) ceil(n * 0.58f).toInt() else n
    private val innerN = n - outerN

    init {
        val d0 = (min(w, h) * 0.2f * scale).coerceIn(50f * dens, 140f * dens)
        fun rxOf(d: Float) = (w / 2 - d * 0.85f - pad).coerceAtLeast(d)
        fun ryOf(d: Float) = ((h - label) / 2 - d / 2 - pad).coerceAtLeast(d)
        var dd = d0
        if (n > 0) {
            val a = rxOf(d0); val b = ryOf(d0)
            val p = TAU * sqrt((a * a + b * b) / 2f)
            dd = min(dd, p / outerN * 0.8f)
            if (innerN > 0) dd = min(dd, p * 0.6f / innerN * 0.8f)
        }
        d = dd.coerceAtLeast(34f * dens)
        rx = rxOf(d)
        ry = ryOf(d)
        center = Offset(w / 2, label / 2 + h / 2)
        val inner = if (rings == 2) 0.6f else 1f
        coreR = (min(rx, ry) * inner - d * 0.65f).coerceAtLeast(30f * dens)
    }

    fun pos(i: Int, t: Float): Offset {
        val outer = i < outerN
        val m = if (outer) outerN else innerN
        val j = if (outer) i else i - outerN
        val a = -PI.toFloat() / 2 + TAU * j / m.coerceAtLeast(1) + (if (outer) 0f else PI.toFloat() / m.coerceAtLeast(1)) +
            t * 0.010f * (if (outer) 1f else -1.4f)
        val k = if (outer) 1f else 0.6f
        return Offset(center.x + cos(a) * rx * k, center.y + sin(a) * ry * k)
    }
}

/** Stredná časť plochy – jadro, dráhy a orby. */
@Composable
fun OrbitArea(
    orbs: List<Orb>, s: Settings, time: FloatState, galaxy: Galaxy, modifier: Modifier,
    onOrb: (Orb) -> Unit, onOrbLong: (Orb) -> Unit, onCore: () -> Unit, onEmptyLong: () -> Unit,
) {
    val acc = LocalAccent.current
    val dens = LocalDensity.current
    BoxWithConstraints(modifier) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val geom = remember(wPx, hPx, orbs.size, s.orbScale) { OrbitGeom(wPx, hPx, orbs.size, s.orbScale, dens.density) }
        val core by rememberUpdatedState(onCore)
        val empty by rememberUpdatedState(onEmptyLong)
        Canvas(
            Modifier.fillMaxSize().pointerInput(geom) {
                detectTapGestures(
                    onTap = { p -> if (hypot(p.x - geom.center.x, p.y - geom.center.y) < geom.coreR * 1.1f) core() },
                    onLongPress = { empty() },
                )
            }
        ) {
            if (size.width < 2f || size.height < 2f) return@Canvas
            val t = time.floatValue * s.speed
            val tr = if (s.rotateOrbs) t else 0f
            val dp = density
            // obežná dráha orbov
            drawOval(
                acc.copy(alpha = 0.12f), Offset(geom.center.x - geom.rx, geom.center.y - geom.ry), Size(geom.rx * 2, geom.ry * 2),
                style = Stroke(1f * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * dp, 9f * dp), t * 8f * dp)),
            )
            if (geom.rings == 2) drawOval(
                acc.copy(alpha = 0.09f), Offset(geom.center.x - geom.rx * 0.6f, geom.center.y - geom.ry * 0.6f), Size(geom.rx * 1.2f, geom.ry * 1.2f),
                style = Stroke(1f * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * dp, 9f * dp), -t * 8f * dp)),
            )
            // spojnice k orbom s putujúcim impulzom
            if (s.orbLines) for (i in 0 until geom.n) {
                val p = geom.pos(i, tr)
                val dir = Offset(p.x - geom.center.x, p.y - geom.center.y)
                val len = hypot(dir.x, dir.y).coerceAtLeast(1f)
                val from = geom.center + dir * (geom.coreR * 0.9f / len)
                val to = p - dir * (geom.d * 0.55f / len)
                drawLine(Brush.linearGradient(listOf(acc.copy(alpha = 0.02f), acc.copy(alpha = 0.16f)), from, to), from, to, 0.8f * dp)
                val f = (t * 0.22f + i * 0.137f) % 1f
                val q = from + (to - from) * f
                drawCircle(acc.copy(alpha = 0.7f * (1f - f)), 1.8f * dp, q)
            }
            drawCore(s.core, galaxy, t, geom.center, geom.coreR, acc)
        }
        orbs.forEachIndexed { i, o ->
            key(o.id) { OrbItem(o, i, geom, time, s, acc, onOrb, onOrbLong) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OrbItem(
    o: Orb, i: Int, geom: OrbitGeom, time: FloatState, s: Settings, global: Color,
    onOrb: (Orb) -> Unit, onOrbLong: (Orb) -> Unit,
) {
    val dens = LocalDensity.current
    val dDp = with(dens) { geom.d.toDp() }
    val labelDp = with(dens) { geom.label.toDp() }
    val col = accentOf(o.color, global)
    val style = if (o.style >= 0) o.style else (i * 3 + 1) % 5
    val apps by Apps.list.collectAsState()
    val name = o.name.ifBlank { apps.firstOrNull { it.key == o.app }?.label ?: if (o.folder) "Priečinok" else "Aplikácia" }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, label = "press")
    Box(
        Modifier
            .size(dDp * 1.8f, dDp + labelDp)
            .graphicsLayer {
                val t = time.floatValue * s.speed
                val p = geom.pos(i, if (s.rotateOrbs) t else 0f)
                translationX = p.x - size.width / 2
                translationY = p.y - geom.label - geom.d / 2 + sin(t * 0.8f + i * 1.3f) * 3f * density
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.height(labelDp), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                T(name, 11.sp, H.Dim)
                if (o.folder) T("${o.apps.size}", 14.sp, H.Text, weight = FontWeight.Light)
                Spacer(Modifier.height(3.dp))
            }
            Box(
                Modifier
                    .size(dDp)
                    .graphicsLayer { val k = 1f - 0.08f * press; scaleX = k; scaleY = k }
                    .clip(CircleShape)
                    .combinedClickable(src, indication = null, onClick = { onOrb(o) }, onLongClick = { onOrbLong(o) }),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) { drawOrbShell(col, style, time.floatValue * s.speed + i * 3.1f, o.folder, press) }
                if (o.folder) {
                    val keys = o.apps.take(6)
                    keys.forEachIndexed { j, k -> key(k) { MiniIcon(k, j, keys.size, dDp, geom.d, time, s.speed, s.holoIcons, col) } }
                } else {
                    val ic = rememberIcon(o.app)
                    if (ic != null) Image(
                        ic, null,
                        Modifier.size(dDp * 0.48f).graphicsLayer {
                            val k = 1f + 0.035f * sin(time.floatValue * s.speed * 1.4f + i)
                            scaleX = k; scaleY = k
                        },
                        colorFilter = if (s.holoIcons) holoFilter(col) else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniIcon(k: String, j: Int, m: Int, dDp: androidx.compose.ui.unit.Dp, dPx: Float, time: FloatState, speed: Float, holo: Boolean, col: Color) {
    val ic = rememberIcon(k) ?: return
    Image(
        ic, null,
        Modifier
            .size(dDp * (if (m <= 3) 0.3f else 0.25f))
            .graphicsLayer {
                val a = time.floatValue * speed * 0.35f + j * TAU / m
                val r = dPx * (if (m == 1) 0f else 0.27f)
                translationX = cos(a) * r
                translationY = sin(a) * r
            }
            .clip(CircleShape),
        colorFilter = if (holo) holoFilter(col) else null,
    )
}

/** Okno otvoreného priečinka – aplikácie ako svietiace bubliny, ktoré jemne plávajú. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderWindow(
    o: Orb, time: FloatState, speed: Float, holo: Boolean, modifier: Modifier,
    onClose: () -> Unit, onLaunch: (String) -> Unit, onLong: (String) -> Unit, onAdd: () -> Unit, onEdit: () -> Unit,
) {
    val global = LocalAccent.current
    val acc = accentOf(o.color, global)
    val apps by Apps.list.collectAsState()
    val keys = o.apps.filter { k -> apps.any { it.key == k } }
    Column(
        modifier
            .background(Color(0xC0030A0C), RoundedCornerShape(26.dp))
            .glass(acc, 26.dp, 1.2f)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Opustiť", Icons.AutoMirrored.Filled.ArrowBack, onClick = onClose)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                T(o.name.ifBlank { "Priečinok" }, 22.sp, H.Text, weight = FontWeight.Light)
                T(itemsText(keys.size), 11.sp, H.Dim)
            }
            GlassButton("", Icons.Filled.Edit, onClick = onEdit)
            Spacer(Modifier.width(8.dp))
            GlassButton("Pridať", Icons.Filled.Add, primary = true, onClick = onAdd)
        }
        if (keys.isEmpty()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                T("Priečinok je prázdny", 15.sp, H.Dim)
                Spacer(Modifier.height(14.dp))
                GlassButton("Pridať aplikácie", Icons.Filled.Add, primary = true, onClick = onAdd)
            }
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = (maxWidth / 104.dp).toInt().coerceAtLeast(3)
            val cellW = maxWidth / cols
            val cellH = 118.dp
            val rows = (keys.size + cols - 1) / cols
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().height(cellH * rows + 24.dp)) {
                    keys.forEachIndexed { i, k ->
                        key(k) {
                            val row = i / cols
                            val c = i % cols
                            val h = abs(k.hashCode())
                            val bubble = when (h % 5) { 3 -> H.Purple; 4 -> H.Orange; else -> acc }
                            val jx = ((h / 7) % 21 - 10)
                            val jy = ((h / 13) % 17 - 8)
                            Box(
                                Modifier
                                    .offset(cellW * c + (if (row % 2 == 1) cellW * 0.12f else 0.dp) + jx.dp - (if (c == cols - 1 && row % 2 == 1) cellW * 0.2f else 0.dp), cellH * row + 12.dp + jy.dp)
                                    .width(cellW)
                                    .graphicsLayer {
                                        val t = time.floatValue * speed
                                        translationX = sin(t * 0.5f + i * 1.7f) * 5f * density
                                        translationY = cos(t * 0.43f + i * 2.3f) * 6f * density
                                    },
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Bubble(k, apps.firstOrNull { it.key == k }?.label ?: "", bubble, holo, time, i, speed,
                                    onClick = { onLaunch(k) }, onLong = { onLong(k) })
                            }
                        }
                    }
                }
            }
        }
    }
}

fun itemsText(n: Int) = when (n) {
    1 -> "1 položka"
    in 2..4 -> "$n položky"
    else -> "$n položiek"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(k: String, label: String, col: Color, holo: Boolean, time: FloatState, i: Int, speed: Float, onClick: () -> Unit, onLong: () -> Unit) {
    val ic = rememberIcon(k)
    Column(
        Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val pulse = 0.85f + 0.15f * sin(time.floatValue * speed * 1.3f + i)
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.55f * pulse), col.copy(alpha = 0.12f), Color.Transparent), center, r), r, center)
                drawCircle(col.copy(alpha = 0.45f), r * 0.72f, center, style = Stroke(1f * density))
            }
            if (ic != null) Image(ic, null, Modifier.size(42.dp).clip(CircleShape), colorFilter = if (holo) holoFilter(col) else null)
        }
        Text2(label)
    }
}

@Composable
private fun Text2(label: String) {
    androidx.compose.material3.Text(
        label, color = H.Text, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center, lineHeight = 13.sp, modifier = Modifier.padding(horizontal = 4.dp),
    )
}
