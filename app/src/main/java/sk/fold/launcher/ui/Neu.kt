package sk.fold.launcher.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sk.fold.launcher.data.LauncherTheme
import sk.fold.launcher.data.Settings

/** Téma „Neumorfizmus“ – bledé jednoliate pozadie a vystúpené mäkké boxy s tieňom a svetlom. */
object Neu {
    /** Základná farba pozadia – nastavuje FoldTheme podľa témy alebo vlastnej voľby. */
    @Volatile var base = Color(0xFFE0E5EC)
    /** false = predvolená farba „A“ – presne pôvodné farby a tiene tém Aesthetic White / Dark. */
    @Volatile var custom = false
    val dark get() = base.luminance() < 0.4f
    val Bg get() = base
    // pri vlastnej farbe sa svetlo a tieň odvodzujú zo základnej farby, aby boxy vyzerali mäkko pri každom odtieni
    val Light get() = when {
        !custom -> if (dark) Color(0xFF383C44) else Color(0xFFFFFFFF)
        dark -> lerp(base, Color.White, 0.09f)
        else -> lerp(base, Color.White, 0.75f)
    }
    val Dark get() = when {
        !custom -> if (dark) Color(0xFF16181C) else Color(0xFFA3B1C6)
        dark -> lerp(base, Color.Black, 0.5f)
        else -> lerp(base, Color(0xFF1C2A40), 0.42f)
    }
    val Text get() = if (dark) Color(0xFFE6E8EC) else Color(0xFF2E3238)
    val TextSoft get() = if (dark) Color(0xFFA9AFB8) else Color(0xFF5F6670)
    val Icon get() = if (dark) Color(0xFFB8BEC7) else Color(0xFF6B6F76)
    val Accent = Color(0xFF3F8CFF)

    val DEFAULT_WHITE = Color(0xFFE0E5EC)
    val DEFAULT_DARK = Color(0xFF2A2D33)

    /** Základná farba pre nastavenia: vlastná farba (alebo predvolená podľa témy) posunutá jasom. */
    fun baseFor(s: Settings): Color {
        val c = if (s.neuBgColor != 0L) Color(s.neuBgColor)
        else if (s.launcherTheme == LauncherTheme.NEU_DARK) DEFAULT_DARK else DEFAULT_WHITE
        val k = s.neuShade.coerceIn(-1f, 1f)
        return if (k >= 0f) lerp(c, Color.White, k * 0.85f) else lerp(c, Color.Black, -k * 0.85f)
    }
}

val Settings.neu: Boolean get() = launcherTheme == LauncherTheme.NEU || launcherTheme == LauncherTheme.NEU_DARK
/** Či je pozadie Aesthetic témy tmavé (podľa skutočnej farby, nie len názvu témy). */
val Settings.neuDark: Boolean get() = neu && Neu.baseFor(this).luminance() < 0.4f

/**
 * Vystúpený box: svetlo vľavo hore, tieň vpravo dole, výplň v farbe pozadia.
 * [inset] necháva okolo boxu miesto pre tiene, [pad] je vnútorné odsadenie obsahu.
 */
fun Modifier.neuBox(radius: Dp = 22.dp, inset: Dp = 7.dp, pad: Dp = 0.dp, circle: Boolean = false, depth: Dp = 6.dp): Modifier =
    this.padding(inset).drawBehind {
        val r = if (circle) size.minDimension / 2f else radius.toPx()
        val d = depth.toPx()
        val blur = d * 2.2f
        val w = size.width
        val h = size.height
        drawIntoCanvas { c ->
            val p = Paint().asFrameworkPaint().apply {
                isAntiAlias = true
                color = Neu.Bg.toArgb()
            }
            val nc = c.nativeCanvas
            if (!Neu.custom) {
                // predvolené „A“: pôvodný vzhľad – svetlo vľavo hore, tieň vpravo dole
                p.setShadowLayer(blur, d, d, Neu.Dark.copy(alpha = if (Neu.dark) 1f else 0.9f).toArgb())
                nc.drawRoundRect(0f, 0f, w, h, r, r, p)
                p.setShadowLayer(blur, -d, -d, Neu.Light.toArgb())
                nc.drawRoundRect(0f, 0f, w, h, r, r, p)
                p.clearShadowLayer()
                nc.drawRoundRect(0f, 0f, w, h, r, r, p)
                return@drawIntoCanvas
            }
            // 1) jemný tieň dookola – aby bol box vystúpený zo všetkých strán aj na veľmi svetlom pozadí
            p.setShadowLayer(d * 1.6f, 0f, d * 0.3f, Neu.Dark.copy(alpha = if (Neu.dark) 0.7f else 0.45f).toArgb())
            nc.drawRoundRect(0f, 0f, w, h, r, r, p)
            // 2) hlavný tieň vpravo dole
            p.setShadowLayer(blur, d, d, Neu.Dark.copy(alpha = if (Neu.dark) 1f else 0.8f).toArgb())
            nc.drawRoundRect(0f, 0f, w, h, r, r, p)
            // 3) svetlo vľavo hore
            p.setShadowLayer(blur, -d, -d, Neu.Light.toArgb())
            nc.drawRoundRect(0f, 0f, w, h, r, r, p)
            p.clearShadowLayer()
            nc.drawRoundRect(0f, 0f, w, h, r, r, p)
            // 4) tenká hrana: svetlá vľavo hore, tmavšia vpravo dole – obrys je vidieť pri každej farbe
            val sw = 1.2f * density
            val edge = android.graphics.LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    Neu.Light.copy(alpha = 0.9f).toArgb(),
                    Neu.Bg.toArgb(),
                    Neu.Dark.copy(alpha = if (Neu.dark) 0.9f else 0.55f).toArgb(),
                ),
                floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP,
            )
            val ep = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = sw
                shader = edge
            }
            nc.drawRoundRect(sw / 2, sw / 2, w - sw / 2, h - sw / 2, r, r, ep)
        }
    }.clip(if (circle) RoundedCornerShape(50) else RoundedCornerShape(radius)).padding(pad)
