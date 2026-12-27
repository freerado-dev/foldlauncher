package sk.orbit.launcher

import android.app.Application
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.Store

class App : Application() {
    companion object { const val CRASH_FILE = "posledna-chyba.txt" }

    override fun onCreate() {
        super.onCreate()
        // Pri páde uložíme výpis chyby – launcher ho pri ďalšom štarte ukáže.
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { java.io.File(filesDir, CRASH_FILE).writeText(android.util.Log.getStackTraceString(e)) }
            prev?.uncaughtException(t, e)
        }
        Store.init(this)
        Apps.init(this)
        sk.orbit.launcher.data.Widgets.init(this)
        sk.orbit.launcher.data.Headphones.start(this)
        sk.orbit.launcher.data.Shopping.init(this)
    }
}
