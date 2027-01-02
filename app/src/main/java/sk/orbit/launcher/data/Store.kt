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

/** Vzhľad launchera. */
enum class LookTheme(val label: String) { HOLO("Hologram"), FLAT_LIGHT("Plochá svetlá"), FLAT_DARK("Plochá tmavá") }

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
    /** vzhľad; lastFlat = plochá téma, na ktorú sa vráti rýchle prepnutie z Hologramu */
    val theme: LookTheme = LookTheme.FLAT_DARK,
    val lastFlat: LookTheme = LookTheme.FLAT_DARK,
    /** farba pozadia plochej témy (ARGB), 0 = predvolená podľa témy */
    val flatBg: Int = 0,
    val flatShade: Float = 0f,
    val flatDepth: Float = 1f,
    /** orby v kruhu namiesto 3D gule (len plochá téma) */
    val flatRing: Boolean = false,
    val flatGrooves: Boolean = true,
    val homeRing: Float = 0f,
    /** vystúpený rám okolo widgetov iných aplikácií (len plochá téma) */
    val flatWidgets: Boolean = true,
    val accent: Int = 0,
    /** vlastná farba témy (ARGB), použije sa keď accent == CUSTOM_ACCENT */
    val customAccent: Int = 0xFF4FF0E6.toInt(),
    /** sila osvetlenia farbou na ploche (0 = žiadne, 1 = pôvodné, 3 = silné) */
    val glow: Float = 1f,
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
    /** obmedzenie snímok animácií: 0 = podľa displeja, 60, 30 */
    val fpsCap: Int = 0,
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
    // mriežka pri zmene veľkosti panelov
    val presetV: Int = 0,
    val spinFolderIcons: Boolean = true,
    val doubleTapLock: Boolean = true,
    val pullDownNotif: Boolean = true,
    val coreAction: String = "",
    /** jedno ťuknutie na stred gule: "none", "home" alebo asistent/aplikácia */
    val coreTap: String = "none",
    /** gesto späť na ploche vráti orby do východzej polohy */
    val backHome: Boolean = true,
    val lineStrength: Float = 1f,
    val homePoseOn: Boolean = false,
    val homePose: List<Float> = emptyList(),
    val clockApp: String = "",
    val weatherApp: String = "",
    val badges: Boolean = true,
    val notifText: Boolean = true,
    val notifTextOrb: Boolean = true,
    val headphoneOrb: Boolean = true,
    val notifOrb: Boolean = true,
    val shopOrb: Boolean = true,
    /** Ručne presunuté orby: id → bod na čiare gule (x, y, z). */
    val orbPos: Map<String, List<Float>> = emptyMap(),
    val snapGrid: Boolean = true,
    val gridStep: Float = 16f,
    // zoznam aplikácií (ako vo Fold Launcheri)
    val drawerStyle: DrawerStyle = DrawerStyle.LIST,
    val drawerSort: DrawerSort = DrawerSort.ALPHA,
    val alphabet: Boolean = true,
    val autoKeyboard: Boolean = true,
    val drawerSearchBottom: Boolean = true,
    val drawerIconSize: Float = 40f,
    val drawerRecent: Boolean = true,
    val showWork: Boolean = true,
    val hidden: Set<String> = emptySet(),
    val renames: Map<String, String> = emptyMap(),
    val initialized: Boolean = false,
)

data class Launch(val key: String, val at: Long)

enum class DrawerStyle(val label: String) { LIST("Zoznam"), GRID("Mriežka") }
enum class DrawerSort(val label: String) { ALPHA("Abecedne"), USAGE("Najpoužívanejšie"), INSTALL("Najnovšie") }

/**
 * Rozloženie pre jeden displej a orientáciu (vonkajší/vnútorný × na výšku/na šírku).
 * Rozmery v dp, 0 = automaticky.
 */
data class Layout(
    val spread: Float = 1.3f,
    val leftW: Float = 0f, val leftH: Float = 0f,
    val rightW: Float = 0f, val rightH: Float = 0f,
    val topW: Float = 0f, val topH: Float = 0f,
    val barsW: Float = 0f,
    val topX: Float = 0f, val barsX: Float = 0f,
    // posun stredu gule orbov
    val orbX: Float = 0f, val orbY: Float = 0f,
)

/** Kľúče profilov rozloženia. */
object Profiles {
    fun key(inner: Boolean, landscape: Boolean) = (if (inner) "in" else "out") + (if (landscape) "L" else "P")
    fun label(key: String) = (if (key.startsWith("in")) "Vnútorný displej" else "Vonkajší displej") +
        (if (key.endsWith("L")) " · na šírku" else " · na výšku")
}

object Store {
    val settings = MutableStateFlow(Settings())
    val orbs = MutableStateFlow<List<Orb>>(emptyList())
    val history = MutableStateFlow<List<Launch>>(emptyList())
    val note = MutableStateFlow("")
    val layouts = MutableStateFlow<Map<String, Layout>>(emptyMap())
    val usage = MutableStateFlow<Map<String, Int>>(emptyMap())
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
        runCatching {
            val o = JSONObject(prefs.getString("layouts", "{}") ?: "{}")
            layouts.value = o.keys().asSequence().associateWith { k ->
                val j = o.getJSONObject(k)
                fun f(n: String, d: Float) = j.optDouble(n, d.toDouble()).toFloat()
                Layout(f("spread", 1.3f), f("leftW", 0f), f("leftH", 0f), f("rightW", 0f), f("rightH", 0f), f("topW", 0f), f("topH", 0f), f("barsW", 0f), f("topX", 0f), f("barsX", 0f), f("orbX", 0f), f("orbY", 0f))
            }
        }
        runCatching {
            val o = JSONObject(prefs.getString("usage", "{}") ?: "{}")
            usage.value = o.keys().asSequence().associateWith { o.getInt(it) }
        }
    }

    // ---------- záloha ----------
    /** Celé nastavenie launchera (orby, priečinky, rozloženie, poznámka, história) ako JSON. */
    fun exportJson(): String {
        val o = JSONObject().put("app", "OrbitLauncher").put("version", 1).put("time", System.currentTimeMillis())
        val data = JSONObject()
        prefs.all.forEach { (k, v) -> if (v is String) data.put(k, v) }
        o.put("data", data)
        return o.toString(2)
    }

    /** Obnoví zálohu – vráti false, ak súbor nie je záloha Orbit Launchera. */
    fun importJson(ctx: Context, text: String): Boolean = runCatching {
        // ochrana: príliš veľký alebo poškodený súbor nesmie zmazať súčasné nastavenia
        if (text.length > 8_000_000) return false
        val o = JSONObject(text)
        if (o.optString("app") != "OrbitLauncher") return false
        val data = o.getJSONObject("data")
        val incoming = LinkedHashMap<String, String>()
        data.keys().forEach { k ->
            val v = data.get(k)
            if (k.length > 200 || v !is String) return false
            incoming[k] = v
        }
        // hlavné časti musia byť platný JSON, inak zálohu odmietneme ešte pred zmenou
        incoming["settings"]?.let { JSONObject(it) }
        val old = prefs.all.filterValues { it is String }.mapValues { it.value as String }
        fun write(m: Map<String, String>) { val e = prefs.edit().clear(); m.forEach { (k, v) -> e.putString(k, v) }; e.commit() }
        write(incoming)
        val ok = runCatching { init(ctx) }.isSuccess
        if (!ok) { write(old); runCatching { init(ctx) }; return false }
        true
    }.getOrDefault(false)

    // ---------- nastavenia ----------
    fun update(f: (Settings) -> Settings) {
        settings.value = f(settings.value)
        prefs.edit().putString("settings", settingsJson(settings.value).toString()).apply()
    }

    // ---------- rozloženie podľa displeja ----------
    fun layout(key: String): Layout = layouts.value[key] ?: Layout(spread = settings.value.spread)

    fun editLayout(key: String, f: (Layout) -> Layout) {
        layouts.value = layouts.value + (key to f(layout(key)))
        val o = JSONObject()
        layouts.value.forEach { (k, l) ->
            o.put(k, JSONObject().put("spread", l.spread.toDouble()).put("leftW", l.leftW.toDouble()).put("leftH", l.leftH.toDouble())
                .put("rightW", l.rightW.toDouble()).put("rightH", l.rightH.toDouble()).put("topW", l.topW.toDouble())
                .put("topH", l.topH.toDouble()).put("barsW", l.barsW.toDouble())
                .put("topX", l.topX.toDouble()).put("barsX", l.barsX.toDouble())
                .put("orbX", l.orbX.toDouble()).put("orbY", l.orbY.toDouble()))
        }
        prefs.edit().putString("layouts", o.toString()).apply()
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
        usage.value = usage.value + (key to ((usage.value[key] ?: 0) + 1))
        val u = JSONObject()
        usage.value.forEach { (k, v) -> u.put(k, v) }
        prefs.edit().putString("usage", u.toString()).apply()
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
        .put("theme", s.theme.name).put("lastFlat", s.lastFlat.name).put("flatBg", s.flatBg).put("flatShade", s.flatShade.toDouble())
        .put("flatDepth", s.flatDepth.toDouble()).put("flatRing", s.flatRing).put("flatGrooves", s.flatGrooves).put("homeRing", s.homeRing.toDouble()).put("flatWidgets", s.flatWidgets)
        .put("accent", s.accent).put("customAccent", s.customAccent).put("glow", s.glow.toDouble()).put("core", s.core.name)
        .put("leftPanel", s.leftPanel).put("rightPanel", s.rightPanel)
        .put("topBar", s.topBar).put("topWidget", s.topWidget)
        .put("searchBar", s.searchBar).put("recentBar", s.recentBar)
        .put("rotateOrbs", s.rotateOrbs).put("orbLines", s.orbLines)
        .put("speed", s.speed.toDouble()).put("fpsCap", s.fpsCap).put("particles", s.particles.toDouble()).put("orbScale", s.orbScale.toDouble())
        .put("holoIcons", s.holoIcons).put("seconds", s.seconds)
        .put("weather", s.weather).put("city", s.city).put("initialized", s.initialized)
        .put("spread", s.spread.toDouble()).put("panelWidth", s.panelWidth.toDouble()).put("panelAlpha", s.panelAlpha.toDouble())
        .put("lpClock", s.lpClock).put("lpWeather", s.lpWeather).put("lpDevice", s.lpDevice).put("lpEvents", s.lpEvents)
        .put("lpAlarm", s.lpAlarm).put("lpRecent", s.lpRecent)
        .put("rpNote", s.rpNote).put("rpStats", s.rpStats).put("rpLog", s.rpLog)
        .put("topChips", s.topChips).put("ptWeather", s.ptWeather).put("ptBattery", s.ptBattery).put("ptChips", s.ptChips)
        .put("recentCount", s.recentCount).put("searchMic", s.searchMic)
        .put("presetV", s.presetV).put("spinFolderIcons", s.spinFolderIcons).put("doubleTapLock", s.doubleTapLock).put("pullDownNotif", s.pullDownNotif).put("coreAction", s.coreAction).put("coreTap", s.coreTap).put("backHome", s.backHome).put("lineStrength", s.lineStrength.toDouble())
        .put("homePoseOn", s.homePoseOn).put("homePose", JSONArray(s.homePose.map { it.toDouble() })).put("clockApp", s.clockApp).put("weatherApp", s.weatherApp).put("badges", s.badges).put("notifText", s.notifText).put("notifTextOrb", s.notifTextOrb).put("headphoneOrb", s.headphoneOrb).put("notifOrb", s.notifOrb).put("shopOrb", s.shopOrb)
        .put("orbPos", JSONObject().also { o -> s.orbPos.forEach { (k, v) -> o.put(k, JSONArray(v.map { it.toDouble() })) } }).put("snapGrid", s.snapGrid).put("gridStep", s.gridStep.toDouble())
        .put("drawerStyle", s.drawerStyle.name).put("drawerSort", s.drawerSort.name).put("alphabet", s.alphabet)
        .put("autoKeyboard", s.autoKeyboard).put("drawerSearchBottom", s.drawerSearchBottom).put("drawerIconSize", s.drawerIconSize.toDouble()).put("drawerRecent", s.drawerRecent)
        .put("showWork", s.showWork).put("hidden", JSONArray(s.hidden.toList()))
        .put("renames", JSONObject().also { o -> s.renames.forEach { (k, v) -> o.put(k, v) } })

    private fun parseSettings(j: JSONObject): Settings {
        val d = Settings()
        return Settings(
            theme = runCatching { LookTheme.valueOf(j.optString("theme")) }.getOrDefault(d.theme),
            lastFlat = runCatching { LookTheme.valueOf(j.optString("lastFlat")) }.getOrDefault(d.lastFlat),
            flatBg = j.optInt("flatBg", 0),
            flatShade = j.optDouble("flatShade", 0.0).toFloat(),
            flatDepth = j.optDouble("flatDepth", 1.0).toFloat(),
            flatRing = j.optBoolean("flatRing", d.flatRing),
            flatGrooves = j.optBoolean("flatGrooves", d.flatGrooves),
            flatWidgets = j.optBoolean("flatWidgets", d.flatWidgets),
            homeRing = j.optDouble("homeRing", 0.0).toFloat(),
            accent = j.optInt("accent", d.accent),
            customAccent = j.optInt("customAccent", d.customAccent),
            glow = j.optDouble("glow", d.glow.toDouble()).toFloat(),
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
            fpsCap = j.optInt("fpsCap", d.fpsCap).let { if (it == 60 || it == 30) it else 0 },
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
            presetV = j.optInt("presetV", 0),
            spinFolderIcons = j.optBoolean("spinFolderIcons", true),
            doubleTapLock = j.optBoolean("doubleTapLock", true),
            pullDownNotif = j.optBoolean("pullDownNotif", true),
            coreAction = j.optString("coreAction", "").let { if (it == "assist" || it == "google") "" else it },
            coreTap = j.optString("coreTap", d.coreTap),
            backHome = j.optBoolean("backHome", d.backHome),
            lineStrength = j.optDouble("lineStrength", 1.0).toFloat(),
            homePoseOn = j.optBoolean("homePoseOn", false),
            homePose = j.optJSONArray("homePose")?.let { a -> (0 until a.length()).map { a.getDouble(it).toFloat() } } ?: emptyList(),
            clockApp = j.optString("clockApp", ""),
            weatherApp = j.optString("weatherApp", ""),
            badges = j.optBoolean("badges", d.badges),
            notifText = j.optBoolean("notifText", d.notifText),
            notifTextOrb = j.optBoolean("notifTextOrb", j.optBoolean("notifText", d.notifTextOrb)),
            headphoneOrb = j.optBoolean("headphoneOrb", d.headphoneOrb),
            notifOrb = j.optBoolean("notifOrb", d.notifOrb),
            shopOrb = j.optBoolean("shopOrb", d.shopOrb),
            orbPos = j.optJSONObject("orbPos")?.let { o ->
                o.keys().asSequence().mapNotNull { k -> o.optJSONArray(k)?.takeIf { it.length() == 3 }?.let { a -> k to (0..2).map { a.getDouble(it).toFloat() } } }.toMap()
            } ?: emptyMap(),
            snapGrid = j.optBoolean("snapGrid", d.snapGrid),
            gridStep = j.optDouble("gridStep", d.gridStep.toDouble()).toFloat(),
            drawerStyle = runCatching { DrawerStyle.valueOf(j.optString("drawerStyle")) }.getOrDefault(d.drawerStyle),
            drawerSort = runCatching { DrawerSort.valueOf(j.optString("drawerSort")) }.getOrDefault(d.drawerSort),
            alphabet = j.optBoolean("alphabet", d.alphabet),
            autoKeyboard = j.optBoolean("autoKeyboard", d.autoKeyboard),
            drawerSearchBottom = j.optBoolean("drawerSearchBottom", d.drawerSearchBottom),
            drawerIconSize = j.optDouble("drawerIconSize", d.drawerIconSize.toDouble()).toFloat(),
            drawerRecent = j.optBoolean("drawerRecent", d.drawerRecent),
            showWork = j.optBoolean("showWork", d.showWork),
            hidden = j.optJSONArray("hidden")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
            renames = j.optJSONObject("renames")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } } ?: emptyMap(),
        )
    }
}
