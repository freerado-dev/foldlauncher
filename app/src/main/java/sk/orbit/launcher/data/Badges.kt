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

/** Jedna notifikácia pre zoznam v orbe notifikácií. */
data class NotifItem(
    val key: String, val pkg: String, val title: String?, val text: String?, val time: Long,
    val intent: android.app.PendingIntent?, val clearable: Boolean, val autoCancel: Boolean,
)

object Badges {
    val state = MutableStateFlow<Map<String, NotifInfo>>(emptyMap())
    val items = MutableStateFlow<List<NotifItem>>(emptyList())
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

    /** Otvorí notifikáciu (ako ťuknutie v lište); ak sa nedá, otvorí aplikáciu. */
    fun open(ctx: Context, n: NotifItem) {
        val ok = n.intent != null && runCatching {
            val opts = if (android.os.Build.VERSION.SDK_INT >= 34)
                android.app.ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                    android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
            n.intent.send(ctx, 0, null, null, null, null, opts)
        }.isSuccess
        if (!ok) runCatching {
            ctx.packageManager.getLaunchIntentForPackage(n.pkg)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        if (n.autoCancel) dismiss(n)
    }

    fun dismiss(n: NotifItem) { runCatching { service?.cancelNotification(n.key) } }

    fun dismissAll() { runCatching { service?.cancelAllNotifications() } }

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
        Badges.items.value = emptyList()
        runCatching { NotificationListenerService.requestRebind(component(this)) }
    }
    override fun onNotificationRankingUpdate(rankingMap: NotificationListenerService.RankingMap?) = refresh()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    // viac zmien naraz (napr. skupina správ) spojíme do jedného prepočtu
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val doRefresh = Runnable { runCatching { refreshUnsafe() } }
    private fun refresh() {
        handler.removeCallbacks(doRefresh)
        handler.postDelayed(doRefresh, 150)
    }

    private fun refreshUnsafe() {
        val list = runCatching { activeNotifications }.getOrNull() ?: return
        val out = HashMap<String, NotifInfo>()
        val shown = list.filter { !it.isOngoing && it.packageName != packageName }
        Badges.items.value = shown
            .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .map { sb ->
                // poškodené „extras“ niektorých aplikácií nesmú zhodiť launcher – vtedy bez textu
                val (title, text) = runCatching {
                    val e = sb.notification.extras
                    e?.getCharSequence(Notification.EXTRA_TITLE)?.toString() to
                        (e?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e?.getCharSequence(Notification.EXTRA_TEXT))?.toString()
                }.getOrDefault(null to null)
                NotifItem(
                    sb.key, sb.packageName, title, text,
                    sb.postTime, sb.notification.contentIntent, sb.isClearable,
                    (sb.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0,
                )
            }
            .sortedByDescending { it.time }
        shown
            .groupBy { it.packageName }
            .forEach { (pkg, all) ->
                val real = all.filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
                val use = real.ifEmpty { all }.sortedBy { it.postTime }
                val lastN = use.last()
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
                out[pkg] = NotifInfo(use.size, title, text, lastN.postTime)
            }
        Badges.state.value = out
    }

    companion object {
        fun component(ctx: Context) = ComponentName(ctx, BadgeService::class.java)
    }
}
