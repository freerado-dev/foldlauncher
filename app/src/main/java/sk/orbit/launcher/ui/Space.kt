package sk.orbit.launcher.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import sk.orbit.launcher.data.CoreStyle
import sk.orbit.launcher.data.Sky
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

/** Skupina bodov kreslená naraz (rýchle – jedno volanie drawPoints). */
internal class PointLayer(n: Int) {
    val buf = FloatArray(n * 2)
    val paint = Paint().apply { isAntiAlias = true; strokeCap = Paint.Cap.ROUND }
}

// ======================= POZADIE – HVIEZDY =======================

private class Stars(n: Int, seed: Int) {
    val x = FloatArray(n); val y = FloatArray(n); val layer = IntArray(n)
    val layers = Array(4) { PointLayer(n) }
    val drift = FloatArray(n)
    init {
        val r = Random(seed)
        for (i in 0 until n) {
            x[i] = r.nextFloat(); y[i] = r.nextFloat(); layer[i] = r.nextInt(4); drift[i] = 0.2f + r.nextFloat()
        }
    }
}

/** Tmavé pozadie s blikajúcimi hviezdami, hmlovinou a plávajúcimi svetielkami. */
@Composable
fun SpaceBackground(time: FloatState, accent: Color, amount: Float, modifier: Modifier, glow: Float = 1f) {
    // plochá téma: jednofarebné pozadie bez hviezd a hmloviny
    flatState.value?.let { p -> Canvas(modifier) { drawRect(p.base) }; return }
    val stars = remember(amount) { Stars((260 * amount).toInt().coerceAtLeast(40), 7) }
    Canvas(modifier) {
        val t = time.floatValue
        val w = size.width; val h = size.height
        if (w < 2f || h < 2f) return@Canvas
        drawRect(Brush.verticalGradient(listOf(H.Bg, H.Bg2, H.Bg)))
        // hmlovina
        // hmlovina – kreslí sa cez celú plochu (bez ostrého okraja)
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = (0.08f * glow).coerceIn(0f, 1f)), Color.Transparent), Offset(w * 0.5f, h * 0.5f), maxOf(w, h) * (0.6f + 0.1f * glow)))
        drawRect(Brush.radialGradient(listOf(H.Purple.copy(alpha = 0.05f), Color.Transparent), Offset(w * 0.18f, h * 0.2f), maxOf(w, h) * 0.4f))
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = (0.05f * glow).coerceIn(0f, 1f)), Color.Transparent), Offset(w * 0.85f, h * 0.85f), maxOf(w, h) * 0.4f))
        // hviezdy
        val counts = IntArray(4)
        for (i in stars.x.indices) {
            val l = stars.layer[i]
            val xx = ((stars.x[i] + t * 0.0025f * stars.drift[i]) % 1f) * w
            val k = counts[l]++
            stars.layers[l].buf[k * 2] = xx
            stars.layers[l].buf[k * 2 + 1] = stars.y[i] * h
        }
        drawIntoCanvas { cv ->
            for (l in 0 until 4) {
                val p = stars.layers[l].paint
                val tw = 0.55f + 0.45f * sin(t * (0.7f + l * 0.37f) + l * 1.7f)
                p.color = (if (l == 3) lerp(accent, Color.White, 0.5f) else Color.White).copy(alpha = (0.25f + 0.12f * l) * tw).toArgb()
                p.strokeWidth = (1.1f + l * 0.55f) * this.density
                cv.nativeCanvas.drawPoints(stars.layers[l].buf, 0, counts[l] * 2, p)
            }
        }
        // plávajúce teplé svetielka (ako v pozadí videa)
        for (k in 0 until 6) {
            val px = w * (0.5f + 0.46f * sin(t * 0.021f * (k + 1) + k * 2.1f))
            val py = h * (0.5f + 0.44f * cos(t * 0.017f * (k + 2) + k * 1.3f))
            val c = if (k % 3 == 0) H.Orange else if (k % 3 == 1) H.Red else accent
            val rr = (5f + k % 3 * 2f) * this.density
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), Offset(px, py), rr * 2.6f), rr * 2.6f, Offset(px, py))
            drawCircle(c.copy(alpha = 0.85f), rr * 0.45f, Offset(px, py))
        }
    }
}

// ======================= JADRO – GALAXIA =======================

/**
 * 3D hviezdokopa / hmlovina v strede – guľatý zhluk hviezd so špirálovou štruktúrou,
 * hrubým jadrom, riedkym halo a farebnými oblakmi hmloviny. Z každého uhla pôsobí ako oblak.
 */
class Galaxy(n: Int) {
    private val px0 = FloatArray(n); private val py0 = FloatArray(n); private val pz0 = FloatArray(n)
    private val spin = FloatArray(n)
    private val layer = IntArray(n)
    // 4 farby × 2 hĺbky
    internal val layers = Array(8) { PointLayer(n) }
    internal val counts = IntArray(8)
    private val tilt = 0.9f
    private val ct = cos(tilt); private val st = sin(tilt)
    // oblaky hmloviny
    private val cloudN = 16
    private val cx0 = FloatArray(cloudN); private val cy0 = FloatArray(cloudN); private val cz0 = FloatArray(cloudN)
    private val cr = FloatArray(cloudN); private val ccol = IntArray(cloudN)
    val cpx = FloatArray(cloudN); val cpy = FloatArray(cloudN); val cpz = FloatArray(cloudN)
    val cloudCount get() = cloudN
    fun cloudRadius(i: Int) = cr[i]
    fun cloudColor(i: Int) = ccol[i]

    init {
        val rnd = Random(42)
        fun gauss() = (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat() - 2f) / 2f
        for (i in 0 until n) {
            val kind = rnd.nextFloat()
            var x: Float; var y: Float; var z: Float
            when {
                kind < 0.38f -> { // guľaté jadro (výduť)
                    val r = rnd.nextFloat().pow(1.7f) * 0.5f
                    val th = rnd.nextFloat() * TAU
                    val ph = kotlin.math.acos(2f * rnd.nextFloat() - 1f)
                    x = r * sin(ph) * cos(th); y = r * cos(ph) * 0.85f; z = r * sin(ph) * sin(th)
                }
                kind < 0.86f -> { // hrubé špirálové ramená
                    val r = 0.18f + rnd.nextFloat().pow(0.8f) * 0.82f
                    val arm = rnd.nextInt(3)
                    val a = arm * TAU / 3f + r * 5.2f + gauss() * 0.55f
                    x = cos(a) * r; z = sin(a) * r
                    y = gauss() * 0.22f * (1.15f - r * 0.6f)
                }
                else -> { // riedke halo okolo
                    val r = 0.4f + rnd.nextFloat() * 0.65f
                    val th = rnd.nextFloat() * TAU
                    val ph = kotlin.math.acos(2f * rnd.nextFloat() - 1f)
                    x = r * sin(ph) * cos(th); y = r * cos(ph) * 0.7f; z = r * sin(ph) * sin(th)
                }
            }
            px0[i] = x; py0[i] = y; pz0[i] = z
            spin[i] = 0.05f / sqrt(sqrt(x * x + z * z) + 0.12f)
            layer[i] = when {
                rnd.nextFloat() < 0.08f -> 3
                rnd.nextFloat() < 0.14f -> 2
                rnd.nextFloat() < 0.45f -> 1
                else -> 0
            }
        }
        for (i in 0 until cloudN) {
            val r = if (i < 4) rnd.nextFloat() * 0.2f else 0.25f + rnd.nextFloat() * 0.6f
            val a = (i % 3) * TAU / 3f + r * 5.2f + gauss() * 0.4f
            cx0[i] = cos(a) * r; cz0[i] = sin(a) * r; cy0[i] = gauss() * 0.18f
            cr[i] = if (i < 4) 0.45f + rnd.nextFloat() * 0.2f else 0.22f + rnd.nextFloat() * 0.22f
            ccol[i] = if (i < 4) 0 else rnd.nextInt(3)
        }
    }

    private fun tf(x: Float, y: Float, z: Float, t: Float, w: Float, m: FloatArray, out: FloatArray) {
        // otočenie okolo osi útvaru, pevný náklon, otočenie s guľou
        val a = t * w
        val ca = cos(a); val sa = sin(a)
        val lx = x * ca - z * sa; val lz = x * sa + z * ca
        val y1 = y * ct - lz * st
        val z1 = y * st + lz * ct
        out[0] = m[0] * lx + m[1] * y1 + m[2] * z1
        out[1] = m[3] * lx + m[4] * y1 + m[5] * z1
        out[2] = m[6] * lx + m[7] * y1 + m[8] * z1
    }

    /** Premietnutie všetkých bodov a oblakov pre aktuálny snímok. */
    fun prepare(t: Float, c: Offset, R: Float, m: FloatArray) {
        counts.fill(0)
        val o = FloatArray(3)
        for (i in px0.indices) {
            tf(px0[i], py0[i], pz0[i], t, spin[i], m, o)
            val persp = 1f + o[2] * 0.15f
            val bin = layer[i] * 2 + if (o[2] >= 0f) 1 else 0
            val k = counts[bin]++
            layers[bin].buf[k * 2] = c.x + o[0] * R * persp
            layers[bin].buf[k * 2 + 1] = c.y + o[1] * R * persp
        }
        for (i in 0 until cloudN) {
            tf(cx0[i], cy0[i], cz0[i], t, 0.05f, m, o)
            val persp = 1f + o[2] * 0.15f
            cpx[i] = c.x + o[0] * R * persp; cpy[i] = c.y + o[1] * R * persp; cpz[i] = o[2]
        }
    }
}

/** Nakreslí zadnú (front=false) alebo prednú časť 3D hviezdokopy. */
fun DrawScope.drawGalaxy3D(g: Galaxy, front: Boolean, t: Float, c: Offset, R: Float, accent: Color) {
    val dp = density
    if (!front) {
        // guľatý opar celého zhluku – z každého uhla rovnaký
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.08f), Color.Transparent), c, R * 1.1f), R * 1.1f, c)
    }
    // farebné oblaky hmloviny (v priestore)
    val palette = arrayOf(accent, H.Purple, lerp(accent, Color.White, 0.3f))
    for (i in 0 until g.cloudCount) {
        if ((g.cpz[i] >= 0f) != front) continue
        val f = (g.cpz[i] + 1f) / 2f
        val rr = g.cloudRadius(i) * R * (0.85f + 0.3f * f)
        val p = Offset(g.cpx[i], g.cpy[i])
        val col = palette[g.cloudColor(i)]
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.10f + 0.06f * f), col.copy(alpha = 0.03f), Color.Transparent), p, rr), rr, p)
    }
    drawIntoCanvas { cv ->
        val cols = arrayOf(accent, Color.White, lerp(accent, Color.White, 0.4f), H.Orange)
        val alphas = floatArrayOf(0.75f, 0.75f, 0.35f, 0.85f)
        val sizes = floatArrayOf(1.5f, 1.2f, 3.8f, 1.9f)
        for (l in 0 until 4) {
            val bin = l * 2 + if (front) 1 else 0
            val p = g.layers[bin].paint
            p.color = cols[l].copy(alpha = alphas[l] * (if (front) 1f else 0.5f)).toArgb()
            p.strokeWidth = sizes[l] * dp * (if (front) 1.2f else 0.8f)
            cv.nativeCanvas.drawPoints(g.layers[bin].buf, 0, g.counts[bin] * 2, p)
        }
    }
    if (front) {
        val pulse = 0.9f + 0.1f * sin(t * 1.7f)
        val rc = R * 0.32f * pulse
        drawCircle(Brush.radialGradient(listOf(Color.White, lerp(accent, Color.White, 0.5f), accent.copy(alpha = 0.3f), Color.Transparent), c, rc), rc, c)
        drawCircle(Color.White, R * 0.035f, c)
    }
}

/** Tenké obežné dráhy a stupnica okolo galaxie. */
fun DrawScope.drawOrbitRings(t: Float, c: Offset, R: Float, tilt: Float, accent: Color) {
    val dp = density
    for (k in 1..3) {
        val rr = R * (0.45f + k * 0.2f)
        drawOval(accent.copy(alpha = 0.10f + 0.03f * k), Offset(c.x - rr, c.y - rr * tilt), Size(rr * 2, rr * 2 * tilt), style = Stroke(0.8f * dp))
    }
    rotate(t * 6f, c) {
        val rr = R * 1.08f
        for (i in 0 until 12) drawArc(accent.copy(alpha = 0.28f), i * 30f, 14f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(1.2f * dp))
    }
    rotate(-t * 3f, c) {
        val inner = R * 1.14f; val outer = R * 1.18f
        for (i in 0 until 90) {
            val a = i * TAU / 90f
            val o = if (i % 15 == 0) R * 1.22f else outer
            drawLine(accent.copy(alpha = if (i % 15 == 0) 0.5f else 0.18f), Offset(c.x + cos(a) * inner, c.y + sin(a) * inner), Offset(c.x + cos(a) * o, c.y + sin(a) * o), 0.8f * dp)
        }
    }
}

/** Klasický kruh z Fold Launchera – otáčajúce sa segmenty, stupnica a žiariace jadro. */
fun DrawScope.drawClassicRing(t: Float, c: Offset, r: Float, col: Color) {
    val soft = lerp(col, Color.White, 0.45f)
    val a1 = t * 360f / 26f
    val a2 = t * 360f / 15f
    val pulse = 0.875f + 0.125f * sin(t * TAU / 3.6f)
    fun box(rad: Float) = Pair(Offset(c.x - rad, c.y - rad), Size(rad * 2, rad * 2))
    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.28f * pulse), Color.Transparent), c, r), r, c)
    rotate(a1, c) {
        val (tl, sz) = box(r * 0.9f)
        for (i in 0 until 10) drawArc(col.copy(alpha = 0.85f), i * 36f, 24f, false, tl, sz, style = Stroke(r * 0.035f))
    }
    rotate(-a2 * 0.5f, c) {
        for (i in 0 until 72) {
            val ang = i * 5f * TAU / 360f
            val inner = if (i % 6 == 0) r * 0.66f else r * 0.71f
            val outer = r * 0.76f
            drawLine(soft.copy(alpha = if (i % 6 == 0) 0.9f else 0.45f),
                Offset(c.x + cos(ang) * inner, c.y + sin(ang) * inner), Offset(c.x + cos(ang) * outer, c.y + sin(ang) * outer), r * 0.012f)
        }
    }
    drawCircle(col.copy(alpha = 0.5f), r * 0.56f, c, style = Stroke(r * 0.012f))
    rotate(a2, c) {
        val (tl, sz) = box(r * 0.46f)
        drawArc(col, 0f, 100f, false, tl, sz, style = Stroke(r * 0.05f))
        drawArc(col, 180f, 100f, false, tl, sz, style = Stroke(r * 0.05f))
    }
    rotate(-a1 * 2f, c) {
        val (tl, sz) = box(r * 0.36f)
        drawArc(soft.copy(alpha = 0.8f), 60f, 60f, false, tl, sz, style = Stroke(r * 0.02f))
        drawArc(soft.copy(alpha = 0.8f), 240f, 60f, false, tl, sz, style = Stroke(r * 0.02f))
    }
    drawCircle(Brush.radialGradient(listOf(Color.White, col.copy(alpha = 0.9f), Color.Transparent), c, r * 0.26f * pulse), r * 0.26f, c)
}

/** Radar z Fold Launchera. */
fun DrawScope.drawRadarRing(t: Float, c: Offset, r: Float, col: Color) {
    val soft = lerp(col, Color.White, 0.45f)
    val sweep = (t * 360f / 4.2f) % 360f
    val pulse = (t / 2.4f) % 1f
    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.18f), Color.Transparent), c, r), r, c)
    for (k in 1..4) drawCircle(col.copy(alpha = 0.22f + 0.1f * k), r * 0.23f * k, c, style = Stroke(r * (if (k == 4) 0.025f else 0.01f)))
    drawCircle(col.copy(alpha = (1f - pulse) * 0.6f), r * (0.15f + 0.8f * pulse), c, style = Stroke(r * 0.015f))
    drawLine(soft.copy(alpha = 0.35f), Offset(c.x - r * 0.95f, c.y), Offset(c.x + r * 0.95f, c.y), r * 0.008f)
    drawLine(soft.copy(alpha = 0.35f), Offset(c.x, c.y - r * 0.95f), Offset(c.x, c.y + r * 0.95f), r * 0.008f)
    for (i in 0 until 36) {
        val ang = i * 10f * TAU / 360f
        val inner = r * (if (i % 9 == 0) 0.84f else 0.88f)
        drawLine(soft.copy(alpha = 0.6f), Offset(c.x + cos(ang) * inner, c.y + sin(ang) * inner),
            Offset(c.x + cos(ang) * r * 0.92f, c.y + sin(ang) * r * 0.92f), r * 0.01f)
    }
    rotate(sweep, c) {
        drawArc(
            Brush.sweepGradient(0f to Color.Transparent, 0.75f to Color.Transparent, 1f to col.copy(alpha = 0.55f), center = c),
            0f, 360f, true, Offset(c.x - r * 0.92f, c.y - r * 0.92f), Size(r * 1.84f, r * 1.84f),
        )
        drawLine(col, c, Offset(c.x + r * 0.92f, c.y), r * 0.018f)
    }
    val blips = floatArrayOf(35f, 0.62f, 140f, 0.38f, 215f, 0.8f, 300f, 0.5f, 95f, 0.85f)
    for (b in 0 until 5) {
        val deg = blips[b * 2]; val dist = blips[b * 2 + 1]
        val since = ((sweep - deg) % 360f + 360f) % 360f
        val a = (1f - since / 300f).coerceIn(0f, 1f)
        if (a > 0f) {
            val ang = deg * TAU / 360f
            val p = Offset(c.x + cos(ang) * r * 0.92f * dist, c.y + sin(ang) * r * 0.92f * dist)
            drawCircle(soft.copy(alpha = a), r * 0.035f, p)
            drawCircle(col.copy(alpha = a * 0.4f), r * 0.08f, p)
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color.White, col, Color.Transparent), c, r * 0.12f), r * 0.12f, c)
}

/** Kruh v strede (hlasový asistent) – klasický alebo radar, vždy čelom k divákovi. */
fun DrawScope.drawCoreRing(style: CoreStyle, t: Float, c: Offset, r: Float, accent: Color) {
    when (style) {
        CoreStyle.RADAR -> drawRadarRing(t, c, r, accent)
        else -> drawClassicRing(t, c, r, accent)
    }
}

// ======================= ORB – PLÁŠŤ =======================

/** Sklenená guľa orbu s animáciou podľa štýlu. */
fun DrawScope.drawOrbShell(c: Offset, r: Float, col: Color, style: Int, t: Float, folder: Boolean, press: Float) {
    val dp = density
    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.28f), Color.Transparent), c, r * 1.25f), r * 1.25f, c)
    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.16f + 0.15f * press), tint(Color(0x8806161A)), col.copy(alpha = 0.10f)), c, r), r, c)
    drawCircle(col.copy(alpha = 0.6f), r - 0.7f * dp, c, style = Stroke(1.2f * dp))
    drawCircle(col.copy(alpha = 0.16f), r * 0.84f, c, style = Stroke(0.8f * dp))
    // odlesk
    drawArc(Color.White.copy(alpha = 0.28f), 200f, 55f, false, Offset(c.x - r * 0.92f, c.y - r * 0.92f), Size(r * 1.84f, r * 1.84f), style = Stroke(1.4f * dp, cap = StrokeCap.Round))
    when (style % 5) {
        0 -> { // kruh: segmenty a stupnica
            rotate(t * 40f, c) {
                for (i in 0 until 8) drawArc(col.copy(alpha = 0.8f), i * 45f, 26f, false, Offset(c.x - r * 0.93f, c.y - r * 0.93f), Size(r * 1.86f, r * 1.86f), style = Stroke(2f * dp))
            }
            rotate(-t * 22f, c) {
                for (i in 0 until 36) {
                    val a = i * TAU / 36f
                    val i0 = if (i % 9 == 0) r * 0.72f else r * 0.77f
                    drawLine(col.copy(alpha = if (i % 9 == 0) 0.7f else 0.3f), Offset(c.x + cos(a) * i0, c.y + sin(a) * i0), Offset(c.x + cos(a) * r * 0.81f, c.y + sin(a) * r * 0.81f), 0.8f * dp)
                }
            }
        }
        1 -> { // planéta s prstencom a satelitom
            rotate(-18f, c) {
                drawOval(col.copy(alpha = 0.55f), Offset(c.x - r * 0.88f, c.y - r * 0.26f), Size(r * 1.76f, r * 0.52f), style = Stroke(1.4f * dp))
                val a = t * 1.3f
                val p = Offset(c.x + cos(a) * r * 0.88f, c.y + sin(a) * r * 0.26f)
                drawCircle(Brush.radialGradient(listOf(Color.White, col, Color.Transparent), p, r * 0.12f), r * 0.12f, p)
            }
        }
        2 -> { // gyroskop
            for (k in 0 until 3) {
                rotate(k * 60f + t * 18f, c) {
                    drawOval(col.copy(alpha = 0.42f), Offset(c.x - r * 0.82f, c.y - r * 0.3f), Size(r * 1.64f, r * 0.6f), style = Stroke(1f * dp))
                    val a = t * (1.1f + k * 0.4f) + k
                    drawCircle(col, 2.2f * dp, Offset(c.x + cos(a) * r * 0.82f, c.y + sin(a) * r * 0.3f))
                }
            }
        }
        3 -> { // radar
            val sweep = (t * 70f) % 360f
            rotate(sweep, c) {
                drawArc(Brush.sweepGradient(0f to Color.Transparent, 0.8f to Color.Transparent, 1f to col.copy(alpha = 0.5f), center = c),
                    0f, 360f, true, Offset(c.x - r * 0.9f, c.y - r * 0.9f), Size(r * 1.8f, r * 1.8f))
            }
            drawCircle(col.copy(alpha = 0.3f), r * 0.6f, c, style = Stroke(0.8f * dp))
            drawLine(col.copy(alpha = 0.25f), Offset(c.x - r * 0.9f, c.y), Offset(c.x + r * 0.9f, c.y), 0.7f * dp)
            drawLine(col.copy(alpha = 0.25f), Offset(c.x, c.y - r * 0.9f), Offset(c.x, c.y + r * 0.9f), 0.7f * dp)
        }
        else -> { // pulz
            for (k in 0 until 3) {
                val p = ((t * 0.45f + k / 3f) % 1f)
                drawCircle(col.copy(alpha = (1f - p) * 0.55f), r * (0.3f + 0.65f * p), c, style = Stroke(1.3f * dp))
            }
        }
    }
    if (folder) {
        // vnútorný kruh priečinka
        rotate(-t * 12f, c) {
            for (i in 0 until 4) drawArc(col.copy(alpha = 0.35f), i * 90f + 10f, 50f, false, Offset(c.x - r * 0.52f, c.y - r * 0.52f), Size(r * 1.04f, r * 1.04f), style = Stroke(1f * dp))
        }
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), col.copy(alpha = 0.5f), Color.Transparent), c, r * 0.16f), r * 0.16f, c)
    }
}

// ======================= HOLO GLYFY =======================

private fun DrawScope.glowStroke(path: Path, col: Color, w: Float) {
    if (flatState.value == null) drawPath(path, col.copy(alpha = 0.18f), style = Stroke(w * 4f, cap = StrokeCap.Round))
    drawPath(path, col, style = Stroke(w, cap = StrokeCap.Round))
}

private fun cloudPath(cx: Float, cy: Float, s: Float): Path = Path().apply {
    moveTo(cx - s * 0.62f, cy + s * 0.28f)
    cubicTo(cx - s * 0.95f, cy + s * 0.28f, cx - s * 0.95f, cy - s * 0.18f, cx - s * 0.58f, cy - s * 0.14f)
    cubicTo(cx - s * 0.5f, cy - s * 0.55f, cx + s * 0.02f, cy - s * 0.62f, cx + s * 0.16f, cy - s * 0.26f)
    cubicTo(cx + s * 0.5f, cy - s * 0.42f, cx + s * 0.86f, cy - s * 0.16f, cx + s * 0.68f, cy + s * 0.28f)
    close()
}

/** Línioví holografický symbol počasia. */
fun DrawScope.drawWeatherGlyph(sky: Sky, isDay: Boolean, t: Float, col: Color) {
    val s = size.minDimension / 2f
    val c = center
    val w = 1.6f * density
    if (sky == Sky.CLEAR || sky == Sky.PARTLY) {
        val sc = if (sky == Sky.CLEAR) c else Offset(c.x + s * 0.32f, c.y - s * 0.3f)
        val sr = if (sky == Sky.CLEAR) s * 0.38f else s * 0.3f
        if (isDay) {
            drawCircle(col.copy(alpha = 0.18f), sr * 1.6f, sc)
            drawCircle(col, sr, sc, style = Stroke(w))
            rotate(t * 20f, sc) {
                for (i in 0 until 8) {
                    val a = i * TAU / 8f
                    drawLine(col, Offset(sc.x + cos(a) * sr * 1.35f, sc.y + sin(a) * sr * 1.35f), Offset(sc.x + cos(a) * sr * 1.7f, sc.y + sin(a) * sr * 1.7f), w, StrokeCap.Round)
                }
            }
        } else {
            val p = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(sc.x - sr, sc.y - sr, sc.x + sr, sc.y + sr))
            }
            glowStroke(p, col, w)
            drawCircle(H.Bg, sr * 0.85f, Offset(sc.x + sr * 0.45f, sc.y - sr * 0.3f))
        }
    }
    if (sky != Sky.CLEAR) {
        val bob = sin(t * 0.8f) * s * 0.04f
        val cy = c.y + bob + if (sky == Sky.PARTLY) s * 0.12f else -s * 0.05f
        if (sky == Sky.CLOUD || sky == Sky.FOG) glowStroke(cloudPath(c.x + s * 0.32f, cy - s * 0.32f, s * 0.55f), col.copy(alpha = 0.6f), w * 0.8f)
        glowStroke(cloudPath(c.x, cy, s * 0.9f), col, w)
        val base = cy + s * 0.42f
        when (sky) {
            Sky.RAIN -> for (i in 0 until 4) {
                val p = ((t * 1.4f + i * 0.27f) % 1f)
                val x = c.x - s * 0.42f + i * s * 0.28f
                val y = base + p * s * 0.45f
                drawLine(col.copy(alpha = 1f - p), Offset(x, y), Offset(x - s * 0.06f, y + s * 0.16f), w, StrokeCap.Round)
            }
            Sky.SNOW -> for (i in 0 until 4) {
                val p = ((t * 0.6f + i * 0.27f) % 1f)
                drawCircle(col.copy(alpha = 1f - p), w * 1.2f, Offset(c.x - s * 0.42f + i * s * 0.28f + sin(t + i) * s * 0.05f, base + p * s * 0.5f))
            }
            Sky.STORM -> {
                val on = (t % 2.2f) < 0.25f
                val bolt = Path().apply {
                    moveTo(c.x + s * 0.05f, base); lineTo(c.x - s * 0.12f, base + s * 0.3f); lineTo(c.x + s * 0.06f, base + s * 0.3f); lineTo(c.x - s * 0.1f, base + s * 0.58f)
                }
                glowStroke(bolt, if (on) Color.White else H.Orange, w)
            }
            Sky.FOG -> for (i in 0 until 2) drawLine(col.copy(alpha = 0.6f), Offset(c.x - s * 0.6f + i * s * 0.2f, base + s * 0.12f + i * s * 0.16f), Offset(c.x + s * 0.5f + i * s * 0.1f, base + s * 0.12f + i * s * 0.16f), w, StrokeCap.Round)
            else -> {}
        }
    }
}

/** Atóm – tri elipsy s pohybujúcimi sa časticami. */
fun DrawScope.drawAtom(t: Float, col: Color) {
    val r = size.minDimension / 2f
    val c = center
    if (flatState.value == null) drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.3f), Color.Transparent), c, r), r, c)
    for (k in 0 until 3) {
        rotate(k * 60f + t * 15f, c) {
            drawOval(col.copy(alpha = 0.7f), Offset(c.x - r * 0.9f, c.y - r * 0.34f), Size(r * 1.8f, r * 0.68f), style = Stroke(1.3f * density))
            val a = t * (1.6f + k * 0.5f) + k * 2f
            drawCircle(H.Hi, 2.2f * density, Offset(c.x + cos(a) * r * 0.9f, c.y + sin(a) * r * 0.34f))
        }
    }
    if (flatState.value != null) drawCircle(col, r * 0.13f, c)
    else drawCircle(Brush.radialGradient(listOf(Color.White, col, Color.Transparent), c, r * 0.2f), r * 0.2f, c)
}

/** Stoh priehľadných kariet (ako „Pamäť“ vo videu). */
fun DrawScope.drawStack(t: Float, col: Color) {
    val w = size.width; val h = size.height
    val dp = density
    for (i in 0 until 5) {
        val sh = sin(t * 1.2f - i * 0.6f) * 0.5f + 0.5f
        translate(i * w * 0.07f, -i * h * 0.06f + h * 0.2f) {
            val p = Path().apply {
                moveTo(0f, h * 0.25f); lineTo(w * 0.62f, h * 0.18f); lineTo(w * 0.7f, h * 0.62f); lineTo(w * 0.08f, h * 0.7f); close()
            }
            drawPath(p, col.copy(alpha = 0.06f + 0.10f * sh))
            drawPath(p, col.copy(alpha = 0.45f + 0.4f * sh), style = Stroke(1f * dp))
        }
    }
}

/** Malé logo – otáčajúci sa krúžok. */
fun DrawScope.drawLogo(t: Float, col: Color) {
    val r = size.minDimension / 2f
    val c = center
    drawCircle(col.copy(alpha = 0.35f), r * 0.95f, c, style = Stroke(1f * density))
    rotate(t * 60f, c) {
        drawArc(col, 0f, 120f, false, Offset(c.x - r * 0.7f, c.y - r * 0.7f), Size(r * 1.4f, r * 1.4f), style = Stroke(1.6f * density))
        drawArc(col, 180f, 120f, false, Offset(c.x - r * 0.7f, c.y - r * 0.7f), Size(r * 1.4f, r * 1.4f), style = Stroke(1.6f * density))
    }
    drawCircle(H.Hi, r * 0.22f, c)
}
