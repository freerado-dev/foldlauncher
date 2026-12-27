package sk.orbit.launcher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import sk.orbit.launcher.data.Widgets
import sk.orbit.launcher.ui.Bus
import sk.orbit.launcher.ui.OrbitRoot

class MainActivity : ComponentActivity() {
    private var pendingId = -1
    private var askedCalendarWrite = false
    private var pendingProfile = "outP"

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        pendingId = savedInstanceState?.getInt("pendingId", -1) ?: -1
        pendingProfile = savedInstanceState?.getString("pendingProfile") ?: "outP"
        Bus.addWidget = { info -> addWidget(info) }
        setContent { OrbitRoot() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("pendingId", pendingId)
        outState.putString("pendingProfile", pendingProfile)
    }

    override fun onStart() {
        super.onStart()
        runCatching { Widgets.host.startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { Widgets.host.stopListening() }
    }

    override fun onResume() {
        super.onResume()
        sk.orbit.launcher.data.Badges.rebind(this)
        sk.orbit.launcher.data.Shopping.sync(this)
        // zápis je v rovnakej skupine ako už povolené čítanie, systém ho zvyčajne povolí bez otázky
        if (!askedCalendarWrite && sk.orbit.launcher.data.Agenda.hasPermission(this) && !sk.orbit.launcher.data.Shopping.canDelete(this)) {
            askedCalendarWrite = true
            requestPermissions(arrayOf(android.Manifest.permission.WRITE_CALENDAR), REQ_CAL)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) Bus.home.tryEmit(Unit)
    }

    // ---------- pridanie widgetu: povolenie → nastavenie widgetu → umiestnenie ----------
    private fun addWidget(info: AppWidgetProviderInfo) {
        val id = runCatching { Widgets.host.allocateAppWidgetId() }.getOrElse {
            Toast.makeText(this, "Widget sa nepodarilo pridať", Toast.LENGTH_SHORT).show(); return
        }
        pendingId = id
        pendingProfile = Bus.profile
        val ok = runCatching { Widgets.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)
        if (ok) configure(id, info)
        else {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
                REQ_BIND,
            )
        }
    }

    private fun configure(id: Int, info: AppWidgetProviderInfo) {
        if (info.configure != null) {
            val started = runCatching {
                Widgets.host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONF, null)
            }.isSuccess
            if (!started) Widgets.add(id, pendingProfile)
        } else Widgets.add(id, pendingProfile)
    }

    @Deprecated("Výsledky pre widgety")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val id = pendingId
        if (id < 0) return
        when (requestCode) {
            REQ_BIND -> {
                val info = Widgets.info(id)
                if (resultCode == RESULT_OK && info != null) configure(id, info)
                else { runCatching { Widgets.host.deleteAppWidgetId(id) }; pendingId = -1 }
            }
            REQ_CONF -> {
                if (resultCode == RESULT_OK) Widgets.add(id, pendingProfile)
                else runCatching { Widgets.host.deleteAppWidgetId(id) }
                pendingId = -1
            }
        }
    }

    companion object {
        private const val REQ_BIND = 7101
        private const val REQ_CONF = 7102
        private const val REQ_CAL = 7103
    }
}
