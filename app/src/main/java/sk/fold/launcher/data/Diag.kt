package sk.fold.launcher.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnostika „klávesnica na ploche“: kruhový záznam posledných udalostí launchera.
 * Keď sa klávesnica objaví bez otvoreného zoznamu aplikácií alebo panela, zostaví sa správa,
 * ktorú môže používateľ poslať (napr. do Claude).
 */
object Diag {
    private const val MAX = 80
    private val events = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private var lastShown = 0L

    /** Hotová správa na zobrazenie v okne (null = nič). */
    val report = MutableStateFlow<String?>(null)

    @Synchronized
    fun log(what: String) {
        events.addLast("${fmt.format(Date())}  $what")
        while (events.size > MAX) events.removeFirst()
    }

    fun enabled(ctx: Context) = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean("diag_ime", true)
    fun setEnabled(ctx: Context, on: Boolean) =
        ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean("diag_ime", on).apply()

    /** Zavolá sa v okamihu, keď sa na ploche objavila klávesnica. */
    @Synchronized
    fun imeOnHome(a: Activity, state: String) {
        log("!!! KLÁVESNICA NA PLOCHE ($state)")
        // Diagnostické okno je vypnuté (príčina nájdená a opravená); poistka klávesnicu len skryje.
        return
        val now = SystemClock.uptimeMillis()
        if (now - lastShown < 15_000) return // nezahlcovať opakovanými oknami
        lastShown = now
        val focus = runCatching {
            val v = a.currentFocus
            if (v == null) "žiadne" else "${v.javaClass.name} id=${v.id} onCheckIsTextEditor=${v.onCheckIsTextEditor()}"
        }.getOrDefault("?")
        val ime = runCatching { Settings.Secure.getString(a.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) }.getOrNull()
        val ver = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" } }.getOrDefault("?")
        val sb = StringBuilder()
        sb.appendLine("Fold Launcher – diagnostika: klávesnica sa objavila na ploche")
        sb.appendLine("Čas: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        sb.appendLine("Launcher: $ver · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("Klávesnica: $ime")
        sb.appendLine("Stav: $state")
        sb.appendLine("Zameraný view: $focus")
        sb.appendLine("Okno má zameranie: ${a.hasWindowFocus()}")
        sb.appendLine()
        sb.appendLine("Posledné udalosti (najnovšie dole):")
        events.forEach { sb.appendLine(it) }
        report.value = sb.toString()
    }

    /** Pošle text do aplikácie Claude, inak ponúkne výber aplikácie. */
    fun send(ctx: Context, text: String) {
        val base = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            .putExtra(Intent.EXTRA_SUBJECT, "Fold Launcher – diagnostika klávesnice")
        val direct = Intent(base).setPackage("com.anthropic.claude").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(direct) }.isSuccess) return
        runCatching { ctx.startActivity(Intent.createChooser(base, "Poslať diagnostiku").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
