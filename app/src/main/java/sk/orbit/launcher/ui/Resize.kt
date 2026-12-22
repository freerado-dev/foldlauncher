package sk.orbit.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.orbit.launcher.data.Layout
import sk.orbit.launcher.data.Profiles
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.Store
import kotlin.math.roundToInt

/** Ktoré hrany sa dajú ťahať. */
object Edge {
    const val RIGHT = 1
    const val LEFT = 2
    const val BOTTOM = 4
}

/**
 * Prvok s meniteľnou veľkosťou. wDp/hDp = uložená veľkosť (0 = automaticky = defW/defH; null = vyplniť, Dp.Unspecified = podľa obsahu).
 * V režime úprav má na hranách úchyty; po pustení sa rozmer zarovná na mriežku (ak je zapnutá) a uloží.
 * symmetric = šírka sa mení na obe strany (prvok je vycentrovaný).
 */
@Composable
fun ResizeBox(
    edit: Boolean, s: Settings, wDp: Float, hDp: Float, defW: Dp?, defH: Dp?, edges: Int,
    modifier: Modifier = Modifier, xDp: Float = 0f, movable: Boolean = false,
    minW: Float = 120f, maxW: Float = 1400f, minH: Float = 48f, maxH: Float = 1400f,
    onCommit: (w: Float, h: Float, x: Float) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val acc = LocalAccent.current
    val dens = LocalDensity.current
    var measured by remember { mutableStateOf(IntSize.Zero) }
    var liveW by remember { mutableStateOf<Float?>(null) }
    var liveH by remember { mutableStateOf<Float?>(null) }
    var liveX by remember { mutableStateOf<Float?>(null) }
    val commit by rememberUpdatedState(onCommit)
    val curW = liveW ?: if (wDp > 0f) wDp else null
    val curH = liveH ?: if (hDp > 0f) hDp else null
    val curX = liveX ?: xDp
    fun measuredW() = with(dens) { measured.width.toDp().value }
    fun measuredH() = with(dens) { measured.height.toDp().value }
    fun snap(v: Float) = if (s.snapGrid) (v / s.gridStep).roundToInt() * s.gridStep else v
    fun done() {
        val w = liveW?.let { snap(it).coerceIn(minW, maxW) } ?: wDp
        val h = liveH?.let { snap(it).coerceIn(minH, maxH) } ?: hDp
        val x = liveX?.let { snap(it) } ?: xDp
        liveW = null; liveH = null; liveX = null
        commit(w, h, x)
    }
    val sizeMod = Modifier
        .then(if (movable && curX != 0f) Modifier.offset(x = curX.dp) else Modifier)
        .then(if (curW != null) Modifier.width(curW.dp) else if (defW != null) Modifier.width(defW) else Modifier.fillMaxWidth())
        .then(
            when {
                curH != null -> Modifier.height(curH.dp)
                defH == Dp.Unspecified -> Modifier          // podľa obsahu
                defH != null -> Modifier.height(defH)
                else -> Modifier.fillMaxHeight()
            }
        )
    Box(modifier.then(sizeMod).onSizeChanged { measured = it }) {
        content()
        if (edit) {
            Canvas(Modifier.matchParentSize()) {
                drawRoundRect(
                    acc.copy(alpha = 0.9f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
            }
            // stredný štítok: rozmery; pri posúvateľnom prvku ním chytíš a presunieš celý widget do strany
            val moveMod = if (movable) Modifier.pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { liveX = xDp; if (wDp <= 0f) liveW = measuredW() },
                    onDragEnd = { done() },
                    onDragCancel = { liveW = null; liveX = null },
                ) { ch, d -> ch.consume(); liveX = (liveX ?: xDp) + d.x / density }
            } else Modifier
            Row(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(10.dp)).background(tint(Color(0xCC020809)))
                    .then(if (movable) Modifier.border(1.dp, acc.copy(alpha = 0.7f), RoundedCornerShape(10.dp)) else Modifier)
                    .then(moveMod)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (movable) { T("⟷", 14.sp, acc, weight = FontWeight.Bold); Spacer(Modifier.width(8.dp)) }
                T("${measuredW().roundToInt()} × ${measuredH().roundToInt()}", 12.sp, H.Text, weight = FontWeight.Medium)
            }
            // pravý okraj: mení šírku doprava; ľavý okraj: posúva ľavú hranu (šírka + poloha)
            val dragRight = Modifier.pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { liveW = measuredW() },
                    onDragEnd = { done() },
                    onDragCancel = { liveW = null },
                ) { ch, d ->
                    ch.consume()
                    liveW = ((liveW ?: measuredW()) + d.x / density).coerceIn(minW, maxW)
                }
            }
            val dragLeft = Modifier.pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { liveW = measuredW(); liveX = xDp },
                    onDragEnd = { done() },
                    onDragCancel = { liveW = null; liveX = null },
                ) { ch, d ->
                    ch.consume()
                    val dx = d.x / density
                    val w0 = liveW ?: measuredW()
                    val nw = (w0 - dx).coerceIn(minW, maxW)
                    if (movable) liveX = (liveX ?: xDp) + (w0 - nw)
                    liveW = nw
                }
            }
            val dragH = Modifier.pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { liveH = measuredH() },
                    onDragEnd = { done() },
                    onDragCancel = { liveH = null },
                ) { ch, d ->
                    ch.consume()
                    liveH = ((liveH ?: measuredH()) + d.y / density).coerceIn(minH, maxH)
                }
            }
            // úchyty sú vnútri panelu a mimo systémového gesta „späť“ pri okraji displeja
            if ((edges and Edge.RIGHT) != 0) Handle(Modifier.align(Alignment.CenterEnd).offset(x = (-30).dp).systemGestureExclusion().then(dragRight), true)
            if ((edges and Edge.LEFT) != 0) Handle(Modifier.align(Alignment.CenterStart).offset(x = 30.dp).systemGestureExclusion().then(dragLeft), true)
            if ((edges and Edge.BOTTOM) != 0) Handle(Modifier.align(Alignment.BottomCenter).offset(y = 10.dp).then(dragH), false)
        }
    }
}

@Composable
private fun Handle(modifier: Modifier, vertical: Boolean) {
    val acc = LocalAccent.current
    Box(
        modifier
            .size(if (vertical) 34.dp else 72.dp, if (vertical) 72.dp else 30.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(acc.copy(alpha = 0.35f))
            .border(1.5.dp, acc, RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(if (vertical) 3.dp else 26.dp, if (vertical) 26.dp else 3.dp).clip(CircleShape).background(Color.White))
    }
}

/** Mriežka cez celú plochu v režime úprav. */
@Composable
fun GridOverlay(s: Settings, modifier: Modifier) {
    val acc = LocalAccent.current
    if (!s.snapGrid) return
    Canvas(modifier) {
        val step = s.gridStep.dp.toPx()
        if (step < 2f) return@Canvas
        var x = 0f
        var i = 0
        while (x <= size.width) {
            drawLine(acc.copy(alpha = if (i % 4 == 0) 0.14f else 0.06f), Offset(x, 0f), Offset(x, size.height), 1f)
            x += step; i++
        }
        var y = 0f
        i = 0
        while (y <= size.height) {
            drawLine(acc.copy(alpha = if (i % 4 == 0) 0.14f else 0.06f), Offset(0f, y), Offset(size.width, y), 1f)
            y += step; i++
        }
    }
}

/** Lišta režimu úprav rozloženia. */
@Composable
fun EditToolbar(s: Settings, profile: String, lay: Layout, modifier: Modifier, onDone: () -> Unit) {
    val acc = LocalAccent.current
    // lišta sa dá chytiť a presunúť kamkoľvek, aby neprekrývala upravovaný panel
    var off by remember { mutableStateOf(Offset.Zero) }
    Column(
        modifier.offset { androidx.compose.ui.unit.IntOffset(off.x.roundToInt(), off.y.roundToInt()) }
            .widthIn(max = 560.dp).fillMaxWidth()
            .background(tint(Color(0xEB051113)), RoundedCornerShape(22.dp)).glass(acc, 22.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(Modifier.fillMaxWidth().padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(acc.copy(alpha = 0.5f)))
        }
        Row(
            Modifier.pointerInput(Unit) { detectDragGestures { ch, d -> ch.consume(); off += d } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                T("Úprava rozloženia", 15.sp, H.Text, weight = FontWeight.Medium)
                T(Profiles.label(profile) + " · lištu môžeš chytiť a presunúť", 11.sp, H.Dim)
            }
            GlassButton("Hotovo", Icons.Filled.Check, primary = true, onClick = onDone)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(if (s.snapGrid) "Mriežka: zap." else "Voľne", s.snapGrid) { Store.update { it.copy(snapGrid = !it.snapGrid) } }
            if (s.snapGrid) listOf(8f, 16f, 24f, 32f).forEach { g -> Pill("${g.toInt()}", s.gridStep == g) { Store.update { it.copy(gridStep = g) } } }
            Pill("Obnoviť veľkosti", false) {
                Store.editLayout(profile) { Layout(spread = it.spread) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Rozostup orbov", 12.sp, H.Dim, Modifier.width(110.dp))
            if (flatState.value != null) FlatSlider(lay.spread, 0.6f..2.2f, Modifier.weight(1f)) { v -> Store.editLayout(profile) { it.copy(spread = v) } }
            else Slider(
                lay.spread, { v -> Store.editLayout(profile) { it.copy(spread = v) } }, Modifier.weight(1f), valueRange = 0.6f..2.2f,
                colors = SliderDefaults.colors(thumbColor = acc, activeTrackColor = acc, inactiveTrackColor = acc.copy(alpha = 0.18f)),
            )
            T("${(lay.spread * 100).roundToInt()} %", 12.sp, H.Text, Modifier.width(46.dp))
        }
    }
}

@Suppress("unused")
private val unusedIcons = listOf(Icons.Filled.GridOn, Icons.Filled.RestartAlt)
