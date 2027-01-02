package sk.orbit.launcher.data

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.concurrent.Executors

class AppInfo(
    val key: String,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val work: Boolean,
    val info: LauncherActivityInfo,
    val installed: Long = 0,
) {
    val pkg: String get() = component.packageName
    val sortKey: String = norm(label)
}

private val MARKS = Regex("\\p{Mn}+")
fun norm(t: String): String = MARKS.replace(Normalizer.normalize(t, Normalizer.Form.NFD), "").lowercase()

/** Názov aplikácie s ohľadom na premenovanie. */
fun labelOf(a: AppInfo, s: Settings): String = s.renames[a.key]?.takeIf { it.isNotBlank() } ?: a.label

/** Písmeno pre abecedný posuvník. */
fun letterOf(label: String): String {
    val c = norm(label).firstOrNull()?.uppercaseChar() ?: return "#"
    return if (c.isLetter()) c.toString() else "#"
}

object Apps {
    private lateinit var la: LauncherApps
    private lateinit var um: UserManager
    private lateinit var ctx: Context
    val list = MutableStateFlow<List<AppInfo>>(emptyList())
    val loaded = MutableStateFlow(false)
    private val exec = Executors.newSingleThreadExecutor()
    private val icons = LruCache<String, ImageBitmap>(400)
    private const val ICON_PX = 168

    fun init(context: Context) {
        ctx = context.applicationContext
        la = ctx.getSystemService(LauncherApps::class.java)
        um = ctx.getSystemService(UserManager::class.java)
        la.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
                reload()
                if (packageName != null && user == Process.myUserHandle()) {
                    Handler(Looper.getMainLooper()).post { Store.removePackage(packageName) }
                }
            }
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = reload()
            override fun onPackageChanged(packageName: String?, user: UserHandle?) {
                icons.evictAll(); reload()
            }
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
        }, Handler(Looper.getMainLooper()))
        reload()
    }

    fun key(c: ComponentName, serial: Long) = "${c.flattenToString()}|$serial"

    fun reload() = exec.execute {
        val out = ArrayList<AppInfo>()
        val me = Process.myUserHandle()
        val pm = ctx.packageManager
        val inst = HashMap<String, Long>()
        for (user in um.userProfiles) {
            val serial = um.getSerialNumberForUser(user)
            val acts = runCatching { la.getActivityList(null, user) }.getOrNull() ?: continue
            for (i in acts) {
                if (i.componentName.packageName == ctx.packageName) continue
                val pkg = i.componentName.packageName
                val t = inst.getOrPut(pkg) { runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(0L) }
                out += AppInfo(key(i.componentName, serial), i.label?.toString() ?: pkg,
                    i.componentName, user, user != me, i, t)
            }
        }
        out.sortBy { it.sortKey }
        Handler(Looper.getMainLooper()).post {
            list.value = out
            loaded.value = true
            if (Store.settings.value.presetV < 1) applyPreset(out)
            else if (!Store.settings.value.initialized) createDefaults(out)
        }
    }

    fun find(key: String?): AppInfo? = key?.let { k -> list.value.firstOrNull { it.key == k } }

    fun launch(c: Context, key: String?) {
        val a = find(key)
        if (a == null) {
            Toast.makeText(c, "Aplikácia nie je nainštalovaná", Toast.LENGTH_SHORT).show(); return
        }
        runCatching { la.startMainActivity(a.component, a.user, null, null); Store.recordLaunch(a.key) }
            .onFailure { Toast.makeText(c, "Aplikáciu sa nepodarilo spustiť", Toast.LENGTH_SHORT).show() }
    }

    fun details(c: Context, key: String) {
        val a = find(key) ?: return
        runCatching { la.startAppDetailsActivity(a.component, a.user, null, null) }
    }

    fun uninstall(c: Context, key: String) {
        val a = find(key) ?: return
        runCatching {
            c.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // ---------- skryté aplikácie počasia (Samsung Počasie nemá ikonu v zozname) ----------
    class Extra(val key: String, val label: String, val icon: ImageBitmap?)

    fun hiddenWeatherApps(c: Context): List<Extra> {
        val pm = c.packageManager
        val known = list.value.map { it.component.flattenToString() }.toSet()
        val words = listOf("weather", "počas", "pocas", "daemonapp", "accuweather", "meteo")
        return runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN), android.content.pm.PackageManager.MATCH_ALL) }
            .getOrDefault(emptyList())
            .filter { ri ->
                val ai = ri.activityInfo ?: return@filter false
                val cn = ComponentName(ai.packageName, ai.name).flattenToString()
                if (!ai.exported || cn in known) return@filter false
                val label = ri.loadLabel(pm).toString()
                val hay = (ai.packageName + " " + ai.name + " " + label).lowercase()
                words.any { hay.contains(it) }
            }
            .distinctBy { it.activityInfo.packageName + "/" + it.activityInfo.name }
            .take(20)
            .map { ri ->
                val ai = ri.activityInfo
                val appLabel = runCatching { pm.getApplicationLabel(ai.applicationInfo).toString() }.getOrDefault(ai.packageName)
                val actLabel = ri.loadLabel(pm).toString()
                Extra(
                    ACT + ComponentName(ai.packageName, ai.name).flattenToString(),
                    if (actLabel == appLabel) appLabel else "$appLabel – $actLabel",
                    runCatching { ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                )
            }
    }

    const val ACT = "act:"
    const val VOICE = "voice:"
    const val PKG = "pkg:"
    const val SC = "sc:"
    /** Aplikácie asistentov, ktorých skratky (napr. hlasový režim) ponúkneme pre stred gule. */
    val ASSISTANT_APPS = listOf("com.anthropic.claude", "com.openai.chatgpt", "com.google.android.apps.bard",
        "ai.perplexity.app.android", "com.microsoft.copilot", "ai.x.grok", "com.samsung.android.bixby.agent")
    const val SYS_ASSIST = "sys:assist"
    const val GOOGLE = "com.google.android.googlequicksearchbox"
    /** Predvolené: panel Gemini „Ask Gemini“ (hands-free spúšťanie Google zrušil). */
    const val DEFAULT_CORE = VOICE + "android.intent.action.ASSIST|" + GOOGLE

    /** Hlasoví asistenti – rovnaký zoznam ako vo Fold Launcheri (Gemini, Google, Bixby…). */
    fun voiceTargets(c: Context): List<Extra> {
        val pm = c.packageManager
        val out = LinkedHashMap<String, Extra>()
        // systémový predvolený asistent (ten, ktorý máš nastavený v Androide – Gemini alebo Bixby)
        out[SYS_ASSIST] = Extra(SYS_ASSIST, "Predvolený asistent telefónu (podľa nastavení Androidu)", null)
        // samotné aplikácie asistentov – otvorenie aplikácie funguje vždy
        listOf(
            "com.google.android.apps.bard" to "Gemini – otvoriť aplikáciu",
            "com.samsung.android.bixby.agent" to "Bixby – otvoriť aplikáciu",
            "com.samsung.android.visionintelligence" to "Bixby Vision – otvoriť aplikáciu",
        ).forEach { (pkg, label) ->
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                val key = PKG + pkg
                out[key] = Extra(key, label, runCatching { pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull())
            }
        }
        val gIcon = runCatching { pm.getApplicationIcon(GOOGLE).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        if (gIcon != null) {
            listOf(
                "android.speech.action.VOICE_SEARCH_HANDS_FREE" to "Gemini – hneď počúvať (ako tlačidlo vypnutia)",
                "android.intent.action.VOICE_ASSIST" to "Gemini – hlasový povel",
                Intent.ACTION_VOICE_COMMAND to "Gemini – hlasový príkaz",
                "android.speech.action.WEB_SEARCH" to "Google – hlasové vyhľadávanie",
                Intent.ACTION_ASSIST to "Gemini – panel asistenta",
            ).forEach { (action, label) ->
                val i = Intent(action).setPackage(GOOGLE)
                if (runCatching { pm.queryIntentActivities(i, android.content.pm.PackageManager.MATCH_ALL).isNotEmpty() }.getOrDefault(false)) {
                    val key = VOICE + action + "|" + GOOGLE
                    out[key] = Extra(key, label, gIcon)
                }
            }
        }
        val defAssist = runCatching {
            (android.provider.Settings.Secure.getString(c.contentResolver, "assistant")
                ?: android.provider.Settings.Secure.getString(c.contentResolver, "voice_interaction_service"))
                ?.let { ComponentName.unflattenFromString(it)?.packageName }
        }.getOrNull()
        // všetky aplikácie, ktoré sa správajú ako asistent (aj tie, ktoré nie sú predvolené)
        val assistantPkgs = LinkedHashSet<String>(ASSISTANT_APPS)
        listOf(Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND, "android.intent.action.VOICE_ASSIST").forEach { act ->
            runCatching { pm.queryIntentActivities(Intent(act), android.content.pm.PackageManager.MATCH_ALL) }.getOrDefault(emptyList())
                .forEach { ri -> ri.activityInfo?.packageName?.let { assistantPkgs += it } }
        }
        runCatching { pm.queryIntentServices(Intent("android.service.voice.VoiceInteractionService"), android.content.pm.PackageManager.MATCH_ALL) }
            .getOrDefault(emptyList()).forEach { ri -> ri.serviceInfo?.packageName?.let { assistantPkgs += it } }
        assistantPkgs.remove(c.packageName); assistantPkgs.remove(GOOGLE)
        val actions = listOf(
            Intent.ACTION_VOICE_COMMAND to "hlasový príkaz",
            Intent.ACTION_ASSIST to "asistent",
            "android.speech.action.VOICE_SEARCH_HANDS_FREE" to "hlasové vyhľadávanie",
            "android.intent.action.VOICE_ASSIST" to "hlasový povel",
        )
        for ((action, what) in actions) {
            val list = runCatching { pm.queryIntentActivities(Intent(action), android.content.pm.PackageManager.MATCH_ALL) }.getOrDefault(emptyList())
            for (ri in list) {
                val ai = ri.activityInfo ?: continue
                if (ai.packageName == c.packageName || !ai.exported || ai.packageName == GOOGLE) continue
                val cn = ComponentName(ai.packageName, ai.name)
                val key = VOICE + action + "|" + cn.flattenToString()
                if (out.containsKey(key)) continue
                val appLabel = runCatching { pm.getApplicationLabel(ai.applicationInfo).toString() }.getOrDefault(ai.packageName)
                val note = if (action == Intent.ACTION_ASSIST && ai.packageName != defAssist) " (len ak je predvolený asistent)" else ""
                out[key] = Extra(key, "$appLabel – $what$note", runCatching { ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull())
            }
        }
        // skratky aplikácií asistentov (Claude, ChatGPT, Gemini…) – napr. hlasový režim, nový chat
        val deep = ArrayList<Extra>()
        for (pkg in assistantPkgs) {
            val app = list.value.firstOrNull { it.pkg == pkg && !it.work }
            val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
            val a = object { val label = app?.label ?: pm.getApplicationLabel(appInfo).toString() }
            val icon = runCatching { pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            if (app != null) for (sc in packageShortcuts(pkg, app.user)) {
                val key = SC + pkg + "|" + sc.id
                val label = a.label + " – " + (sc.longLabel?.toString()?.takeIf { it.isNotBlank() } ?: sc.shortLabel?.toString() ?: sc.id)
                out[key] = Extra(key, label,
                    runCatching { la.getShortcutIconDrawable(sc, c.resources.displayMetrics.densityDpi)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() ?: icon)
            }
            // otvoriť chat (samotná aplikácia)
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                val k = PKG + pkg
                if (!out.containsKey(k)) out[k] = Extra(k, a.label + " – otvoriť chat", icon)
            }
            // hlasové akcie, ktoré aplikácia ponúka (hlasový povel / hlasový asistent)
            listOf("android.intent.action.VOICE_ASSIST" to "hlasový povel", Intent.ACTION_VOICE_COMMAND to "hlasový príkaz",
                "android.speech.action.VOICE_SEARCH_HANDS_FREE" to "hneď počúvať").forEach { (act, lbl) ->
                if (Intent(act).setPackage(pkg).resolveActivity(pm) != null) {
                    val k = VOICE + act + "|" + pkg
                    if (!out.containsKey(k)) out[k] = Extra(k, a.label + " – " + lbl, icon)
                }
            }
            // ďalšie obrazovky aplikácie (napr. hlasový režim) – na vyskúšanie
            runCatching {
                pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_ACTIVITIES).activities?.forEach { ai ->
                    if (!ai.exported || ai.permission != null || !ai.enabled) return@forEach
                    val cn = ComponentName(pkg, ai.name)
                    val k = ACT + cn.flattenToString()
                    val short = ai.name.substringAfterLast('.')
                    val lbl = ai.loadLabel(pm).toString().let { if (it.isBlank() || it == a.label) short else "$it ($short)" }
                    if (out.keys.none { it.endsWith(cn.flattenToString()) }) deep += Extra(k, a.label + " › " + lbl, icon)
                }
            }
            // aj priamo „asistent“ danej aplikácie (napr. Claude ako asistent)
            val ai = Intent(Intent.ACTION_ASSIST).setPackage(pkg)
            val key = VOICE + Intent.ACTION_ASSIST + "|" + pkg
            if (ai.resolveActivity(pm) != null && out.keys.none { it.startsWith(VOICE + Intent.ACTION_ASSIST + "|" + pkg) })
                out[key] = Extra(key, a.label + " – asistent" + (if (pkg != defAssist) " (len ak je predvolený asistent)" else ""), icon)
        }
        // obrazovky aplikácií asistentov na koniec zoznamu
        deep.sortedBy { it.label.lowercase() }.forEach { if (!out.containsKey(it.key)) out[it.key] = it }
        return out.values.toList()
    }

    /** Všetky skratky aplikácie (statické aj dynamické), nielen pre hlavnú aktivitu. */
    private fun packageShortcuts(pkg: String, user: UserHandle): List<android.content.pm.ShortcutInfo> = runCatching {
        if (!la.hasShortcutHostPermission()) return emptyList()
        val q = LauncherApps.ShortcutQuery().setPackage(pkg)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        (la.getShortcuts(q, user) ?: emptyList()).filter { it.isEnabled }.distinctBy { it.id }.sortedBy { it.rank }
    }.getOrDefault(emptyList())

    fun labelForKey(c: Context, key: String): String? {
        if (key == SYS_ASSIST || key.startsWith(PKG) || key.startsWith(SC)) return voiceTargets(c).firstOrNull { it.key == key }?.label
        if (key.startsWith(VOICE)) return voiceTargets(c).firstOrNull { it.key == key }?.label
            ?: key.substringAfter("|").substringBefore('/').let { p ->
                runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull()
            }
        if (key.startsWith(ACT)) {
            val cn = ComponentName.unflattenFromString(key.removePrefix(ACT)) ?: return null
            return runCatching { c.packageManager.getActivityInfo(cn, 0).loadLabel(c.packageManager).toString() }.getOrNull()
        }
        return find(key)?.label
    }

    /** Spustí bežnú aplikáciu aj skrytú aktivitu („act:balík/trieda“). */
    fun launchKey(c: Context, key: String): Boolean {
        if (key == SYS_ASSIST) {
            // asistent nastavený v Androide (Gemini / Bixby…) – spúšťame priamo jeho, bez okna „Dokončiť akciu použitím“
            val pm = c.packageManager
            val cr = c.contentResolver
            val pkg = listOf("assistant", "voice_interaction_service").firstNotNullOfOrNull { k ->
                runCatching { android.provider.Settings.Secure.getString(cr, k) }.getOrNull()
                    ?.takeIf { it.isNotBlank() }?.substringBefore('/')
            } ?: GOOGLE
            for (a in listOf(Intent.ACTION_ASSIST, "android.intent.action.VOICE_ASSIST", Intent.ACTION_VOICE_COMMAND)) {
                val i = Intent(a).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (i.resolveActivity(pm) == null) continue
                if (runCatching { c.startActivity(i) }.isSuccess) return true
            }
            val launch = pm.getLaunchIntentForPackage(if (pkg == GOOGLE) "com.google.android.apps.bard" else pkg)
                ?: pm.getLaunchIntentForPackage(pkg)
            return launch != null && runCatching { c.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        if (key.startsWith(SC)) {
            val pkg = key.removePrefix(SC).substringBefore("|")
            val id = key.substringAfter("|")
            val a = list.value.firstOrNull { it.pkg == pkg && !it.work } ?: return false
            return runCatching { la.startShortcut(pkg, id, null, null, a.user) }.isSuccess
        }
        if (key.startsWith(PKG)) {
            val i = c.packageManager.getLaunchIntentForPackage(key.removePrefix(PKG)) ?: return false
            return runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        if (key.startsWith(VOICE)) {
            val action = key.removePrefix(VOICE).substringBefore("|")
            val target = key.substringAfter("|")
            val i = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val cn = if (target.contains('/')) ComponentName.unflattenFromString(target) else null
            if (cn != null) i.component = cn else i.setPackage(target)
            if (i.resolveActivity(c.packageManager) == null) return false
            return runCatching { c.startActivity(i) }.isSuccess
        }
        if (key.startsWith(ACT)) {
            val cn = ComponentName.unflattenFromString(key.removePrefix(ACT)) ?: return false
            return runCatching { c.startActivity(Intent(Intent.ACTION_MAIN).setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        if (find(key) == null) return false
        launch(c, key)
        return true
    }

    // ---------- skratky aplikácií (po podržaní) ----------
    fun shortcuts(a: AppInfo): List<android.content.pm.ShortcutInfo> = runCatching {
        if (!la.hasShortcutHostPermission()) return emptyList()
        val q = LauncherApps.ShortcutQuery().setPackage(a.pkg).setActivity(a.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        (la.getShortcuts(q, a.user) ?: emptyList()).filter { it.isEnabled }.sortedBy { it.rank }.take(6)
    }.getOrDefault(emptyList())

    fun startShortcut(c: Context, sc: android.content.pm.ShortcutInfo) {
        runCatching { la.startShortcut(sc.`package`, sc.id, null, null, sc.userHandle) }
            .onFailure { Toast.makeText(c, "Skratka nie je dostupná", Toast.LENGTH_SHORT).show() }
    }

    suspend fun shortcutIcon(c: Context, sc: android.content.pm.ShortcutInfo): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching { la.getShortcutIconDrawable(sc, c.resources.displayMetrics.densityDpi)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    }

    fun cachedIcon(key: String?): ImageBitmap? = key?.let { icons.get(it) }

    suspend fun icon(key: String?): ImageBitmap? {
        if (key == null) return null
        icons.get(key)?.let { return it }
        val a = find(key) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val d = a.info.getBadgedIcon(0)
                d.toBitmap(ICON_PX, ICON_PX).asImageBitmap()
            }.getOrNull()?.also { icons.put(key, it) }
        }
    }

    /**
     * Rozloženie podľa videa z Fold Launchera: 5 priečinkov a 4 aplikácie, v rovnakom poradí.
     * Aplikácie sa hľadajú podľa názvu (presná zhoda, potom začiatok, potom časť názvu).
     */
    private fun applyPreset(all: List<AppInfo>) {
        val pool = all.filter { !it.work }
        val used = HashSet<String>()
        val missing = ArrayList<String>()
        fun find(name: String): String? {
            val n = norm(name)
            val free = pool.filter { it.key !in used }
            val a = free.firstOrNull { norm(it.label) == n }
                ?: free.firstOrNull { norm(it.label).startsWith(n) }
                ?: free.firstOrNull { norm(it.label).contains(n) }
            if (a == null) missing += name else used += a.key
            return a?.key
        }
        fun folder(name: String, vararg apps: String) = Orb(folder = true, name = name, apps = apps.mapNotNull { find(it) })
        val orbs = listOf(
            folder("Ai grafika", "Notebook", "ChatGPT", "Gemini", "Claude", "Lumo", "Flow", "Edits", "Canva", "Kreatívne štúdio",
                "Comet", "Copilot", "DistroKid", "Discord"),
            folder("Smart home", "Home", "Xiaomi Home", "Yeelight", "SmartThings", "Meross", "HomeByMe", "Find", "Feiyu ON",
                "FeiyuCam", "DJI Fly"),
            folder("Práca", "FoldMail", "Poznámky z Keepu", "Kalendár", "Files", "Fold Files", "Proton Mail", "Dokumenty", "Excel",
                "Word", "Tabuľky", "Prekladač", "DeepL", "All Document Reader"),
            folder("Financie", "MetaTrader 4", "MetaTrader 5", "XM", "Trading 212", "Revolut", "N26", "Proton Pass", "Peňaženka",
                "Binance", "Bitwarden", "Coinomi", "Wise", "Wallet", "Skrill"),
            folder("Socky", "Instagram", "Facebook", "Messenger", "Viber", "WhatsApp", "Správy"),
        ) + listOf("Galéria", "Fotoaparát", "Brave", "Telefón").mapNotNull { n -> find(n)?.let { Orb(app = it) } }
        Store.setOrbs(orbs)
        Store.update { it.copy(presetV = 1, initialized = true) }
        val msg = if (missing.isEmpty()) "Orby nastavené podľa Fold Launchera"
        else "Orby nastavené. Nenašli sa: " + missing.joinToString(", ")
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }

    /** Prvé spustenie: pár orbov s bežnými aplikáciami a priečinkami. */
    private fun createDefaults(all: List<AppInfo>) {
        if (Store.orbs.value.isNotEmpty()) { Store.update { it.copy(initialized = true) }; return }
        fun pick(vararg pkgs: String): String? = pkgs.firstNotNullOfOrNull { p -> all.firstOrNull { it.pkg == p && !it.work }?.key }
        fun many(vararg pkgs: String): List<String> = pkgs.mapNotNull { p -> all.firstOrNull { it.pkg == p && !it.work }?.key }
        val orbs = ArrayList<Orb>()
        fun app(k: String?) { if (k != null) orbs += Orb(app = k) }
        fun folder(name: String, keys: List<String>) { if (keys.isNotEmpty()) orbs += Orb(folder = true, name = name, apps = keys) }
        app(pick("com.samsung.android.dialer", "com.google.android.dialer"))
        app(pick("com.samsung.android.messaging", "com.google.android.apps.messaging"))
        folder("Komunikácia", many("com.whatsapp", "org.telegram.messenger", "com.facebook.orca", "com.instagram.android",
            "com.viber.voip", "com.google.android.gm", "com.samsung.android.email.provider", "com.discord"))
        app(pick("com.sec.android.app.camera", "com.google.android.GoogleCamera"))
        app(pick("com.android.chrome", "com.sec.android.app.sbrowser"))
        folder("Médiá", many("com.google.android.youtube", "com.spotify.music", "com.netflix.mediaclient",
            "com.sec.android.gallery3d", "com.google.android.apps.photos", "com.google.android.apps.youtube.music"))
        app(pick("com.sec.android.gallery3d", "com.google.android.apps.photos"))
        folder("Google", many("com.google.android.apps.maps", "com.google.android.apps.docs", "com.google.android.calendar",
            "com.android.vending", "com.google.android.keep", "com.google.android.googlequicksearchbox"))
        folder("Nástroje", many("com.sec.android.app.popupcalculator", "com.sec.android.app.clockpackage", "com.sec.android.app.myfiles",
            "com.samsung.android.app.notes", "com.samsung.android.calendar", "com.samsung.android.weather"))
        app(pick("com.android.settings"))
        if (orbs.isEmpty()) all.take(8).forEach { orbs += Orb(app = it.key) }
        Store.setOrbs(orbs)
        Store.update { it.copy(initialized = true) }
    }
}

/** Ikona aplikácie načítaná na pozadí (z vyrovnávacej pamäte hneď). */
@Composable
fun rememberIcon(key: String?): ImageBitmap? {
    val v by produceState(Apps.cachedIcon(key), key) { value = Apps.icon(key) }
    return v
}

/** Systémové akcie. */
object Sys {
    @SuppressLint("WrongConstant")
    fun expandNotifications(ctx: Context) {
        if (Lock.notifications()) return
        runCatching {
            val sb = ctx.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
        }
    }

    /** Predvolený digitálny asistent systému (Gemini / Google / Bixby – podľa nastavenia telefónu). */
    fun voice(ctx: Context) {
        val google = "com.google.android.googlequicksearchbox"
        val tries = listOf(
            Intent("android.intent.action.VOICE_ASSIST"),
            Intent(Intent.ACTION_ASSIST),
            Intent(Intent.ACTION_VOICE_COMMAND),
            Intent("android.speech.action.VOICE_SEARCH_HANDS_FREE").setPackage(google),
            Intent("android.speech.action.WEB_SEARCH").setPackage(google),
        )
        if (!launchFirst(ctx, tries)) Toast.makeText(ctx, "Hlasový asistent nie je dostupný", Toast.LENGTH_SHORT).show()
    }

    /** Google hlasové vyhľadávanie (pôvodné správanie). */
    fun googleVoice(ctx: Context) {
        val google = "com.google.android.googlequicksearchbox"
        val tries = listOf(
            Intent("android.speech.action.VOICE_SEARCH_HANDS_FREE").setPackage(google),
            Intent("android.speech.action.WEB_SEARCH").setPackage(google),
            Intent(Intent.ACTION_VOICE_COMMAND),
        )
        if (!launchFirst(ctx, tries)) voice(ctx)
    }

    /** Dvojité ťuknutie na stred gule: podľa nastavenia asistent, Google hlas alebo zvolená aplikácia. */
    const val NONE = "none"
    const val HOME = "home"

    /** Spustí akciu stredu gule podľa kľúča: nič, návrat orbov, alebo asistent/aplikácia. */
    fun run(ctx: Context, key: String) {
        when (key) {
            NONE -> Unit
            HOME -> sk.orbit.launcher.ui.SphereBus.goHome()
            else -> launchCore(ctx, key)
        }
    }

    /** Dvojité ťuknutie na stred gule. */
    fun core(ctx: Context) = run(ctx, Store.settings.value.coreAction)

    /** Mikrofón v lište – vždy asistent: zvolený pre stred gule, inak predvolený. */
    fun mic(ctx: Context) {
        val st = Store.settings.value
        val k = listOf(st.coreAction, st.coreTap).firstOrNull { it != NONE && it != HOME } ?: ""
        launchCore(ctx, k)
    }

    private fun launchCore(ctx: Context, key: String) {
        val a = key.let { if (it.isBlank() || it == "assist" || it == "google") Apps.DEFAULT_CORE else it }
        if (Apps.launchKey(ctx, a)) return
        // zvolený spôsob nefunguje (napr. po aktualizácii Gemini/Bixby) – skúsime ďalšie a dáme vedieť
        val fallbacks = listOf(Apps.SYS_ASSIST, Apps.DEFAULT_CORE, Apps.PKG + "com.google.android.apps.bard", Apps.PKG + "com.samsung.android.bixby.agent")
        for (f in fallbacks) if (f != a && Apps.launchKey(ctx, f)) {
            Toast.makeText(ctx, "Zvolený asistent sa nedal spustiť – otvorený náhradný. Zmeň ho v Nastavenia → Gestá.", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(ctx, "Asistenta sa nepodarilo spustiť – vyber iný v Nastavenia → Gestá", Toast.LENGTH_LONG).show()
    }

    /** Spustí prvý intent, ktorý v telefóne niečo naozaj otvorí. */
    private fun launchFirst(ctx: Context, tries: List<Intent>): Boolean {
        val pm = ctx.packageManager
        for (i in tries) {
            val ok = i.resolveActivity(pm) != null || i.`package` != null
            if (!ok) continue
            if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return true
        }
        return false
    }

    fun webSearch(ctx: Context, q: String) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    fun openAlarms(ctx: Context) {
        runCatching { ctx.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Ťuknutie na hodiny: zvolená aplikácia, inak budíky (aplikácia Hodiny). */
    fun openClock(ctx: Context) {
        val k = Store.settings.value.clockApp
        if (k.isNotBlank() && Apps.launchKey(ctx, k)) return
        openAlarms(ctx)
    }

    /** Ťuknutie na počasie: zvolená aplikácia, inak Samsung Počasie / iná aplikácia počasia, inak web. */
    fun openWeather(ctx: Context) {
        val k = Store.settings.value.weatherApp
        if (k.isNotBlank() && Apps.launchKey(ctx, k)) return
        val pm = ctx.packageManager
        for (pkg in listOf("com.sec.android.daemonapp", "com.samsung.android.weather", "com.google.android.apps.weather")) {
            val i = pm.getLaunchIntentForPackage(pkg)
            if (i != null && runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
        // skrytá aktivita Samsung Počasia (nemá ikonu v zozname aplikácií)
        val found = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN), android.content.pm.PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList()).firstOrNull { ri ->
            val ai = ri.activityInfo
            ai != null && ai.exported && (ai.packageName.contains("daemonapp") || ai.packageName.contains("weather", true))
        }
        if (found != null && runCatching {
                ctx.startActivity(Intent(Intent.ACTION_MAIN).setClassName(found.activityInfo.packageName, found.activityInfo.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess) return
        webSearch(ctx, "počasie")
    }

    /** Otvorí budík – aplikáciu, ktorá ho nastavila (ak je známa), inak zoznam budíkov. */
    fun openAlarm(ctx: Context, pi: android.app.PendingIntent?) {
        if (pi != null) {
            val ok = runCatching {
                val opts = if (android.os.Build.VERSION.SDK_INT >= 34)
                    android.app.ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
                pi.send(ctx, 0, null, null, null, null, opts)
            }.isSuccess
            if (ok) return
        }
        openAlarms(ctx)
    }

    fun openBattery(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
