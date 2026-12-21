package sk.orbit.launcher.data

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.service.notification.StatusBarNotification
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/**
 * Dostupné aktualizácie aplikácií.
 * Zisťujú sa z notifikácií Obchodu Google Play a Galaxy Store („Aktualizácie sú k dispozícii: …“),
 * lebo Android iným aplikáciám priamo nepovie, ktorá aplikácia má novú verziu.
 */
object Updates {
    const val PLAY = "com.android.vending"
    const val GALAXY = "com.sec.android.app.samsungapps"

    /** balík → (zdroj obchodu, čas zistenia) */
    val state = MutableStateFlow<Map<String, Pair<String, Long>>>(emptyMap())
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("updates", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val j = JSONObject(prefs(c).getString("map", "{}") ?: "{}")
            val m = HashMap<String, Pair<String, Long>>()
            j.keys().forEach { k -> val o = j.getJSONObject(k); m[k] = o.getString("s") to o.getLong("t") }
            state.value = m
        }
        prune(c)
    }

    private fun save(c: Context, m: Map<String, Pair<String, Long>>) {
        state.value = m
        val j = JSONObject()
        m.forEach { (k, v) -> j.put(k, JSONObject().put("s", v.first).put("t", v.second)) }
        prefs(c).edit().putString("map", j.toString()).apply()
    }

    /** Odstráni aplikácie, ktoré sa medzitým aktualizovali alebo odinštalovali. */
    fun prune(c: Context) {
        val m = state.value
        if (m.isEmpty()) return
        val pm = c.packageManager
        val keep = m.filter { (pkg, v) ->
            val info = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull() ?: return@filter false
            info.lastUpdateTime < v.second
        }
        if (keep.size != m.size) save(c, keep)
    }

    private fun texts(n: Notification): String = runCatching {
        val e = n.extras ?: return ""
        val parts = ArrayList<String>()
        listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT, Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT, Notification.EXTRA_INFO_TEXT, Notification.EXTRA_TITLE_BIG)
            .forEach { k -> e.getCharSequence(k)?.toString()?.let { parts += it } }
        e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { parts += it.toString() }
        parts.joinToString("\n")
    }.getOrDefault("")

    private val updateWords = listOf("aktualiz", "update", "dostupn", "k dispozícii", "available")
    private val doneWords = listOf("aktualizované", "aktualizovaná", "aktualizovaný", "boli aktualizov", "bola aktualizov",
        "updated", "nainštalovan", "installed", "sťahuje", "downloading", "inštaluje", "installing")

    /** Prejde aktívne notifikácie obchodov a označí aplikácie s aktualizáciou. */
    fun scan(c: Context, list: Array<StatusBarNotification>) {
        load(c)
        val apps = Apps.list.value
        if (apps.isEmpty()) return
        val found = HashMap(state.value)
        var changed = false
        for (sbn in list) {
            val src = sbn.packageName
            if (src != PLAY && src != GALAXY) continue
            val txt = texts(sbn.notification)
            val low = txt.lowercase()
            if (updateWords.none { low.contains(it) } || doneWords.any { low.contains(it) }) continue
            // najprv dlhšie názvy, aby „MetaTrader 5“ nezobral aj „MetaTrader“
            var rest = low
            apps.filter { !it.work && it.label.length >= 3 }.distinctBy { it.pkg }.sortedByDescending { it.label.length }.forEach { a ->
                val l = a.label.lowercase()
                val i = rest.indexOf(l)
                if (i >= 0) {
                    val before = if (i == 0) ' ' else rest[i - 1]
                    val after = if (i + l.length >= rest.length) ' ' else rest[i + l.length]
                    if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) {
                        rest = rest.replaceRange(i, i + l.length, " ".repeat(l.length))
                        if (found[a.pkg] == null) { found[a.pkg] = src to System.currentTimeMillis(); changed = true }
                    }
                }
            }
        }
        if (changed) save(c, found)
    }

    /** Otvorí stránku aplikácie v obchode, kde stačí ťuknúť na „Aktualizovať“. */
    fun open(c: Context, pkg: String) {
        val src = state.value[pkg]?.first ?: runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 30) c.packageManager.getInstallSourceInfo(pkg).installingPackageName
            else @Suppress("DEPRECATION") c.packageManager.getInstallerPackageName(pkg)
        }.getOrNull() ?: PLAY
        val tries = if (src == GALAXY) listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("samsungapps://ProductDetail/$pkg")).setPackage(GALAXY),
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).setPackage(PLAY),
        ) else listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).setPackage(PLAY),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")),
        )
        for (i in tries) {
            if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
        Toast.makeText(c, "Obchod sa nepodarilo otvoriť", Toast.LENGTH_SHORT).show()
    }

    /** Zoznam „Moje aplikácie“ v Obchode Play (Spravovať aplikácie → aktualizácie). */
    fun openAll(c: Context) {
        val tries = listOf(
            Intent("com.google.android.finsky.VIEW_MY_DOWNLOADS").setPackage(PLAY),
            Intent(Intent.ACTION_VIEW, Uri.parse("market://myapps")).setPackage(PLAY),
            c.packageManager.getLaunchIntentForPackage(PLAY),
        )
        for (i in tries) {
            if (i != null && runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }
}
