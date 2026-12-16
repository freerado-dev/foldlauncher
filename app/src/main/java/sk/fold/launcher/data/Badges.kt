package sk.fold.launcher.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow

data class NotifInfo(val count: Int, val title: String?, val text: String?)

object Badges {
    val state = MutableStateFlow<Map<String, NotifInfo>>(emptyMap())
    /** true, keď je služba skutočne pripojená k systému (nie len povolená). */
    val connected = MutableStateFlow(false)

    /** Po aktualizácii APK systém službu často nepripojí znova – vyžiadame to. */
    fun rebind(ctx: Context) {
        if (enabled(ctx) && !connected.value) runCatching {
            NotificationListenerService.requestRebind(BadgeService.component(ctx))
        }
    }
    @Volatile var service: BadgeService? = null

    /** Zruší všetky zrušiteľné notifikácie aplikácie (potiahnutím po riadku). */
    fun dismiss(pkg: String): Boolean {
        val svc = service ?: return false
        return runCatching {
            val keys = svc.activeNotifications.filter { it.packageName == pkg && it.isClearable }.map { it.key }
            if (keys.isEmpty()) return false
            svc.cancelNotifications(keys.toTypedArray())
            true
        }.getOrDefault(false)
    }

    fun enabled(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
}

/** Počúva notifikácie len kvôli odznakom a textu v obľúbených. */
class BadgeService : NotificationListenerService() {
    override fun onListenerConnected() {
        Badges.service = this
        Badges.connected.value = true
        refresh()
    }
    override fun onListenerDisconnected() {
        if (Badges.service === this) Badges.service = null
        Badges.connected.value = false
        Badges.state.value = emptyMap()
        runCatching { NotificationListenerService.requestRebind(component(this)) }
    }
    override fun onNotificationRankingUpdate(rankingMap: NotificationListenerService.RankingMap?) = refresh()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() = runCatching { refreshUnsafe() }.let { }

    private fun refreshUnsafe() {
        val list = runCatching { activeNotifications }.getOrNull() ?: return
        val out = HashMap<String, NotifInfo>()
        list.filter { !it.isOngoing && it.packageName != packageName }
            .groupBy { it.packageName }
            .forEach { (pkg, all) ->
                // Súhrnné notifikácie skupín nepočítame, ak má aplikácia aj jednotlivé správy.
                val real = all.filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
                val use = real.ifEmpty { all }.sortedBy { it.postTime }
                // Niektoré aplikácie posielajú poškodené „extras“ (napr. duplicitný kľúč) – čítanie by zhodilo launcher.
                // Vtedy použijeme iný (starší) záznam, alebo aspoň len počet bez textu.
                var title: String? = null
                var text: String? = null
                for (sbn in use.asReversed()) {
                    val ok = runCatching {
                        val e = sbn.notification.extras
                        title = e?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                        text = (e?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e?.getCharSequence(Notification.EXTRA_TEXT))?.toString()
                    }.isSuccess
                    if (ok) break
                    title = null; text = null
                }
                out[pkg] = NotifInfo(use.size, title, text)
            }
        Badges.state.value = out
    }

    companion object {
        fun component(ctx: Context) = ComponentName(ctx, BadgeService::class.java)
    }
}
