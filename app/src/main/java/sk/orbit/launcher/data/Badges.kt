package sk.orbit.launcher.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow

/** Notifikácie jednej aplikácie: počet, posledný nadpis a text, čas. */
data class NotifInfo(val count: Int, val title: String?, val text: String?, val time: Long = 0) {
    /** Krátky popis ako vo Fold Launcheri: „Nadpis · text“. */
    val line: String get() = listOfNotNull(title?.takeIf { it.isNotBlank() }, text?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

object Badges {
    val state = MutableStateFlow<Map<String, NotifInfo>>(emptyMap())
    val connected = MutableStateFlow(false)
    @Volatile var service: BadgeService? = null

    fun enabled(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** Po aktualizácii APK systém službu často nepripojí znova – vyžiadame to. */
    fun rebind(ctx: Context) {
        if (enabled(ctx) && !connected.value) runCatching {
            NotificationListenerService.requestRebind(BadgeService.component(ctx))
        }
    }

    fun openAccess(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Súhrn pre priečinok: súčet a najnovšia notifikácia. */
    fun forKeys(keys: List<String>, map: Map<String, NotifInfo>): Pair<Int, Pair<String, NotifInfo>?> {
        var sum = 0
        var best: Pair<String, NotifInfo>? = null
        for (k in keys) {
            val pkg = k.substringBefore('/')
            val n = map[pkg] ?: continue
            sum += n.count
            if (best == null || n.time > best.second.time) best = k to n
        }
        return sum to best
    }
}

/** Počúva notifikácie len kvôli odznakom a krátkemu textu pri ikonách. */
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

    private fun refresh() {
        val list = runCatching { activeNotifications }.getOrNull() ?: return
        val out = HashMap<String, NotifInfo>()
        list.filter { !it.isOngoing && it.packageName != packageName }
            .groupBy { it.packageName }
            .forEach { (pkg, all) ->
                val real = all.filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
                val use = real.ifEmpty { all }.sortedBy { it.postTime }
                val lastN = use.last()
                val last = lastN.notification.extras
                out[pkg] = NotifInfo(
                    use.size,
                    last?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                    (last?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: last?.getCharSequence(Notification.EXTRA_TEXT))?.toString(),
                    lastN.postTime,
                )
            }
        Badges.state.value = out
    }

    companion object {
        fun component(ctx: Context) = ComponentName(ctx, BadgeService::class.java)
    }
}
