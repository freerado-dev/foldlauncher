package sk.orbit.launcher.data

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** Správca zariadenia – iba na zamknutie obrazovky (bez služby Dostupnosti, ktorú blokuje Play Protect). */
class LockAdmin : DeviceAdminReceiver()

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

    /** Zamkne obrazovku; ak povolenie chýba, vyžiada ho. */
    fun lock(ctx: Context) {
        if (enabled(ctx)) {
            if (runCatching { ctx.getSystemService(DevicePolicyManager::class.java).lockNow() }.isSuccess) return
        }
        Toast.makeText(ctx, "Povoľ Orbit Launcheru zamykanie obrazovky", Toast.LENGTH_SHORT).show()
        requestAdmin(ctx)
    }
}
