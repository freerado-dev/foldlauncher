package sk.orbit.launcher.data

import android.accessibilityservice.AccessibilityService
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/** Správca zariadenia – záložné zamykanie (po ňom systém pri odomknutí vyžaduje PIN). */
class LockAdmin : DeviceAdminReceiver()

/** Služba Dostupnosti – zamknutie ako tlačidlom (biometria potom funguje), ako vo Fold Launcheri. */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
        // služba slúži len na zamknutie – nechceme dostávať žiadne udalosti z iných aplikácií
        runCatching { serviceInfo = serviceInfo.apply { eventTypes = 0; packageNames = arrayOf(packageName) } }
    }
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
    private fun admin(ctx: Context) = ComponentName(ctx, LockAdmin::class.java)

    fun enabled(ctx: Context): Boolean =
        runCatching { ctx.getSystemService(DevicePolicyManager::class.java).isAdminActive(admin(ctx)) }.getOrDefault(false)

    fun requestAdmin(ctx: Context) {
        runCatching {
            ctx.startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(ctx))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Orbit Launcher zamkne obrazovku dvojitým ťuknutím na plochu. Po takomto zamknutí môže systém pri prvom odomknutí chcieť PIN namiesto odtlačku.")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    val serviceOn: Boolean get() = LockService.instance != null

    fun openAccessibility(ctx: Context) {
        Toast.makeText(ctx, "Zapni „Orbit Launcher – zamknutie“ v Dostupnosti → Nainštalované aplikácie", Toast.LENGTH_LONG).show()
        runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun notifications(): Boolean =
        LockService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) == true

    /** Zamkne obrazovku: najprv službou Dostupnosti (biometria ostane), inak správcom zariadenia. */
    fun lock(ctx: Context) {
        val svc = LockService.instance
        if (svc != null && svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) return
        if (enabled(ctx)) {
            if (runCatching { ctx.getSystemService(DevicePolicyManager::class.java).lockNow() }.isSuccess) return
        }
        openAccessibility(ctx)
    }
}
