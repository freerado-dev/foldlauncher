package sk.orbit.launcher.data

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/** Služba dostupnosti len na zamknutie obrazovky (a otvorenie notifikácií). */
class LockService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: LockService? = null
    }
}

object Lock {
    val enabled: Boolean get() = LockService.instance != null

    fun openAccessibility(ctx: Context) {
        Toast.makeText(ctx, "Zapni „Orbit Launcher – zamknutie“ v Dostupnosti → Nainštalované aplikácie", Toast.LENGTH_LONG).show()
        runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Zamkne obrazovku; ak služba nie je zapnutá, otvorí nastavenia Dostupnosti. */
    fun lock(ctx: Context) {
        val svc = LockService.instance
        if (svc != null && svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) return
        openAccessibility(ctx)
    }

    fun notifications(): Boolean =
        LockService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) == true
}
