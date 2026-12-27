package sk.orbit.launcher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.Html
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ShopItem(val id: String, val text: String, val done: Boolean = false)

/**
 * Nákupný zoznam. Položky prichádzajú z udalosti v kalendári s názvom „Orbit nákup“
 * (v popise je na každom riadku jedna položka) alebo sa dopíšu ručne.
 * Keď zo zoznamu zmiznú všetky položky udalosti, udalosť sa z kalendára zmaže.
 */
object Shopping {
    val items = MutableStateFlow<List<ShopItem>>(emptyList())
    private val TITLES = setOf("orbit nákup", "orbit nakup")
    private const val DAY = 24L * 3600 * 1000

    private lateinit var prefs: SharedPreferences
    private lateinit var appCtx: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var observing = false

    fun isShoppingEvent(title: String?) = title?.trim()?.lowercase() in TITLES

    fun canDelete(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        prefs = ctx.getSharedPreferences("shopping", Context.MODE_PRIVATE)
        items.value = runCatching {
            val a = JSONArray(prefs.getString("items", "[]"))
            (0 until a.length()).map { a.getJSONObject(it) }.map { ShopItem(it.getString("id"), it.getString("t"), it.optBoolean("d")) }
        }.getOrDefault(emptyList())
        sync(ctx)
    }

    /** Načíta nové položky z kalendára a začne sledovať jeho zmeny (ak je povolený prístup). */
    fun sync(ctx: Context) {
        val app = ctx.applicationContext
        if (!Agenda.hasPermission(app)) return
        if (!observing) observing = runCatching {
            app.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = schedule(app)
            })
        }.isSuccess
        schedule(app)
    }

    /** Kalendár pri synchronizácii hlási veľa zmien naraz – počkáme, kým sa ustália. */
    private fun schedule(app: Context) {
        job?.cancel()
        job = scope.launch { delay(400); runCatching { importEvents(app) }; runCatching { deleteFinished(app) } }
    }

    private fun importEvents(ctx: Context) {
        val now = System.currentTimeMillis()
        val found = ArrayList<Pair<String, List<String>>>()
        ctx.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(CalendarContract.Events._ID, CalendarContract.Events.TITLE, CalendarContract.Events.DESCRIPTION, CalendarContract.Events.DTSTART),
            "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DELETED} = 0", arrayOf("${now - 2 * DAY}"),
            CalendarContract.Events.DTSTART + " ASC",
        )?.use { c ->
            while (c.moveToNext()) if (isShoppingEvent(c.getString(1)))
                found += "${c.getLong(0)}:${c.getLong(3)}" to parse(c.getString(2))
        }
        if (found.isEmpty()) return
        synchronized(this) {
            // čo už z danej udalosti prišlo, sa druhýkrát nepridá (ani keď to používateľ vymazal)
            val seen = runCatching { JSONObject(prefs.getString("seen", "{}") ?: "{}") }.getOrDefault(JSONObject())
            var changed = false
            for ((key, lines) in found) {
                val old = seen.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
                val fresh = lines.filter { norm(it) !in old }
                if (fresh.isEmpty()) continue
                fresh.forEach { put(it) }
                seen.put(key, JSONArray((old + fresh.map { norm(it) }).distinct()))
                changed = true
            }
            if (!changed) return
            prefs.edit().putString("seen", seen.toString()).apply()
            save()
        }
    }

    /** Zmaže z kalendára udalosti, z ktorých už v zozname nie je ani jedna položka. */
    private fun deleteFinished(ctx: Context) {
        if (!canDelete(ctx)) return
        synchronized(this) {
            val seen = runCatching { JSONObject(prefs.getString("seen", "{}") ?: "{}") }.getOrDefault(JSONObject())
            val open = items.value.map { norm(it.text) }.toSet()
            var changed = false
            for (key in seen.keys().asSequence().toList()) {
                val a = seen.optJSONArray(key) ?: continue
                val lines = (0 until a.length()).map { a.getString(it) }
                if (lines.any { it in open }) continue
                val id = key.substringBefore(':').toLongOrNull() ?: continue
                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
                val cur = ctx.contentResolver.query(
                    uri, arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART, CalendarContract.Events.DESCRIPTION),
                    "${CalendarContract.Events.DELETED} = 0", null, null,
                ) ?: continue
                // mažeme iba našu udalosť; ak v nej medzičasom pribudla položka, ostane
                val state = cur.use { c ->
                    when {
                        !c.moveToFirst() || !isShoppingEvent(c.getString(0)) || "$id:${c.getLong(1)}" != key -> 0
                        parse(c.getString(2)).all { norm(it) in lines } -> 1
                        else -> 2
                    }
                }
                if (state == 2) continue
                if (state == 1 && runCatching { ctx.contentResolver.delete(uri, null, null) }.getOrDefault(0) == 0) continue
                seen.remove(key)
                changed = true
            }
            if (changed) prefs.edit().putString("seen", seen.toString()).apply()
        }
    }

    private fun norm(s: String) = s.trim().lowercase()

    /** Popis udalosti → položky. Google kalendár môže popis uložiť ako HTML. */
    fun parse(desc: String?): List<String> {
        if (desc.isNullOrBlank()) return emptyList()
        val plain = if (Regex("<[a-zA-Z/][^>]*>|&[a-z#0-9]+;").containsMatchIn(desc))
            Html.fromHtml(desc.replace("\n", "<br>"), Html.FROM_HTML_MODE_COMPACT).toString() else desc
        val rows = plain.split('\n', '\r', '\u2028').filter { it.isNotBlank() }
        // jediný riadok „mlieko, chlieb“ rozdelíme podľa čiarky; „1,5 l“ ostane celé
        val parts = if (rows.size == 1) rows[0].split(Regex(",\\s+")) else rows
        return parts.map { it.trim().trimStart('-', '•', '*', '–').trim() }.filter { it.isNotEmpty() }.distinctBy { norm(it) }
    }

    /** Pridá položku; ak už v zozname je, iba zruší odškrtnutie. */
    private fun put(text: String) {
        val l = items.value
        val i = l.indexOfFirst { norm(it.text) == norm(text) }
        items.value = if (i >= 0) l.map { if (it.id == l[i].id) it.copy(done = false) else it }
            else l + ShopItem(UUID.randomUUID().toString(), text)
    }

    private fun edit(f: () -> Unit) = synchronized(this) { f(); save() }

    fun add(text: String) = edit { text.split(Regex(",\\s+")).map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) } }
    fun toggle(id: String) = edit { items.value = items.value.map { if (it.id == id) it.copy(done = !it.done) else it } }
    fun remove(id: String) { edit { items.value = items.value.filterNot { it.id == id } }; sync(appCtx) }
    fun removeDone() { edit { items.value = items.value.filterNot { it.done } }; sync(appCtx) }

    private fun save() {
        val a = JSONArray()
        items.value.forEach { a.put(JSONObject().put("id", it.id).put("t", it.text).put("d", it.done)) }
        prefs.edit().putString("items", a.toString()).apply()
    }
}
