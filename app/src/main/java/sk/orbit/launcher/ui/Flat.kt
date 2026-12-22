package sk.orbit.launcher.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sk.orbit.launcher.data.CoreStyle
import sk.orbit.launcher.data.LookTheme
import sk.orbit.launcher.data.Settings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAU = (2 * PI).toFloat()

/**
 * Plochá téma (ako „Neumorfizmus“ vo Fold Launcheri): celé pozadie jednej farby,
 * prvky sú z nej mäkko vystúpené (raised) alebo do nej vtlačené (well).
 */
data class FlatPal(
    val base: Color, val light: Color, val dark: Color,
    val text: Color, val dim: Color, val faint: Color,
    val accent: Color, val isDark: Boolean,
    /** vypuklosť: 0 = úplne ploché, 1 = predvolené */
    val depth: Float,
) {
    val orange = ensure(Color(0xFFF2A03D), base, 3f)
    val purple = ensure(Color(0xFF9F7BE0), base, 3f)
    val red = ensure(Color(0xFFE5484D), base, 3f)
}

/** Aktuálna plochá téma, null = pôvodný vzhľad (Hologram). */
val flatState = mutableStateOf<FlatPal?>(null)

val FLAT_WHITE = Color(0xFFE0E5EC)
val FLAT_DARK = Color(0xFF2A2D33)

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Posunie farbu k bielej alebo čiernej, kým nie je na danom pozadí dobre viditeľná. */
private fun ensure(c: Color, base: Color, min: Float): Color {
    val to = if (base.luminance() < 0.2f) Color.White else Color.Black
    for (i in 0..20) {
        val x = lerp(c, to, i * 0.05f)
        if (contrast(x, base) >= min) return x
    }
    return to
}

fun flatBase(s: Settings): Color {
    val c = if (s.flatBg != 0) Color(s.flatBg) else if (s.theme == LookTheme.FLAT_LIGHT) FLAT_WHITE else FLAT_DARK
    val k = s.flatShade.coerceIn(-1f, 1f)
    return if (k >= 0f) lerp(c, Color.White, k * 0.6f) else lerp(c, Color.Black, -k * 0.6f)
}

/** Paleta podľa nastavení (null = Hologram). Svetlo, tieň aj text sa odvodia z farby pozadia. */
fun flatPal(s: Settings): FlatPal? = if (s.theme == LookTheme.HOLO) null else flatPalOf(flatBase(s), themeAccent(s), s.flatDepth)

fun flatPalOf(base: Color, accent: Color, depth: Float = 1f): FlatPal {
    val dark = base.luminance() < 0.2f
    val text = if (dark) Color(0xFFEEF0F3) else Color(0xFF23272D)
    return FlatPal(
        base = base,
        light = when {
            base == FLAT_DARK -> Color(0xFF3A3E47)
            dark -> lerp(base, Color.White, 0.09f)
            else -> lerp(base, Color.White, 0.8f)
        },
        dark = when {
            base == FLAT_DARK -> Color(0xFF15171B)
            base == FLAT_WHITE -> Color(0xFFABB8CB)
            dark -> lerp(base, Color.Black, 0.45f)
            else -> lerp(base, Color(0xFF1C2A40), 0.32f)
        },
        text = text,
        dim = ensure(lerp(text, base, 0.35f), base, 4.5f),
        faint = ensure(lerp(text, base, 0.5f), base, 3.4f),
        accent = ensure(accent, base, 3.2f),
        isDark = dark,
        depth = depth,
    )
}

// ======================= PRVKY S OBDĹŽNIKOVÝM TVAROM =======================

/** Vystúpený box: svetlo vľavo hore, tieň vpravo dole. */
fun Modifier.raised(p: FlatPal, radius: Dp, depth: Dp = 5.dp, fill: Color = p.base): Modifier = this.drawWithCache {
    val d = depth.toPx() * p.depth
    val r = minOf(radius.toPx(), size.minDimension / 2f)
    val w = size.width; val h = size.height
    fun paint(dx: Float, c: Color) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = fill.toArgb()
        if (d > 0.5f) setShadowLayer(d * 2f, dx, dx, c.toArgb())
    }
    val pDark = paint(d, p.dark)
    val pLight = paint(-d, p.light)
    val pFill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() }
    val edge = edgeBrush(w, h, p.light.copy(alpha = 0.7f), p.dark.copy(alpha = 0.5f))
    val sw = 1.dp.toPx()
    onDrawBehind {
        drawIntoCanvas { cv ->
            val nc = cv.nativeCanvas
            if (d > 0.5f) {
                nc.drawRoundRect(0f, 0f, w, h, r, r, pDark)
                nc.drawRoundRect(0f, 0f, w, h, r, r, pLight)
            }
            nc.drawRoundRect(0f, 0f, w, h, r, r, pFill)
        }
        if (d > 0.5f && w > sw && h > sw) drawRoundRect(edge, Offset(sw / 2, sw / 2), Size(w - sw, h - sw),
            androidx.compose.ui.geometry.CornerRadius((r - sw / 2).coerceAtLeast(0f)), style = Stroke(sw))
    }
}

/** Vtlačený box: tieň vnútri vľavo hore, svetlo vnútri vpravo dole. */
fun Modifier.well(p: FlatPal, radius: Dp, depth: Dp = 4.dp, fill: Color = p.base): Modifier = this.drawWithCache {
    val w = size.width; val h = size.height
    val r = minOf(radius.toPx(), size.minDimension / 2f)
    val sw = 1.dp.toPx()
    val n = kotlin.math.ceil(depth.value * 1.6f * p.depth.coerceAtLeast(0.35f)).toInt().coerceIn(1, 14)
    val brushes = List(n) { i ->
        val k = 1f - i / n.toFloat()
        edgeBrush(w, h, p.dark.copy(alpha = 0.85f * k * k), p.light.copy(alpha = 0.85f * k * k))
    }
    onDrawBehind {
        drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
        for (i in 0 until n) {
            val o = sw * (i + 0.5f)
            if (w <= o * 2 || h <= o * 2) break
            drawRoundRect(brushes[i], Offset(o, o), Size(w - o * 2, h - o * 2),
                androidx.compose.ui.geometry.CornerRadius((r - o).coerceAtLeast(0f)), style = Stroke(sw * 1.15f))
        }
    }
}

/** Prechod pozdĺž hrán: vľavo hore [a], vpravo dole [b], medzi nimi priehľadné. Funguje aj pri dlhých úzkych prvkoch. */
private fun edgeBrush(w: Float, h: Float, a: Color, b: Color): Brush {
    val sw = w.coerceAtLeast(1f); val sh = h.coerceAtLeast(1f)
    val kx = if (sw >= sh) (0.5f * sh / sw).coerceAtLeast(0.15f) else 1f - (0.5f * sw / sh).coerceAtLeast(0.15f)
    val gx = kx / sw; val gy = (1f - kx) / sh
    val l = gx * gx + gy * gy
    return Brush.linearGradient(
        0f to a, 0.18f to a, 0.5f to a.copy(alpha = 0f), 0.5f to b.copy(alpha = 0f), 0.82f to b, 1f to b,
        start = Offset.Zero, end = Offset(gx / l, gy / l),
    )
}

/**
 * Malý prvok (čip, tlačidlo, pole): v plochej téme vystúpený alebo vtlačený,
 * v Holograme pôvodná výplň s tenkým okrajom.
 */
fun Modifier.soft(radius: Dp, fill: Color, line: Color, inset: Boolean = false, depth: Dp = 2.5.dp, flatFill: Color? = null): Modifier {
    val shape = RoundedCornerShape(radius)
    val p = flatState.value ?: return this.clip(shape).background(fill).border(1.dp, line, shape)
    val f = flatFill ?: p.base
    return (if (inset) this.well(p, radius, depth, f) else this.raised(p, radius, depth, f)).clip(shape)
}

// ======================= KRUHY NA PLÁTNE (orby, jadro) =======================

private fun DrawScope.softShadow(c: Offset, r: Float, blur: Float, col: Color) {
    val rr = r + blur
    if (rr <= 1f) return
    val a = ((r - blur) / rr).coerceIn(0f, 0.98f)
    fun at(k: Float) = a + (1f - a) * k
    drawCircle(
        Brush.radialGradient(
            0f to col, a to col, at(0.25f) to col.copy(alpha = col.alpha * 0.84f), at(0.5f) to col.copy(alpha = col.alpha * 0.5f),
            at(0.75f) to col.copy(alpha = col.alpha * 0.16f), 1f to col.copy(alpha = 0f), center = c, radius = rr,
        ), rr, c,
    )
}

/** Vystúpený kruh; depth v pixeloch. */
fun DrawScope.raisedCircle(p: FlatPal, c: Offset, r: Float, depth: Float, fill: Color = p.base) {
    if (r <= 1f) return
    val d = depth * p.depth
    if (d > 0.4f) {
        softShadow(c + Offset(d, d), r, d * 1.9f, p.dark)
        softShadow(c - Offset(d, d), r, d * 1.9f, p.light)
    }
    drawCircle(fill, r, c)
    if (d > 0.4f) {
        val sw = density
        drawCircle(diag(c, r, p.light.copy(alpha = 0.7f), p.dark.copy(alpha = 0.5f)), r - sw / 2, c, style = Stroke(sw))
    }
}

/** Vtlačený kruh; depth v pixeloch. */
fun DrawScope.wellCircle(p: FlatPal, c: Offset, r: Float, depth: Float, amount: Float = 1f, fill: Boolean = true) {
    if (r <= 1f || amount <= 0f) return
    if (fill) drawCircle(p.base, r, c)
    val sw = density
    val n = kotlin.math.ceil(depth * 1.6f * p.depth.coerceAtLeast(0.35f) / sw).toInt().coerceIn(1, 14)
    for (i in 0 until n) {
        val rr = r - sw * (i + 0.5f)
        if (rr <= 0f) break
        val k = 1f - i / n.toFloat()
        val a = 0.85f * k * k * amount
        drawCircle(diag(c, r, p.dark.copy(alpha = a), p.light.copy(alpha = a)), rr, c, style = Stroke(sw * 1.15f))
    }
}

private fun diag(c: Offset, r: Float, a: Color, b: Color): Brush {
    val q = r * 0.7071f
    return Brush.linearGradient(0f to a, 0.12f to a, 0.5f to a.copy(alpha = 0f), 0.5f to b.copy(alpha = 0f), 0.88f to b, 1f to b,
        start = c - Offset(q, q), end = c + Offset(q, q))
}

/** Dráhy gule ako jemne vytlačené drážky; front = len predná polovica (nad jadrom), inak len zadná (za ním). */
fun DrawScope.drawGrooves(p: FlatPal, sphere: Sphere, c: Offset, R: Float, front: Boolean) {
    val seg = 64
    val a = FloatArray(3)
    val x = FloatArray(seg + 1); val y = FloatArray(seg + 1); val z = FloatArray(seg + 1)
    val o = 1.1f * density
    for (ring in 0 until 3) {
        for (k in 0..seg) {
            val u = k * TAU / seg
            when (ring) {
                0 -> sphere.tx(cos(u), 0f, sin(u), a)
                1 -> sphere.tx(cos(u), sin(u), 0f, a)
                else -> sphere.tx(0f, sin(u), cos(u), a)
            }
            z[k] = (a[2] + 1f) / 2f
            // rovnaká perspektíva ako orby, aby čiary išli presne cez ich stredy
            val persp = 0.86f + 0.14f * z[k]
            x[k] = c.x + a[0] * R * persp; y[k] = c.y + a[1] * R * persp
        }
        for (pass in 0..1) for (k in 0 until seg) {
            val f = (z[k] + z[k + 1]) / 2f
            if ((f >= 0.5f) != front) continue
            val w = (1.2f + 1f * f) * density
            val s = if (pass == 0) o else 0f
            // nepriehľadné farby, aby sa v spojoch úsekov netvorili bodky
            drawLine(lerp(p.base, if (pass == 0) p.light else p.dark, 0.35f + 0.6f * f),
                Offset(x[k] + s, y[k] + s), Offset(x[k + 1] + s, y[k + 1] + s), w, StrokeCap.Round)
        }
    }
}

/** Dráha pre plochý kruh – vtlačený žliabok, v ktorom idú orby. */
fun DrawScope.drawRingGroove(p: FlatPal, c: Offset, R: Float, half: Float) {
    val dp = density
    wellCircle(p, c, R + half, 5f * dp)
    if (R - half > 8f * dp) raisedCircle(p, c, R - half, 3f * dp)
}

/** Ploché jadro – vystúpený kruh s vtlačeným stredom a jednofarebnou animáciou. */
fun DrawScope.drawFlatCore(p: FlatPal, style: CoreStyle, t: Float, c: Offset, r: Float) {
    val dp = density
    raisedCircle(p, c, r, 6f * dp)
    val q = r * 0.79f
    wellCircle(p, c, q, 5f * dp)
    val col = p.accent
    val i = q * 0.8f
    when (style) {
        CoreStyle.CLASSIC -> {
            rotate(t * 14f, c) { for (k in 0 until 10) arc(col, c, i * 0.95f, k * 36f, 22f, i * 0.07f) }
            rotate(-t * 24f, c) { arc(col, c, i * 0.62f, 0f, 100f, i * 0.09f); arc(col, c, i * 0.62f, 180f, 100f, i * 0.09f) }
            drawCircle(col, i * 0.2f, c)
        }
        CoreStyle.RADAR -> {
            for (k in 1..3) drawCircle(lerp(p.base, col, 0.45f), i * k / 3f, c, style = Stroke(1.2f * dp))
            rotate((t * 86f) % 360f, c) {
                drawArc(lerp(p.base, col, 0.4f).copy(alpha = 0.6f), -40f, 40f, true, Offset(c.x - i, c.y - i), Size(i * 2, i * 2))
                drawLine(col, c, Offset(c.x + i, c.y), 2f * dp, StrokeCap.Round)
            }
            drawCircle(col, i * 0.12f, c)
        }
        else -> {
            // špirála z bodiek
            for (arm in 0 until 3) for (k in 0 until 15) {
                val f = k / 14f
                val rr = i * (0.27f + 0.73f * f)
                val a = arm * TAU / 3f + f * 2.9f + t * 0.35f
                drawCircle(lerp(col, p.base, 0.45f * f), i * (0.062f - 0.02f * f), Offset(c.x + cos(a) * rr, c.y + sin(a) * rr))
            }
            drawCircle(col, i * (0.15f + 0.012f * sin(t * 1.7f)), c)
        }
    }
}

private fun DrawScope.arc(col: Color, c: Offset, r: Float, start: Float, sweep: Float, w: Float) =
    drawArc(col, start, sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
