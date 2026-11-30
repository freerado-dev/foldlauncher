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
data class WidgetItem(val id: Int, val profile: String, val x: Float, val y: Float, val w: Float, val h: Float)

/** Hostiteľ widgetov – vlastný view zachytí podržanie aj nad tlačidlami widgetu. */
class OrbitWidgetHost(ctx: Context) : AppWidgetHost(ctx, 2048) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
        OrbitWidgetView(context)
}

class OrbitWidgetView(ctx: Context) : AppWidgetHostView(ctx) {
    var onLong: (() -> Unit)? = null
    var editing = false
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
                    o.getDouble("w").toFloat(), o.getDouble("h").toFloat())
            }
        }
    }

    private fun save() {
        val a = JSONArray()
        items.value.forEach { a.put(JSONObject().put("id", it.id).put("p", it.profile).put("x", it.x.toDouble()).put("y", it.y.toDouble())
            .put("w", it.w.toDouble()).put("h", it.h.toDouble())) }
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
