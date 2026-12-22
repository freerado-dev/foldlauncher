package sk.orbit.launcher.data

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Widget na ploche: id systému, profil displeja a poloha/veľkosť v dp. */
data class WidgetItem(val id: Int, val profile: String, val x: Float, val y: Float, val w: Float, val h: Float,
    /** pozadie widgetu sa nahradí pozadím podľa témy launchera */
    val themed: Boolean = true)

/** Farby témy pre widget: pozadie, na ktorom bude ležať, a farba textu (ARGB). */
data class WidgetStyle(val base: Int, val text: Int)

/** Hostiteľ widgetov – vlastný view zachytí podržanie aj nad tlačidlami widgetu. */
class OrbitWidgetHost(ctx: Context) : AppWidgetHost(ctx, 2048) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
        OrbitWidgetView(context)
}

class OrbitWidgetView(ctx: Context) : AppWidgetHostView(ctx) {
    var onLong: (() -> Unit)? = null
    var editing = false

    // ---------- pozadie podľa témy ----------
    /** null = pôvodný vzhľad widgetu */
    var style: WidgetStyle? = null
        set(v) { if (field != v) { restore(); field = v; restyle() } }
    private val oldBg = java.util.WeakHashMap<android.view.View, android.graphics.drawable.Drawable>()
    private val oldAlpha = java.util.WeakHashMap<android.view.View, Float>()
    private val oldText = java.util.WeakHashMap<android.widget.TextView, android.content.res.ColorStateList>()
    private val tinted = java.util.WeakHashMap<android.widget.ImageView, Boolean>()

    override fun updateAppWidget(remoteViews: android.widget.RemoteViews?) {
        super.updateAppWidget(remoteViews)
        // obnovené údaje môžu pozadie nastaviť znova
        restyle()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        restyle()
    }

    private fun restore() {
        oldBg.entries.toList().forEach { (v, d) -> v.background = d }
        oldAlpha.entries.toList().forEach { (v, a) -> v.alpha = a }
        oldText.entries.toList().forEach { (v, c) -> v.setTextColor(c) }
        tinted.keys.toList().forEach { it.clearColorFilter() }
        oldBg.clear(); oldAlpha.clear(); oldText.clear(); tinted.clear()
    }

    private fun restyle() {
        val st = style ?: return
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        if (w <= 0 || h <= 0) return
        runCatching {
            for (i in 0 until childCount) stripBackground(getChildAt(i), w, h, 0)
            // texty a ikony prefarbíme len vtedy, keď sme pozadie naozaj odstránili
            if (oldBg.isNotEmpty() || oldAlpha.isNotEmpty()) for (i in 0 until childCount) recolor(getChildAt(i), st)
        }
    }

    /** Odstráni jednofarebné pozadie cez (takmer) celý widget; fotky a obrázky nechá. */
    private fun stripBackground(v: android.view.View, w: Int, h: Int, level: Int) {
        if (v.width < w * 0.85f || v.height < h * 0.85f || level > 8) return
        val bg = v.background
        if (bg != null && plain(v.width, v.height) { bg.draw(it) }) { oldBg[v] = bg; v.background = null }
        if (v is android.widget.ImageView) {
            if (v.alpha > 0f && v.drawable != null && plain(v.width, v.height) { v.draw(it) }) { oldAlpha[v] = v.alpha; v.alpha = 0f }
        } else if (v is android.view.ViewGroup) for (i in 0 until v.childCount) stripBackground(v.getChildAt(i), w, h, level + 1)
    }

    private fun sample(w: Int, h: Int, draw: (android.graphics.Canvas) -> Unit): IntArray? = runCatching {
        val n = SAMPLE
        val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.scale(n / w.toFloat(), n / h.toFloat())
        draw(c)
        IntArray(n * n).also { b.getPixels(it, 0, n, 0, 0, n, n); b.recycle() }
    }.getOrNull()

    private fun plain(w: Int, h: Int, draw: (android.graphics.Canvas) -> Unit): Boolean {
        val px = sample(w, h, draw) ?: return false
        val ref = px[SAMPLE * SAMPLE / 2 + SAMPLE / 2]
        if (ref ushr 24 < 20) return false
        for (y in 4 until SAMPLE - 4) for (x in 4 until SAMPLE - 4) {
            val p = px[y * SAMPLE + x]
            for (s in intArrayOf(0, 8, 16, 24)) if (Math.abs((p shr s and 0xFF) - (ref shr s and 0xFF)) > 14) return false
        }
        return true
    }

    private fun contrast(a: Int, b: Int): Double {
        val x = android.graphics.Color.luminance(a); val y = android.graphics.Color.luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    /** Texty a jednofarebné ikony, ktoré by na novom pozadí nebolo vidno, dostanú farbu textu témy. */
    private fun recolor(v: android.view.View, st: WidgetStyle) {
        // vlastná karta alebo tlačidlo má svoje farby (priehľadný efekt ťuknutia nevadí)
        v.background?.let { bg ->
            val px = if (v.width > 0 && v.height > 0) sample(v.width, v.height) { bg.draw(it) } else null
            if (px == null || px[SAMPLE * SAMPLE / 2 + SAMPLE / 2] ushr 24 > 40) return
        }
        when (v) {
            is android.widget.TextView -> if (contrast(v.currentTextColor or (0xFF shl 24), st.base) < 3.0) {
                oldText[v] = v.textColors
                v.setTextColor(st.text)
            }
            is android.widget.ImageView -> {
                if (v.width <= 0 || v.height <= 0 || v.alpha == 0f || v.drawable == null || v in tinted || v.colorFilter != null) return
                val px = (sample(v.width, v.height) { v.draw(it) } ?: return).filter { it ushr 24 > 200 }
                if (px.isEmpty()) return
                val gray = px.all { p ->
                    val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
                    maxOf(r, g, b) - minOf(r, g, b) < 24
                }
                if (gray && px.all { contrast(it, st.base) < 2.5 }) { tinted[v] = true; v.setColorFilter(st.text, android.graphics.PorterDuff.Mode.SRC_IN) }
            }
            is android.view.ViewGroup -> for (i in 0 until v.childCount) recolor(v.getChildAt(i), st)
        }
    }

    private companion object { const val SAMPLE = 24 }

    private var longFired = false
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val longRunnable = Runnable { longFired = true; onLong?.invoke() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (editing) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longFired = false; downX = ev.x; downY = ev.y
                postDelayed(longRunnable, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (Math.abs(ev.x - downX) > slop || Math.abs(ev.y - downY) > slop) removeCallbacks(longRunnable)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longRunnable)
        }
        return longFired
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (editing) return false
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) removeCallbacks(longRunnable)
        return longFired || super.onTouchEvent(event)
    }
}

object Widgets {
    lateinit var host: OrbitWidgetHost
    lateinit var manager: AppWidgetManager
    val items = MutableStateFlow<List<WidgetItem>>(emptyList())
    private lateinit var ctx: Context

    fun init(c: Context) {
        ctx = c.applicationContext
        manager = AppWidgetManager.getInstance(ctx)
        host = OrbitWidgetHost(ctx)
        runCatching {
            val a = JSONArray(ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE).getString("widgets", "[]") ?: "[]")
            items.value = (0 until a.length()).map {
                val o = a.getJSONObject(it)
                WidgetItem(o.getInt("id"), o.getString("p"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat(),
                    o.getDouble("w").toFloat(), o.getDouble("h").toFloat(), o.optBoolean("t", true))
            }
        }
    }

    private fun save() {
        val a = JSONArray()
        items.value.forEach { a.put(JSONObject().put("id", it.id).put("p", it.profile).put("x", it.x.toDouble()).put("y", it.y.toDouble())
            .put("w", it.w.toDouble()).put("h", it.h.toDouble()).put("t", it.themed)) }
        ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE).edit().putString("widgets", a.toString()).apply()
    }

    fun info(id: Int): AppWidgetProviderInfo? = runCatching { manager.getAppWidgetInfo(id) }.getOrNull()

    fun add(id: Int, profile: String) {
        val inf = info(id)
        val dens = ctx.resources.displayMetrics.density
        val w = ((inf?.minWidth ?: 300) / dens).coerceIn(120f, 600f)
        val h = ((inf?.minHeight ?: 160) / dens).coerceIn(80f, 600f)
        items.value = items.value + WidgetItem(id, profile, 24f, 140f, w, h)
        save()
    }

    fun update(item: WidgetItem) {
        items.value = items.value.map { if (it.id == item.id) item else it }
        save()
    }

    fun setThemed(id: Int, on: Boolean) {
        items.value = items.value.map { if (it.id == id) it.copy(themed = on) else it }
        save()
    }

    fun remove(id: Int) {
        items.value = items.value.filterNot { it.id == id }
        runCatching { host.deleteAppWidgetId(id) }
        save()
    }

    /** Veľkosť, ktorú widget dostane (aby sa jeho obsah správne rozložil). */
    @Suppress("DEPRECATION")
    fun applySize(v: AppWidgetHostView, wDp: Float, hDp: Float) {
        runCatching { v.updateAppWidgetSize(Bundle(), wDp.toInt(), hDp.toInt(), wDp.toInt(), hDp.toInt()) }
    }
}
