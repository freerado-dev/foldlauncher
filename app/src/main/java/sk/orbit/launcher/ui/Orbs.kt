package sk.orbit.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import sk.orbit.launcher.data.Sys
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.Orb
import sk.orbit.launcher.data.Badges
import sk.orbit.launcher.data.CoreStyle
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.rememberIcon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()

/**
 * Guľa orbov – rozmiestnenie bodov na guli (Fibonacciho špirála),
 * otáčanie prstom so zotrvačnosťou a premietanie do 2D.
 */
private fun onCoreHitCenter(p: Offset, geo: FloatArray) = hypot(p.x - geo[0], p.y - geo[1]) < geo[3]

/** Prístup k aktuálnej guli (uloženie východzej polohy, návrat po stlačení Domov). */
private val IDENTITY3 = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

object SphereBus {
    @Volatile var current: Sphere? = null
    /** Orb, ktorý sa práve presúva prstom po čiare gule (id), inak null. */
    val moving = mutableStateOf<String?>(null)
    /** Uloží aktuálnu polohu (guľa aj plochý kruh) ako východziu. */
    fun saveHome() {
        val sp = current ?: return
        val cx = sp.ringAngle
        sk.orbit.launcher.data.Store.update { it.copy(homePose = sp.m.toList(), homeRing = if (sp.ringMode) cx else it.homeRing, homePoseOn = true) }
    }
    fun goHome() { current?.homeNow = true }
}

class Sphere {
    /** Rotačná matica 3×3 (po riadkoch). */
    val m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    var wx = 0f   // uhlová rýchlosť okolo osi X (rad/s)
    var wy = 0f   // okolo osi Y
    var touching = false
    /** Počas presúvania orbu sa guľa sama neotáča. */
    var frozen = false
    /** Plochý kruh: orby idú v jednej rovine okolo stredu. */
    var ringMode = false
    var ringAngle = 0f
    var ringTarget = 0f
    private var wz = 0f
    private var lastT = -1f
    private var steps = 0

    // body na guli (pôvodné) a ich premietnutie z posledného snímku
    var n = 0; private set
    private var bx = FloatArray(0); private var by = FloatArray(0); private var bz = FloatArray(0)
    var px = FloatArray(0); var py = FloatArray(0); var pz = FloatArray(0); var pr = FloatArray(0)
    var order = IntArray(0)

    init { rotate(-0.35f, 0.25f) }

    private var sig = ""

    private val extraCache = HashMap<Int, FloatArray>()
    private var cacheBase = -1

    /** Otočenie bodu okolo osi x/y/z (0/1/2) o uhol a. */
    private fun spin(v: FloatArray, axis: Int, a: Float): FloatArray {
        val c = cos(a); val s = sin(a)
        return when (axis) {
            0 -> floatArrayOf(v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c)
            1 -> floatArrayOf(v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c)
            else -> floatArrayOf(v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2])
        }
    }

    /** c = všetky orby; extras = miesta pre dočasné orby na konci zoznamu (0 = hore, 1 = dole, 2 = vľavo dole). */
    fun setCount(total: Int, extras: List<Int> = emptyList(), fixed: List<List<Float>?> = emptyList()) {
        val s = "$total/$extras/$fixed"
        if (s == sig) return
        sig = s
        val c = total - extras.size
        n = total
        bx = FloatArray(total); by = FloatArray(total); bz = FloatArray(total)
        px = FloatArray(total); py = FloatArray(total); pz = FloatArray(total); pr = FloatArray(total)
        order = IntArray(total) { it }
        layoutBase(c)
        for (i in 0 until c) fixed.getOrNull(i)?.let { place(i, it[0], it[1], it[2]) }
        // dočasné orby sedia na čiarach gule a otáčajú sa s ňou. Miesto: v (východzej) polohe vpredu –
        // Spotify hore vpravo od jadra, notifikácie dole; ostatné orby sa nepohnú.
        val ref = target ?: m
        if (c != cacheBase) { extraCache.clear(); cacheBase = c }
        extras.forEachIndexed { k, slot ->
            val idx = c + k
            fixed.getOrNull(idx)?.let { place(idx, it[0], it[1], it[2]); return@forEachIndexed }
            extraCache[slot]?.let { bx[idx] = it[0]; by[idx] = it[1]; bz[idx] = it[2]; return@forEachIndexed }
            if (slot == 2) {
                val b = freeSpot(ref, idx)
                extraCache[slot] = b
                place(idx, b[0], b[1], b[2])
                return@forEachIndexed
            }
            val sx = when (slot) { 0 -> 0.16f; 1 -> 0.06f; else -> -0.5f }
            val sy = when (slot) { 0 -> -0.45f; 1 -> 0.49f; else -> 0.12f }
            val sz = sqrt((1f - sx * sx - sy * sy).coerceAtLeast(0f))
            // z obrazovky do súradníc gule (transponovaná rotácia)
            val vx = ref[0] * sx + ref[3] * sy + ref[6] * sz
            val vy = ref[1] * sx + ref[4] * sy + ref[7] * sz
            val vz = ref[2] * sx + ref[5] * sy + ref[8] * sz
            var best: FloatArray? = null
            var bestD = Float.MAX_VALUE
            for (ring in 0..2) {
                // najbližší bod na danej čiare (rovník / poludník)
                val q = floatArrayOf(vx, vy, vz)
                q[if (ring == 0) 1 else if (ring == 1) 2 else 0] = 0f
                val l = sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2])
                if (l < 1e-3f) continue
                for (j in 0..2) q[j] /= l
                // posun po čiare, ak je miesto obsadené iným orbom
                val axis = if (ring == 0) 1 else if (ring == 1) 2 else 0
                val free = (0..18).asSequence().map { st -> (if (st % 2 == 0) 1 else -1) * ((st + 1) / 2) * 0.15f }
                    .map { a -> spin(q, axis, a) }
                    .firstOrNull { cand -> (0 until idx).none { o -> cand[0] * bx[o] + cand[1] * by[o] + cand[2] * bz[o] > 0.93f } &&
                        extraCache.values.none { e -> cand[0] * e[0] + cand[1] * e[1] + cand[2] * e[2] > 0.93f } } ?: q
                val dd = (free[0] - vx) * (free[0] - vx) + (free[1] - vy) * (free[1] - vy) + (free[2] - vz) * (free[2] - vz)
                if (dd < bestD) { bestD = dd; best = free }
            }
            val b = best ?: floatArrayOf(vx, vy, vz)
            extraCache[slot] = b
            bx[idx] = b[0]; by[idx] = b[1]; bz[idx] = b[2]
        }
    }

    fun place(i: Int, x: Float, y: Float, z: Float) { if (i in 0 until n) { bx[i] = x; by[i] = y; bz[i] = z } }
    fun point(i: Int): List<Float>? = if (i in 0 until n) listOf(bx[i], by[i], bz[i]) else null

    /** Bod na čiare gule: 0 = rovník, 1 a 2 = poludníky. */
    private fun onLine(ring: Int, u: Float) = when (ring) {
        0 -> floatArrayOf(cos(u), 0f, sin(u))
        1 -> floatArrayOf(cos(u), sin(u), 0f)
        else -> floatArrayOf(0f, sin(u), cos(u))
    }

    /** Miesto pre nákupný orb: vľavo od stredu tak, aby na obrazovke neprekrýval iné orby (ani tie vzadu). */
    private fun freeSpot(r: FloatArray, count: Int): FloatArray {
        fun view(x: Float, y: Float, z: Float) = floatArrayOf(r[0] * x + r[1] * y + r[2] * z, r[3] * x + r[4] * y + r[5] * z, r[6] * x + r[7] * y + r[8] * z)
        // aj miesta Spotify a notifikácií, hoci tam práve nemusia byť
        val busy = (0 until count).map { view(bx[it], by[it], bz[it]) } + listOf(floatArrayOf(0.16f, -0.45f, 0f), floatArrayOf(0.06f, 0.49f, 0f))
        var best = onLine(0, 0f)
        var bestCost = Float.MAX_VALUE
        for (ring in 0..2) for (k in 0 until 120) {
            val q = onLine(ring, k * TAU / 120)
            val v = view(q[0], q[1], q[2])
            val near = busy.minOf { hypot(it[0] - v[0], it[1] - v[1]) }
            val cost = hypot(v[0] + 0.7f, v[1] + 0.1f) + 6f * (0.55f - near).coerceAtLeast(0f) +
                2f * (0.4f - hypot(v[0], v[1])).coerceAtLeast(0f) + 0.6f * (-v[2]).coerceAtLeast(0f)
            if (cost < bestCost) { bestCost = cost; best = q }
        }
        return best
    }

    /** Presunie orb i na bod čiary, ktorý je najbližšie k prstu. Blízkosť k doterajšiemu miestu bráni preskakovaniu na druhú stranu gule. */
    fun dragOrb(i: Int, p: Offset, c: Offset, radius: Float) {
        if (i !in 0 until n || radius < 1f) return
        val out = FloatArray(3)
        var best: FloatArray? = null
        var bestCost = Float.MAX_VALUE
        for (ring in 0..2) for (k in 0 until 240) {
            val q = onLine(ring, k * TAU / 240)
            tx(q[0], q[1], q[2], out)
            val persp = 0.86f + 0.14f * (out[2] + 1f) / 2f
            val dx = (c.x + out[0] * radius * persp - p.x) / radius
            val dy = (c.y + out[1] * radius * persp - p.y) / radius
            val jx = q[0] - bx[i]; val jy = q[1] - by[i]; val jz = q[2] - bz[i]
            val cost = dx * dx + dy * dy + 0.06f * (jx * jx + jy * jy + jz * jz)
            if (cost < bestCost) { bestCost = cost; best = q }
        }
        best?.let { place(i, it[0], it[1], it[2]) }
    }

    private fun layoutBase(c: Int) {
        // orby sedia na čiarach gule: rovník a dva poludníky (tie isté kruhy, ktoré sú nakreslené)
        val onEq = if (c <= 6) c else (c + 1) / 2
        val rest = c - onEq
        val onA = (rest + 1) / 2
        val onB = rest - onA
        var i = 0
        fun ring(k: Int, ringId: Int) {
            if (k <= 0) return
            val step = TAU / k
            val phase = step / 2f + (if (ringId == 0) 0f else step / 4f)
            for (j in 0 until k) {
                val u = phase + j * step
                when (ringId) {
                    0 -> { bx[i] = cos(u); by[i] = 0f; bz[i] = sin(u) }        // rovník
                    1 -> { bx[i] = cos(u); by[i] = sin(u); bz[i] = 0f }        // poludník A
                    else -> { bx[i] = 0f; by[i] = sin(u); bz[i] = cos(u) }     // poludník B
                }
                i++
            }
        }
        ring(onEq, 0); ring(onA, 1); ring(onB, 2)
    }

    /** Otočenie o uhol okolo osi X (ax) a Y (ay) v súradniciach obrazovky. */
    fun rotate(ax: Float, ay: Float) {
        val cx = cos(ax); val sx = sin(ax); val cy = cos(ay); val sy = sin(ay)
        // R = Rx(ax) * Ry(ay)
        val r = floatArrayOf(
            cy, 0f, sy,
            sx * sy, cx, -sx * cy,
            -cx * sy, sx, cx * cy,
        )
        val o = m.copyOf()
        for (i in 0..2) for (j in 0..2) m[i * 3 + j] = r[i * 3] * o[j] + r[i * 3 + 1] * o[3 + j] + r[i * 3 + 2] * o[6 + j]
        if (++steps % 60 == 0) orthonormalize()
    }

    private fun orthonormalize() {
        fun nrm(a: Int) { val l = sqrt(m[a] * m[a] + m[a + 1] * m[a + 1] + m[a + 2] * m[a + 2]); if (l > 0f) for (k in 0..2) m[a + k] /= l }
        nrm(0)
        val d = m[0] * m[3] + m[1] * m[4] + m[2] * m[5]
        for (k in 0..2) m[3 + k] -= d * m[k]
        nrm(3)
        m[6] = m[1] * m[5] - m[2] * m[4]; m[7] = m[2] * m[3] - m[0] * m[5]; m[8] = m[0] * m[4] - m[1] * m[3]
    }

    /** Krok fyziky: zotrvačnosť sa pomaly vracia k samovoľnému otáčaniu. */
    /** Východzia poloha (matica 3×3) – ak je nastavená, guľa sa do nej po chvíli sama vráti. */
    var target: FloatArray? = null
    /** Uložená východzia poloha aj keď samovoľný návrat je vypnutý – pre okamžitý návrat gestom. */
    var homeAny: FloatArray? = null
    /** Vrátiť sa hneď (napr. po stlačení Domov). */
    @Volatile var homeNow = false
    private var idleSince = 0f

    fun step(t: Float, auto: Float) {
        if (lastT < 0f || t < lastT) { lastT = t; idleSince = t; return }
        val dt = (t - lastT).coerceAtMost(0.05f)
        lastT = t
        if (touching) { idleSince = t; homeNow = false; return }
        if (frozen) { stop(); idleSince = t; return }
        if (ringMode) {
            if (target != null || homeNow) {
                if (!homeNow && t - idleSince <= 2.5f) { wz *= exp(-dt * 1.6f); ringAngle += wz * dt; return }
                wz *= exp(-dt * 7f)
                val turn = TAU
                var df = (ringTarget - ringAngle) % turn
                if (df > turn / 2) df -= turn else if (df < -turn / 2) df += turn
                ringAngle += wz * dt + df * (1f - exp(-dt * (if (homeNow) 6f else 2.6f)))
                if (abs(df) < 0.002f) homeNow = false
                return
            }
            wz = auto + (wz - auto) * exp(-dt * 1.6f)
            ringAngle = (ringAngle + wz * dt) % TAU
            return
        }
        val tg = target ?: if (homeNow) homeAny else null
        if (homeNow && tg == null) homeNow = false
        if (tg != null && (homeNow || t - idleSince > 2.5f)) {
            // plynulý návrat do východzej polohy (interpolácia kvaterniónov)
            val d = exp(-dt * 7f)
            wx *= d; wy *= d
            rotate(wx * dt, wy * dt)
            val q = quat(m); val qt = quat(tg)
            var dot = q[0] * qt[0] + q[1] * qt[1] + q[2] * qt[2] + q[3] * qt[3]
            if (dot < 0f) { for (i in 0..3) qt[i] = -qt[i]; dot = -dot }
            val f = 1f - exp(-dt * (if (homeNow) 6f else 2.6f))
            for (i in 0..3) q[i] += (qt[i] - q[i]) * f
            val n = sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3])
            for (i in 0..3) q[i] /= n
            fromQuat(q, m)
            if (dot > 0.99999f) homeNow = false
            return
        }
        val k = exp(-dt * 1.6f)
        wx = wx * k
        wy = auto + (wy - auto) * k
        rotate(wx * dt, wy * dt)
    }

    private fun quat(r: FloatArray): FloatArray {
        val tr = r[0] + r[4] + r[8]
        val q = FloatArray(4) // w, x, y, z
        if (tr > 0f) {
            val sq = sqrt(tr + 1f) * 2f
            q[0] = 0.25f * sq; q[1] = (r[7] - r[5]) / sq; q[2] = (r[2] - r[6]) / sq; q[3] = (r[3] - r[1]) / sq
        } else if (r[0] > r[4] && r[0] > r[8]) {
            val sq = sqrt(1f + r[0] - r[4] - r[8]) * 2f
            q[0] = (r[7] - r[5]) / sq; q[1] = 0.25f * sq; q[2] = (r[1] + r[3]) / sq; q[3] = (r[2] + r[6]) / sq
        } else if (r[4] > r[8]) {
            val sq = sqrt(1f + r[4] - r[0] - r[8]) * 2f
            q[0] = (r[2] - r[6]) / sq; q[1] = (r[1] + r[3]) / sq; q[2] = 0.25f * sq; q[3] = (r[5] + r[7]) / sq
        } else {
            val sq = sqrt(1f + r[8] - r[0] - r[4]) * 2f
            q[0] = (r[3] - r[1]) / sq; q[1] = (r[2] + r[6]) / sq; q[2] = (r[5] + r[7]) / sq; q[3] = 0.25f * sq
        }
        return q
    }

    private fun fromQuat(q: FloatArray, r: FloatArray) {
        val w = q[0]; val x = q[1]; val y = q[2]; val z = q[3]
        r[0] = 1 - 2 * (y * y + z * z); r[1] = 2 * (x * y - z * w); r[2] = 2 * (x * z + y * w)
        r[3] = 2 * (x * y + z * w); r[4] = 1 - 2 * (x * x + z * z); r[5] = 2 * (y * z - x * w)
        r[6] = 2 * (x * z - y * w); r[7] = 2 * (y * z + x * w); r[8] = 1 - 2 * (x * x + y * y)
    }

    fun fling(vx: Float, vy: Float, radius: Float) {
        wy = (vx / radius).coerceIn(-9f, 9f)
        wx = (-vy / radius).coerceIn(-9f, 9f)
    }

    fun stop() { wx = 0f; wy = 0f; wz = 0f }

    /** Ťah prstom v plochom kruhu – orby idú za prstom okolo stredu. */
    fun dragRing(from: Offset, to: Offset, c: Offset) {
        val a = from - c; val b = to - c
        if (a.getDistance() < 8f || b.getDistance() < 8f) return
        ringAngle += kotlin.math.atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y)
    }

    fun flingRing(vx: Float, vy: Float, at: Offset, c: Offset, radius: Float) {
        val q = at - c
        val l = q.getDistance().coerceAtLeast(1f)
        wz = ((q.x * vy - q.y * vx) / l / maxOf(l, radius * 0.6f)).coerceIn(-9f, 9f)
    }

    /** Premietnutie do plochého kruhu – všetky orby rovnako veľké. */
    fun projectRing(c: Offset, radius: Float, r: Float) {
        for (i in 0 until n) {
            val a = -(PI / 2).toFloat() + ringAngle + i * TAU / n
            px[i] = c.x + cos(a) * radius; py[i] = c.y + sin(a) * radius
            pz[i] = 1f; pr[i] = r; order[i] = i
        }
    }

    /** Premietne body; scale ∈ hĺbka (zadné menšie). */
    fun project(c: Offset, radius: Float, d: Float) {
        for (i in 0 until n) {
            val x = m[0] * bx[i] + m[1] * by[i] + m[2] * bz[i]
            val y = m[3] * bx[i] + m[4] * by[i] + m[5] * bz[i]
            val z = m[6] * bx[i] + m[7] * by[i] + m[8] * bz[i]
            val f = (z + 1f) / 2f
            val persp = 0.86f + 0.14f * f
            px[i] = c.x + x * radius * persp
            py[i] = c.y + y * radius * persp
            pz[i] = z
            pr[i] = d / 2f * (0.5f + 0.6f * f)
        }

        // zoradenie podľa hĺbky (zadné prvé) – vkladanie, n je malé
        for (i in 0 until n) order[i] = i
        for (i in 1 until n) {
            val v = order[i]; var j = i - 1
            while (j >= 0 && pz[order[j]] > pz[v]) { order[j + 1] = order[j]; j-- }
            order[j + 1] = v
        }
    }

    /** Orb pod prstom – najprv tie vpredu. */
    fun hit(p: Offset): Int {
        for (k in n - 1 downTo 0) {
            val i = order[k]
            if (hypot(p.x - px[i], p.y - py[i]) <= pr[i] * 1.15f) return i
        }
        return -1
    }

    /** Bod na kružnici gule (pre drôtený model). */
    fun tx(x: Float, y: Float, z: Float, out: FloatArray) {
        out[0] = m[0] * x + m[1] * y + m[2] * z
        out[1] = m[3] * x + m[4] * y + m[5] * z
        out[2] = m[6] * x + m[7] * y + m[8] * z
    }
}

/** Stredná časť plochy – jadro a guľa orbov, ktorou sa dá otáčať prstom. */
@Composable
fun OrbitArea(
    orbs: List<Orb>, s: Settings, time: FloatState, galaxy: Galaxy, spread: Float, modifier: Modifier,
    onOrb: (Orb) -> Unit, onOrbLong: (Orb) -> Unit, onCore: () -> Unit, onEmptyLong: () -> Unit,
    offX: Float = 0f, offY: Float = 0f, onEmptyDoubleTap: () -> Unit = {}, onPullDown: () -> Unit = {},
) {
    val acc = LocalAccent.current
    val apps by Apps.list.collectAsState()
    val sphere = remember { Sphere() }
    SphereBus.current = sphere
    // východzia poloha orbov
    sphere.target = if (s.homePoseOn && s.homePose.size == 9) s.homePose.toFloatArray() else null
    sphere.homeAny = if (s.homePose.size == 9) s.homePose.toFloatArray() else IDENTITY3
    sphere.setCount(orbs.size, orbs.filter { sk.orbit.launcher.data.Dyn.isDyn(it) }.map { when (it.id) { sk.orbit.launcher.data.Dyn.MUSIC -> 0; sk.orbit.launcher.data.Dyn.NOTIF -> 1; else -> 2 } }, orbs.map { s.orbPos[it.id] })
    val movingId = SphereBus.moving.value
    sphere.frozen = movingId != null
    val pal = flatState.value
    val palNow by rememberUpdatedState(pal)
    sphere.ringMode = pal != null && s.flatRing
    sphere.ringTarget = s.homeRing
    // čas objavenia dočasných orbov (animácia „vyskočenia“)
    val born = remember { HashMap<String, Float>() }
    born.keys.retainAll(orbs.map { it.id }.toSet())
    val pressed = remember { mutableIntStateOf(-1) }
    val press = animateFloatAsState(if (pressed.intValue >= 0) 1f else 0f, label = "press")

    // ikony všetkých orbov (aj miniatúry v priečinkoch)
    val icons = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(orbs, apps) {
        val keys = orbs.flatMap { if (it.folder) it.apps.take(6) else listOfNotNull(it.app) }.distinct()
        for (k in keys) if (!icons.containsKey(k)) Apps.icon(k)?.let { icons[k] = it }
    }
    // popisky
    val tm = rememberTextMeasurer()
    val labels = remember(orbs, apps, s.renames, pal) {
        orbs.map { o ->
            val name = o.name.ifBlank { apps.firstOrNull { it.key == o.app }?.let { sk.orbit.launcher.data.labelOf(it, s) } ?: if (o.folder) "Priečinok" else "Aplikácia" }
            tm.measure(name, TextStyle(color = H.Text, fontSize = 11.sp))
        }
    }
    // notifikácie: počet na odznaku a krátky text pod orbom
    val notifs by Badges.state.collectAsState()
    val dens = LocalDensity.current
    val shop by sk.orbit.launcher.data.Shopping.items.collectAsState()
    val cart = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Filled.ShoppingCart)
    val badgeData = remember(orbs, notifs, shop, apps, s.badges, s.notifTextOrb, s.renames, pal) {
        orbs.map { o ->
            if (o.id == sk.orbit.launcher.data.Dyn.SHOP) {
                // nákup: počet nekúpených položiek a ich začiatok pod orbom
                val left = shop.filter { !it.done }
                val c = if (s.badges && left.isNotEmpty()) tm.measure(if (left.size > 99) "99+" else "${left.size}",
                    TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)) else null
                val l = if (s.notifTextOrb && left.isNotEmpty()) tm.measure(
                    left.take(6).joinToString(", ") { it.text }, TextStyle(color = H.Text, fontSize = 10.sp), overflow = TextOverflow.Ellipsis, maxLines = 1,
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = with(dens) { 150.dp.roundToPx() }),
                ) else null
                return@map c to l
            }
            val keys = if (o.folder) o.apps else listOfNotNull(o.app)
            val (count, best) = Badges.forKeys(keys, notifs)
            val countL = if (s.badges && count > 0) tm.measure(if (count > 99) "99+" else "$count",
                TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)) else null
            val line = if (s.notifTextOrb && best != null) {
                val (k, n) = best
                val txt = if (o.folder) (apps.firstOrNull { it.key == k }?.let { sk.orbit.launcher.data.labelOf(it, s) } ?: "") + ": " + n.line else n.line
                if (txt.isBlank()) null else tm.measure(
                    txt, TextStyle(color = H.Text, fontSize = 10.sp), overflow = TextOverflow.Ellipsis, maxLines = 1,
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = with(dens) { 150.dp.roundToPx() }),
                )
            } else null
            countL to line
        }
    }
    val cur by rememberUpdatedState(orbs)
    val tap by rememberUpdatedState(onOrb)
    val long by rememberUpdatedState(onOrbLong)
    val core by rememberUpdatedState(onCore)
    val sNow by rememberUpdatedState(s)
    val tapCtx = androidx.compose.ui.platform.LocalContext.current
    val tapHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tapScope = androidx.compose.runtime.rememberCoroutineScope()
    val pendingTap = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val coreSingle: () -> Unit = {
        tapHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        Sys.run(tapCtx, sNow.coreTap)
    }
    val empty by rememberUpdatedState(onEmptyLong)
    val emptyDouble by rememberUpdatedState(onEmptyDoubleTap)
    val pullDown by rememberUpdatedState(onPullDown)
    val pullOn by rememberUpdatedState(s.pullDownNotif)
    val lastEmptyTap = remember { longArrayOf(0L) }
    val lastCoreTap = remember { longArrayOf(0L) }
    val lastEmptyPos = remember { floatArrayOf(0f, 0f) }
    val geo = remember { FloatArray(4) } // cx, cy, R, coreR

    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val t0 = down.uptimeMillis
                var last = t0
                var dragging = false
                var longDone = false
                var total = Offset.Zero
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                sphere.touching = true
                sphere.stop()
                val moveId = SphereBus.moving.value
                if (moveId != null) {
                    // presúvanie orbu: ťah za orb ho posúva po čiare, ťah inde otáča guľou
                    val mi = cur.indexOfFirst { it.id == moveId }
                    val grab = if (mi >= 0) Offset(sphere.px[mi], sphere.py[mi]) - down.position else Offset.Zero
                    val held = mi >= 0 && grab.getDistance() <= sphere.pr[mi] * 1.4f
                    var moved = false
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val d = ch.positionChange()
                        if (d != Offset.Zero) {
                            val r = geo[2].coerceAtLeast(1f)
                            if (held) {
                                sphere.dragOrb(cur.indexOfFirst { it.id == moveId }, ch.position + grab, Offset(geo[0], geo[1]), r)
                                moved = true
                            } else sphere.rotate(-d.y / r, d.x / r)
                        }
                        ch.consume()
                    }
                    sphere.touching = false
                    if (moved) sphere.point(cur.indexOfFirst { it.id == moveId })?.let { q ->
                        sk.orbit.launcher.data.Store.update { it.copy(orbPos = it.orbPos + (moveId to q)) }
                    }
                    return@awaitEachGesture
                }
                val hit = sphere.hit(down.position)
                val onCoreHit = hit < 0 || sphere.pz[hit] < 0f &&
                    hypot(down.position.x - geo[0], down.position.y - geo[1]) < geo[3]
                val target = if (onCoreHit && hit >= 0 && sphere.pz[hit] < 0f) -2 else hit
                pressed.intValue = if (target >= 0) target else -1
                val longMs = viewConfiguration.longPressTimeoutMillis
                // potiahnutie nadol na prázdnom mieste = notifikácie (guľa sa pritom neotočí)
                val outside = hypot(down.position.x - geo[0], down.position.y - geo[1]) > geo[2] * 1.05f
                var pullMode = false
                var pulled = false
                while (true) {
                    val ev = if (!dragging && !longDone)
                        withTimeoutOrNull((longMs - (last - t0)).coerceAtLeast(1L)) { awaitPointerEvent() }
                    else awaitPointerEvent()
                    if (ev == null) {
                        longDone = true
                        pressed.intValue = -1
                        val o = cur.getOrNull(target)
                        if (o != null) long(o) else empty()
                        continue
                    }
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    last = ch.uptimeMillis
                    if (!ch.pressed) {
                        val v = tracker.calculateVelocity()
                        if (pullMode) {
                            if (!pulled) pullDown()
                        } else if (dragging) {
                            if (sphere.ringMode) sphere.flingRing(v.x, v.y, ch.position, Offset(geo[0], geo[1]), geo[2])
                            else sphere.fling(v.x, v.y, geo[2].coerceAtLeast(1f))
                        } else if (!longDone) {
                            val o = cur.getOrNull(target)
                            when {
                                o != null -> tap(o)
                                hypot(ch.position.x - geo[0], ch.position.y - geo[1]) < geo[3] -> {
                                    // akcie pre jedno a dvojité ťuknutie sa nastavujú v Nastavenia → Gestá
                                    val st = sNow
                                    val single = st.coreTap != Sys.NONE
                                    val double = st.coreAction != Sys.NONE
                                    val now = ch.uptimeMillis
                                    sphere.touching = false
                                    if (!double) {
                                        if (single) coreSingle()
                                    } else if (now - lastCoreTap[0] < viewConfiguration.doubleTapTimeoutMillis) {
                                        lastCoreTap[0] = 0L
                                        pendingTap[0]?.cancel(); pendingTap[0] = null
                                        core()
                                    } else {
                                        lastCoreTap[0] = now
                                        if (single) {
                                            pendingTap[0]?.cancel()
                                            val wait = viewConfiguration.doubleTapTimeoutMillis
                                            pendingTap[0] = tapScope.launch { kotlinx.coroutines.delay(wait); pendingTap[0] = null; coreSingle() }
                                        }
                                    }
                                }
                                else -> {
                                    // dvojité ťuknutie na prázdne miesto (mimo orbov a stredu)
                                    val now = ch.uptimeMillis
                                    val near = hypot(ch.position.x - lastEmptyPos[0], ch.position.y - lastEmptyPos[1]) < 60.dp.toPx()
                                    if (now - lastEmptyTap[0] < viewConfiguration.doubleTapTimeoutMillis && near) {
                                        lastEmptyTap[0] = 0L
                                        emptyDouble()
                                    } else {
                                        lastEmptyTap[0] = now
                                        lastEmptyPos[0] = ch.position.x; lastEmptyPos[1] = ch.position.y
                                    }
                                }
                            }
                        }
                        break
                    }
                    val d = ch.positionChange()
                    total += d
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    if (!dragging && !longDone && total.getDistance() > viewConfiguration.touchSlop) {
                        dragging = true
                        pressed.intValue = -1
                        // mimo gule: ťah nadol hneď otvára notifikácie, guľou neotáča
                        if (pullOn && outside && hit < 0 && total.y > 0f && total.y > abs(total.x)) pullMode = true
                    }
                    if (pullMode) {
                        ch.consume()
                        if (!pulled && total.y > 60.dp.toPx()) { pulled = true; pullDown() }
                        continue
                    }
                    if (dragging) {
                        val r = geo[2].coerceAtLeast(1f)
                        if (sphere.ringMode) sphere.dragRing(ch.position - d, ch.position, Offset(geo[0], geo[1]))
                        else sphere.rotate(-d.y / r, d.x / r)
                        ch.consume()
                    }
                }
                sphere.touching = false
                pressed.intValue = -1
            }
        }
    ) {
        if (size.width < 2f || size.height < 2f) return@Canvas
        val traw = time.floatValue
        val t = traw * s.speed
        val dp = density
        val n = orbs.size
        val c = center + Offset(offX * dp, offY * dp)
        val labelH = 30f * dp
        val radius = ((minOf(size.width, size.height) / 2f) - 8f * dp).coerceAtLeast(60f * dp)
        val d = (radius * 2.3f / sqrt(n.coerceAtLeast(1).toFloat())).coerceIn(44f * dp, 128f * dp) * s.orbScale
        val baseR = (radius - d * 0.62f - labelH * 0.5f).coerceAtLeast(50f * dp)
        // rozostup z nastavení – guľa môže presahovať aj nad bočné panely
        val fp = palNow
        val ring = sphere.ringMode && fp != null
        // plochý kruh sa vždy zmestí na šírku aj na výšku
        val R = if (ring) minOf(baseR * spread, minOf(size.width, size.height) / 2f - d * 0.5f - 6f * dp).coerceAtLeast(50f * dp) else baseR * spread
        val galaxyOn = s.core == CoreStyle.GALAXY || s.core == CoreStyle.GALAXY_RING
        val ringOn = s.core != CoreStyle.GALAXY
        val galR = R * 0.62f
        val coreR = if (fp != null) minOf(baseR * 0.42f, R * 0.45f) else if (galaxyOn) baseR * 0.3f else baseR * 0.46f
        geo[0] = c.x; geo[1] = c.y; geo[2] = R; geo[3] = if (ringOn || fp != null) coreR else baseR * 0.25f
        sphere.step(traw, if (s.rotateOrbs) 0.16f * s.speed else 0f)
        if (ring) {
            val chord = 2f * R * sin(PI.toFloat() / n.coerceAtLeast(2))
            sphere.projectRing(c, R, minOf(d / 2f, chord * 0.4f, (R - coreR) * 0.8f))
        } else sphere.project(c, R, d)

        // jemná hmlovina vo vnútri gule (bez obrysu)
        val gl = if (fp != null) 0f else s.glow
        if (gl > 1f) drawCircle(Brush.radialGradient(listOf(acc.copy(alpha = (0.10f * (gl - 1f)).coerceAtMost(0.4f)), acc.copy(alpha = (0.04f * (gl - 1f)).coerceAtMost(0.2f)), Color.Transparent), c, R * 1.7f), R * 1.7f, c)
        if (gl > 0f) drawCircle(Brush.radialGradient(listOf(acc.copy(alpha = (0.03f * gl).coerceAtMost(1f)), acc.copy(alpha = (0.06f * gl).coerceAtMost(1f)), acc.copy(alpha = (0.10f * gl).coerceAtMost(1f)), Color.Transparent), c, R * 1.08f), R * 1.08f, c)
        // drôtený model gule (rovník + poludníky)
        val a = FloatArray(3); val b = FloatArray(3)
        if (fp != null) {
            if (s.flatGrooves && ring) drawRingGroove(fp, c, R, 15f * dp)
            else if (s.flatGrooves) drawGrooves(fp, sphere, c, R, front = false)
        } else for (ring in 0 until 3) {
            val seg = 64
            for (k in 0 until seg) {
                val u0 = k * TAU / seg; val u1 = (k + 1) * TAU / seg
                fun pt(u: Float, out: FloatArray) = when (ring) {
                    0 -> sphere.tx(cos(u), 0f, sin(u), out)
                    1 -> sphere.tx(cos(u), sin(u), 0f, out)
                    2 -> sphere.tx(0f, sin(u), cos(u), out)
                    else -> sphere.tx(cos(u) * 0.7f, 0.714f, sin(u) * 0.7f, out)
                }
                pt(u0, a); pt(u1, b)
                val f = ((a[2] + b[2]) / 2f + 1f) / 2f
                drawLine(acc.copy(alpha = 0.04f + 0.16f * f), Offset(c.x + a[0] * R, c.y + a[1] * R), Offset(c.x + b[0] * R, c.y + b[1] * R), (0.6f + 0.8f * f) * dp)
            }
        }

        // počas presúvania zvýrazni čiary, po ktorých sa dá orb ťahať
        if (movingId != null && !ring) for (line in 0..2) for (k in 0 until 64) {
            fun pt(u: Float, out: FloatArray) = when (line) {
                0 -> sphere.tx(cos(u), 0f, sin(u), out)
                1 -> sphere.tx(cos(u), sin(u), 0f, out)
                else -> sphere.tx(0f, sin(u), cos(u), out)
            }
            pt(k * TAU / 64, a); pt((k + 1) * TAU / 64, b)
            val f = ((a[2] + b[2]) / 2f + 1f) / 2f
            fun at(v: FloatArray): Offset { val q = R * (0.86f + 0.14f * (v[2] + 1f) / 2f); return Offset(c.x + v[0] * q, c.y + v[1] * q) }
            drawLine(acc.copy(alpha = 0.25f + 0.55f * f), at(a), at(b), (1.2f + 1.4f * f) * dp, StrokeCap.Round)
        }

        fun drawOrb(i: Int) {
            val o = orbs[i]
            val f = (sphere.pz[i] + 1f) / 2f
            val grow = if (sk.orbit.launcher.data.Dyn.isDyn(o)) {
                val b0 = born.getOrPut(o.id) { traw }
                val g = ((traw - b0) / 0.7f).coerceIn(0f, 1f)
                // „easeOutBack“ – orb jemne prestrelí a usadí sa
                val q = g - 1f
                1f + 2.2f * q * q * q + 1.2f * q * q
            } else 1f
            if (grow <= 0.01f) return
            val r = sphere.pr[i] * grow
            val p = Offset(sphere.px[i], sphere.py[i])
            val col = accentOf(o.color, acc)
            val style = if (o.style >= 0) o.style else (i * 3 + 1) % 5
            val pr = if (pressed.intValue == i) press.value else 0f
            val rr = r * (1f - 0.08f * pr)
            val fade = if (fp != null) 0.55f + 0.45f * f else 0.3f + 0.7f * f
            // spojnica z jadra – žiariaci lúč s putujúcimi impulzmi (sila nastaviteľná)
            val ls = s.lineStrength
            if (fp == null && s.orbLines && ls > 0f) {
                val dir = p - c
                val len = dir.getDistance().coerceAtLeast(1f)
                val from = c + dir * (coreR * 0.55f / len)
                val to = p - dir * (rr * 1.02f / len)
                if ((to - from).getDistance() > 4f * dp) {
                    val a = (0.35f + 0.65f * f) * ls
                    // opar pod lúčom
                    drawLine(Brush.linearGradient(listOf(col.copy(alpha = (0.10f * a).coerceAtMost(1f)), col.copy(alpha = (0.22f * a).coerceAtMost(1f))), from, to),
                        from, to, 6f * dp * (0.6f + 0.4f * f), StrokeCap.Round)
                    // jadro lúča
                    drawLine(Brush.linearGradient(listOf(Color.White.copy(alpha = (0.35f * a).coerceAtMost(1f)), col.copy(alpha = (0.6f * a).coerceAtMost(1f))), from, to),
                        from, to, 1.6f * dp * (0.6f + 0.4f * f), StrokeCap.Round)
                    // dva impulzy smerom k orbu
                    for (k in 0..1) {
                        val q = (t * 0.28f + i * 0.137f + k * 0.5f) % 1f
                        val pt = from + (to - from) * q
                        val pa = ((1f - q) * 0.4f + 0.6f) * a
                        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = (0.6f * pa).coerceAtMost(1f)), Color.Transparent), pt, 7f * dp), 7f * dp, pt)
                        drawCircle(Color.White.copy(alpha = (0.9f * pa).coerceAtMost(1f)), 2f * dp, pt)
                    }
                    // svetelný bod pri orbe
                    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = (0.7f * a).coerceAtMost(1f)), Color.Transparent), to, 6f * dp), 6f * dp, to)
                }
            }
            if (fp != null) {
                // vystúpený kruh; vzadu je menší a plytší, pri stlačení sa „zatlačí“
                raisedCircle(fp, p, rr, (2.2f + 3.4f * f) * dp * (1f - pr))
                if (pr > 0f) wellCircle(fp, p, rr, 4f * dp, pr, fill = false)
                if (o.color >= 0) drawCircle(androidx.compose.ui.graphics.lerp(fp.base, col, 0.75f * fade), rr * 0.9f, p, style = Stroke(1.6f * dp))
            } else drawOrbShell(p, rr, col.copy(alpha = col.alpha * fade), style, t + i * 3.1f, o.folder, pr)
            if (o.id == movingId) drawCircle(acc, rr * 1.14f, p, style = Stroke(2.5f * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f * dp, 6f * dp), traw * 20f * dp)))
            val filter = if (s.holoIcons) holoFilter(col) else null
            if (o.id == sk.orbit.launcher.data.Dyn.SHOP) {
                val isz = rr * 0.95f
                withTransform({ translate(p.x - isz / 2, p.y - isz / 2) }) {
                    with(cart) { draw(Size(isz, isz), fade, androidx.compose.ui.graphics.ColorFilter.tint(col.copy(alpha = 1f))) }
                }
            } else if (o.folder) {
                val keys = o.apps.take(6)
                val m = keys.size
                keys.forEachIndexed { j, k ->
                    val img = icons[k] ?: return@forEachIndexed
                    val ang = (if (s.spinFolderIcons) t * 0.35f else -PI.toFloat() / 2) + j * TAU / m
                    val orr = if (m == 1) 0f else rr * 0.55f
                    val isz = rr * (if (m <= 3) 0.6f else 0.5f)
                    val q = Offset(p.x + cos(ang) * orr, p.y + sin(ang) * orr)
                    drawImage(img, dstOffset = IntOffset((q.x - isz / 2).toInt(), (q.y - isz / 2).toInt()),
                        dstSize = IntSize(isz.toInt(), isz.toInt()), alpha = fade, colorFilter = filter)
                }
            } else {
                val img = icons[o.app]
                if (img != null) {
                    val isz = rr * 0.96f * (1f + 0.035f * sin(t * 1.4f + i))
                    drawImage(img, dstOffset = IntOffset((p.x - isz / 2).toInt(), (p.y - isz / 2).toInt()),
                        dstSize = IntSize(isz.toInt(), isz.toInt()), alpha = fade, colorFilter = filter)
                }
            }
            val la = ((f - 0.3f) / 0.7f).coerceIn(0f, 1f)
            // odznak s počtom notifikácií
            val (countL, line) = badgeData.getOrNull(i) ?: (null to null)
            if (countL != null) {
                val bh = 18f * dp * (0.75f + 0.25f * f)
                val bw = maxOf(bh, countL.size.width + 9f * dp)
                val bc = Offset(p.x + rr * 0.72f, p.y - rr * 0.72f)
                drawRoundRect((fp?.base ?: Color.White).copy(alpha = fade), Offset(bc.x - bw / 2 - 1.5f * dp, bc.y - bh / 2 - 1.5f * dp),
                    Size(bw + 3f * dp, bh + 3f * dp), androidx.compose.ui.geometry.CornerRadius(bh))
                drawRoundRect(Color(0xFFFF3B30).copy(alpha = fade), Offset(bc.x - bw / 2, bc.y - bh / 2), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(bh))
                drawText(countL, topLeft = Offset(bc.x - countL.size.width / 2f, bc.y - countL.size.height / 2f), alpha = fade)
            }
            if (f > 0.3f) {
                // krátky text poslednej notifikácie pod orbom
                if (line != null) {
                    val tl = Offset(p.x - line.size.width / 2f, p.y + rr + 4f * dp)
                    drawRoundRect(tint(Color(0xB0020809)).copy(alpha = 0.7f * la), Offset(tl.x - 6f * dp, tl.y - 2f * dp),
                        Size(line.size.width + 12f * dp, line.size.height + 4f * dp), androidx.compose.ui.geometry.CornerRadius(8f * dp))
                    drawText(line, topLeft = tl, alpha = la)
                }
                // popisok nad orbom
                val l = labels.getOrNull(i) ?: return
                val lx = p.x - l.size.width / 2f
                drawText(l, topLeft = Offset(if (ring) lx.coerceIn(2f * dp, maxOf(2f * dp, size.width - l.size.width - 2f * dp)) else lx, p.y - rr - l.size.height - 3f * dp), alpha = la,
                    shadow = fp?.let { androidx.compose.ui.graphics.Shadow(it.base, Offset.Zero, 5f * dp) })
            }
        }

        // poradie podľa hĺbky: zadná polovica galaxie, zadné orby, predná polovica galaxie, kruh, predné orby
        if (galaxyOn && fp == null) {
            galaxy.prepare(t, c, galR, sphere.m)
            drawGalaxy3D(galaxy, false, t, c, galR, acc)
        }
        var k = 0
        while (k < n && sphere.pz[sphere.order[k]] < 0f) { drawOrb(sphere.order[k]); k++ }
        if (fp != null) {
            // jadro je v strede gule: zadné čiary a orby sú za ním, predné nad ním
            drawFlatCore(fp, s.core, t, c, coreR)
            if (s.flatGrooves && !ring) drawGrooves(fp, sphere, c, R, front = true)
        } else if (galaxyOn) drawGalaxy3D(galaxy, true, t, c, galR, acc)
        // kruh hlasového asistenta – v strede, vždy čelom, len animovaný (neotáča sa s guľou)
        if (ringOn && fp == null) drawCoreRing(s.core, t, c, coreR, acc)
        while (k < n) { drawOrb(sphere.order[k]); k++ }
    }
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
    val notifs by Badges.state.collectAsState()
    val st by sk.orbit.launcher.data.Store.settings.collectAsState()
    Column(
        modifier
            .background(tint(Color(0xC0030A0C)), RoundedCornerShape(26.dp))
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
        // poradie sa mení ťahaním za úchyt „═“ vpravo (ako vo Fold Launcheri)
        val order = remember(o.id, keys) { androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(keys) } }
        var dragKey by remember { mutableStateOf<String?>(null) }
        var dragOff by remember { mutableFloatStateOf(0f) }
        val dens = LocalDensity.current
        val rowPx = with(dens) { 50.dp.toPx() }
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().verticalScroll(scroll, enabled = dragKey == null).padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            order.forEachIndexed { i, k ->
                key(k) {
                    val h = abs(k.hashCode())
                    val bubble = when (h % 5) { 3 -> H.Purple; 4 -> H.Orange; else -> acc }
                    val dragging = dragKey == k
                    val handle = Modifier.pointerInput(k) {
                        detectDragGestures(
                            onDragStart = { dragKey = k; dragOff = 0f; haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                            onDragEnd = {
                                dragKey = null; dragOff = 0f
                                // ulož nové poradie (neinštalované aplikácie ostanú na konci)
                                val cur = sk.orbit.launcher.data.Store.orbs.value.firstOrNull { it.id == o.id }
                                if (cur != null) sk.orbit.launcher.data.Store.saveOrb(cur.copy(apps = order.toList() + cur.apps.filter { it !in order }))
                            },
                            onDragCancel = { dragKey = null; dragOff = 0f },
                        ) { ch, d ->
                            ch.consume()
                            dragOff += d.y
                            val idx = order.indexOf(k)
                            if (dragOff > rowPx / 2 && idx < order.size - 1) { order.removeAt(idx); order.add(idx + 1, k); dragOff -= rowPx }
                            else if (dragOff < -rowPx / 2 && idx > 0) { order.removeAt(idx); order.add(idx - 1, k); dragOff += rowPx }
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().height(50.dp)
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { if (dragging) { translationY = dragOff; scaleX = 1.02f; scaleY = 1.02f } }
                            .then(if (dragging) Modifier.background(acc.copy(alpha = 0.10f), RoundedCornerShape(18.dp)) else Modifier),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        FolderRow(k, apps.firstOrNull { it.key == k }?.let { sk.orbit.launcher.data.labelOf(it, st) } ?: "", bubble, holo, time, i, speed,
                            notifs[k.substringBefore('/')], handle, onClick = { onLaunch(k) }, onLong = { onLong(k) })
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

/** Riadok aplikácie v okne priečinka – svietiaca bublina s ikonou, celý názov a text notifikácie. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(k: String, label: String, col: Color, holo: Boolean, time: FloatState, i: Int, speed: Float, n: sk.orbit.launcher.data.NotifInfo?, handle: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    val st by sk.orbit.launcher.data.Store.settings.collectAsState()
    val ic = rememberIcon(k)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                flatState.value?.let { raisedCircle(it, center, r * 0.86f, 2.5f * density); return@Canvas }
                val pulse = 0.85f + 0.15f * sin(time.floatValue * speed * 1.3f + i)
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.5f * pulse), col.copy(alpha = 0.1f), Color.Transparent), center, r), r, center)
                drawCircle(col.copy(alpha = 0.45f), r * 0.74f, center, style = Stroke(1f * density))
            }
            if (ic != null) Image(ic, null, Modifier.size(30.dp).clip(CircleShape), colorFilter = if (holo) holoFilter(col) else null)
            if (st.badges && n != null) BadgeMark(n.count, Modifier.align(Alignment.TopEnd), 15.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(label, color = H.Text, fontSize = 15.sp,
                maxLines = if (st.notifText && n != null && n.line.isNotBlank()) 1 else 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
            if (st.notifText && n != null && n.line.isNotBlank()) androidx.compose.material3.Text(
                n.line, color = H.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // úchyt na zmenu poradia
        Box(handle.size(40.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(Icons.Filled.DragHandle, "Presunúť", tint = H.Dim, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Text2(label: String) {
    androidx.compose.material3.Text(
        label, color = H.Text, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center, lineHeight = 13.sp, modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** Zoznam notifikácií z orbu notifikácií – rovnaký vzhľad ako okno priečinka. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotifWindow(time: FloatState, speed: Float, modifier: Modifier, onClose: () -> Unit) {
    val acc = LocalAccent.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val items by Badges.items.collectAsState()
    val apps by Apps.list.collectAsState()
    val st by sk.orbit.launcher.data.Store.settings.collectAsState()
    Column(
        modifier
            .background(tint(Color(0xC0030A0C)), RoundedCornerShape(26.dp))
            .glass(acc, 26.dp, 1.2f)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Opustiť", Icons.AutoMirrored.Filled.ArrowBack, onClick = onClose)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                T("Notifikácie", 22.sp, H.Text, weight = FontWeight.Light)
                T(when (items.size) { 1 -> "1 notifikácia"; in 2..4 -> "${items.size} notifikácie"; else -> "${items.size} notifikácií" }, 11.sp, H.Dim)
            }
            GlassButton("Vymazať", Icons.Filled.ClearAll, onClick = { Badges.dismissAll(); onClose() })
        }
        val fmt = remember { java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            itemsIndexed(items, key = { _, n -> n.key }) { i, n ->
                val app = apps.firstOrNull { it.pkg == n.pkg && !it.work } ?: apps.firstOrNull { it.pkg == n.pkg }
                val label = app?.let { sk.orbit.launcher.data.labelOf(it, st) } ?: n.pkg
                val bubble = when (abs(n.pkg.hashCode()) % 5) { 3 -> H.Purple; 4 -> H.Orange; else -> acc }
                val ic = rememberIcon(app?.key)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                        .combinedClickable(onClick = { Badges.open(ctx, n); onClose() }, onLongClick = { if (n.clearable) Badges.dismiss(n) })
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2
                            flatState.value?.let { raisedCircle(it, center, r * 0.86f, 2.5f * density); return@Canvas }
                            val pulse = 0.85f + 0.15f * sin(time.floatValue * speed * 1.3f + i)
                            drawCircle(Brush.radialGradient(listOf(bubble.copy(alpha = 0.5f * pulse), bubble.copy(alpha = 0.1f), Color.Transparent), center, r), r, center)
                            drawCircle(bubble.copy(alpha = 0.45f), r * 0.74f, center, style = Stroke(1f * density))
                        }
                        if (ic != null) Image(ic, null, Modifier.size(30.dp).clip(CircleShape), colorFilter = if (st.holoIcons) holoFilter(bubble) else null)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Text(label, color = H.Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            androidx.compose.material3.Text(" · " + fmt.format(java.util.Date(n.time)), color = H.Dim, fontSize = 11.sp, maxLines = 1)
                        }
                        n.title?.takeIf { it.isNotBlank() }?.let {
                            androidx.compose.material3.Text(it, color = H.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        n.text?.takeIf { it.isNotBlank() }?.let {
                            androidx.compose.material3.Text(it, color = H.Dim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
                        }
                    }
                    if (n.clearable) Box(
                        Modifier.size(40.dp).clip(CircleShape).combinedClickable(onClick = { Badges.dismiss(n) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(Icons.Filled.Close, "Zrušiť", tint = H.Dim, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
