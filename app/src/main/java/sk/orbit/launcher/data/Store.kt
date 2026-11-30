package sk.orbit.launcher.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Štýl stredového jadra. */
enum class CoreStyle(val label: String) {
    GALAXY_RING("Galaxia + kruh"),
    GALAXY("Galaxia"),
    CLASSIC("Klasický kruh"),
    RADAR("Radar"),
}

/** Štýly animácie orbu (index uložený v Orb.style, -1 = automaticky). */
val OrbStyles = listOf("Kruh", "Planéta", "Gyroskop", "Radar", "Pulz")

/**
 * Orb – buď jedna aplikácia (app), alebo priečinok s aplikáciami (apps).
 * color = index do palety, -1 = farba témy.
 */
data class Orb(
    val id: String = UUID.randomUUID().toString(),
    val folder: Boolean = false,
    val name: String = "",
    val app: String? = null,
    val apps: List<String> = emptyList(),
    val color: Int = -1,
    val style: Int = -1,
)

data class Settings(
    val accent: Int = 0,
    val core: CoreStyle = CoreStyle.GALAXY_RING,
    // na šírku
    val leftPanel: Boolean = true,
    val rightPanel: Boolean = true,
    val topBar: Boolean = true,
    // na výšku
    val topWidget: Boolean = true,
    // obe orientácie
    val searchBar: Boolean = true,
    val recentBar: Boolean = true,
    val rotateOrbs: Boolean = true,
    val orbLines: Boolean = true,
    val speed: Float = 1f,
    val particles: Float = 1f,
    val orbScale: Float = 1f,
    val holoIcons: Boolean = false,
    val seconds: Boolean = true,
    val weather: Boolean = true,
    val city: String = "",
    // guľa orbov
    val spread: Float = 1.3f,
    // panely – spoločné
    val panelWidth: Float = 1f,
    val panelAlpha: Float = 1f,
    // ľavý panel
    val lpClock: Boolean = true,
    val lpWeather: Boolean = true,
    val lpDevice: Boolean = true,
    val lpEvents: Int = 3,
    val lpAlarm: Boolean = true,
    val lpRecent: Int = 4,
    // pravý panel
    val rpNote: Boolean = true,
    val rpStats: Boolean = true,
    val rpLog: Int = 7,
    // horná lišta / horný widget
    val topChips: Boolean = true,
    val ptWeather: Boolean = true,
    val ptBattery: Boolean = true,
    val ptChips: Boolean = true,
    // spodné lišty
    val recentCount: Int = 7,
    val searchMic: Boolean = true,
    val initialized: Boolean = false,
)

data class Launch(val key: String, val at: Long)

object Store {
    val settings = MutableStateFlow(Settings())
    val orbs = MutableStateFlow<List<Orb>>(emptyList())
    val history = MutableStateFlow<List<Launch>>(emptyList())
    val note = MutableStateFlow("")
    private lateinit var prefs: SharedPreferences

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE)
        runCatching { settings.value = parseSettings(JSONObject(prefs.getString("settings", "{}") ?: "{}")) }
        runCatching {
            val a = JSONArray(prefs.getString("orbs", "[]") ?: "[]")
            orbs.value = (0 until a.length()).map { parseOrb(a.getJSONObject(it)) }
        }
        runCatching {
            val a = JSONArray(prefs.getString("history", "[]") ?: "[]")
            history.value = (0 until a.length()).map { val o = a.getJSONObject(it); Launch(o.getString("k"), o.getLong("t")) }
        }
        note.value = prefs.getString("note", "") ?: ""
    }

    // ---------- nastavenia ----------
    fun update(f: (Settings) -> Settings) {
        settings.value = f(settings.value)
        prefs.edit().putString("settings", settingsJson(settings.value).toString()).apply()
    }

    // ---------- orby ----------
    fun setOrbs(list: List<Orb>) {
        orbs.value = list
        val a = JSONArray()
        list.forEach { a.put(orbJson(it)) }
        prefs.edit().putString("orbs", a.toString()).apply()
    }

    fun addOrb(o: Orb) = setOrbs(orbs.value + o)
    fun saveOrb(o: Orb) = setOrbs(
        if (orbs.value.any { it.id == o.id }) orbs.value.map { if (it.id == o.id) o else it } else orbs.value + o
    )
    fun removeOrb(id: String) = setOrbs(orbs.value.filterNot { it.id == id })
    fun moveOrb(id: String, delta: Int) {
        val l = orbs.value.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        if (i < 0 || l.size < 2) return
        val j = ((i + delta) % l.size + l.size) % l.size
        val o = l.removeAt(i)
        l.add(j, o)
        setOrbs(l)
    }
    fun addToFolder(folderId: String, keys: List<String>) = setOrbs(orbs.value.map {
        if (it.id == folderId) it.copy(apps = (it.apps + keys).distinct()) else it
    })
    fun removeFromFolder(folderId: String, key: String) = setOrbs(orbs.value.map {
        if (it.id == folderId) it.copy(apps = it.apps - key) else it
    })

    /** Aplikácia bola odinštalovaná – odstránime ju z orbov aj priečinkov. */
    fun removePackage(pkg: String) {
        val p = "$pkg/"
        setOrbs(orbs.value.mapNotNull { o ->
            when {
                !o.folder && o.app?.startsWith(p) == true -> null
                o.folder -> o.copy(apps = o.apps.filterNot { it.startsWith(p) })
                else -> o
            }
        })
    }

    // ---------- história spustení ----------
    fun recordLaunch(key: String) {
        val l = (listOf(Launch(key, System.currentTimeMillis())) + history.value).take(60)
        history.value = l
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("k", it.key).put("t", it.at)) }
        prefs.edit().putString("history", a.toString()).apply()
    }

    fun saveNote(t: String) {
        note.value = t
        prefs.edit().putString("note", t).apply()
    }

    // ---------- JSON ----------
    private fun orbJson(o: Orb) = JSONObject()
        .put("id", o.id).put("folder", o.folder).put("name", o.name).put("app", o.app ?: "")
        .put("apps", JSONArray(o.apps)).put("color", o.color).put("style", o.style)

    private fun parseOrb(j: JSONObject): Orb {
        val a = j.optJSONArray("apps") ?: JSONArray()
        return Orb(
            id = j.optString("id").ifBlank { UUID.randomUUID().toString() },
            folder = j.optBoolean("folder"),
            name = j.optString("name"),
            app = j.optString("app").ifBlank { null },
            apps = (0 until a.length()).map { a.getString(it) },
            color = j.optInt("color", -1),
            style = j.optInt("style", -1),
        )
    }

    private fun settingsJson(s: Settings) = JSONObject()
        .put("accent", s.accent).put("core", s.core.name)
        .put("leftPanel", s.leftPanel).put("rightPanel", s.rightPanel)
        .put("topBar", s.topBar).put("topWidget", s.topWidget)
        .put("searchBar", s.searchBar).put("recentBar", s.recentBar)
        .put("rotateOrbs", s.rotateOrbs).put("orbLines", s.orbLines)
        .put("speed", s.speed.toDouble()).put("particles", s.particles.toDouble()).put("orbScale", s.orbScale.toDouble())
        .put("holoIcons", s.holoIcons).put("seconds", s.seconds)
        .put("weather", s.weather).put("city", s.city).put("initialized", s.initialized)
        .put("spread", s.spread.toDouble()).put("panelWidth", s.panelWidth.toDouble()).put("panelAlpha", s.panelAlpha.toDouble())
        .put("lpClock", s.lpClock).put("lpWeather", s.lpWeather).put("lpDevice", s.lpDevice).put("lpEvents", s.lpEvents)
        .put("lpAlarm", s.lpAlarm).put("lpRecent", s.lpRecent)
        .put("rpNote", s.rpNote).put("rpStats", s.rpStats).put("rpLog", s.rpLog)
        .put("topChips", s.topChips).put("ptWeather", s.ptWeather).put("ptBattery", s.ptBattery).put("ptChips", s.ptChips)
        .put("recentCount", s.recentCount).put("searchMic", s.searchMic)

    private fun parseSettings(j: JSONObject): Settings {
        val d = Settings()
        return Settings(
            accent = j.optInt("accent", d.accent),
            core = runCatching { CoreStyle.valueOf(j.optString("core")) }.getOrDefault(d.core),
            leftPanel = j.optBoolean("leftPanel", d.leftPanel),
            rightPanel = j.optBoolean("rightPanel", d.rightPanel),
            topBar = j.optBoolean("topBar", d.topBar),
            topWidget = j.optBoolean("topWidget", d.topWidget),
            searchBar = j.optBoolean("searchBar", j.optBoolean("bottomBar", d.searchBar)),
            recentBar = j.optBoolean("recentBar", j.optBoolean("bottomWidget", d.recentBar)),
            rotateOrbs = j.optBoolean("rotateOrbs", d.rotateOrbs),
            orbLines = j.optBoolean("orbLines", d.orbLines),
            speed = j.optDouble("speed", d.speed.toDouble()).toFloat(),
            particles = j.optDouble("particles", d.particles.toDouble()).toFloat(),
            orbScale = j.optDouble("orbScale", d.orbScale.toDouble()).toFloat(),
            holoIcons = j.optBoolean("holoIcons", d.holoIcons),
            seconds = j.optBoolean("seconds", d.seconds),
            weather = j.optBoolean("weather", d.weather),
            city = j.optString("city", d.city),
            initialized = j.optBoolean("initialized", false),
            spread = j.optDouble("spread", d.spread.toDouble()).toFloat(),
            panelWidth = j.optDouble("panelWidth", d.panelWidth.toDouble()).toFloat(),
            panelAlpha = j.optDouble("panelAlpha", d.panelAlpha.toDouble()).toFloat(),
            lpClock = j.optBoolean("lpClock", d.lpClock),
            lpWeather = j.optBoolean("lpWeather", d.lpWeather),
            lpDevice = j.optBoolean("lpDevice", d.lpDevice),
            lpEvents = j.optInt("lpEvents", d.lpEvents),
            lpAlarm = j.optBoolean("lpAlarm", d.lpAlarm),
            lpRecent = j.optInt("lpRecent", d.lpRecent),
            rpNote = j.optBoolean("rpNote", d.rpNote),
            rpStats = j.optBoolean("rpStats", d.rpStats),
            rpLog = j.optInt("rpLog", d.rpLog),
            topChips = j.optBoolean("topChips", d.topChips),
            ptWeather = j.optBoolean("ptWeather", d.ptWeather),
            ptBattery = j.optBoolean("ptBattery", d.ptBattery),
            ptChips = j.optBoolean("ptChips", d.ptChips),
            recentCount = j.optInt("recentCount", d.recentCount),
            searchMic = j.optBoolean("searchMic", d.searchMic),
        )
    }
}
