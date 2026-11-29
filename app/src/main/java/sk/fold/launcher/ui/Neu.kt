package sk.fold.launcher.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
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
    /** Tmavé prevedenie (Aesthetic Dark) – nastavuje FoldTheme podľa témy. */
    @Volatile var dark = false
    val Bg get() = if (dark) Color(0xFF2A2D33) else Color(0xFFE0E5EC)
    val Light get() = if (dark) Color(0xFF383C44) else Color(0xFFFFFFFF)
    val Dark get() = if (dark) Color(0xFF16181C) else Color(0xFFA3B1C6)
    val Text get() = if (dark) Color(0xFFE6E8EC) else Color(0xFF2E3238)
    val TextSoft get() = if (dark) Color(0xFFA9AFB8) else Color(0xFF5F6670)
    val Icon get() = if (dark) Color(0xFFB8BEC7) else Color(0xFF6B6F76)
    val Accent = Color(0xFF8BC34A)
}

val Settings.neu: Boolean get() = launcherTheme == LauncherTheme.NEU || launcherTheme == LauncherTheme.NEU_DARK
val Settings.neuDark: Boolean get() = launcherTheme == LauncherTheme.NEU_DARK

/**
 * Vystúpený box: svetlo vľavo hore, tieň vpravo dole, výplň v farbe pozadia.
 * [inset] necháva okolo boxu miesto pre tiene, [pad] je vnútorné odsadenie obsahu.
 */
fun Modifier.neuBox(radius: Dp = 22.dp, inset: Dp = 7.dp, pad: Dp = 0.dp, circle: Boolean = false, depth: Dp = 6.dp): Modifier =
    this.padding(inset).drawBehind {
        val r = if (circle) size.minDimension / 2f else radius.toPx()
        val d = depth.toPx()
        val blur = d * 2.2f
        drawIntoCanvas { c ->
            val p = Paint().asFrameworkPaint().apply {
                isAntiAlias = true
                color = Neu.Bg.toArgb()
            }
            val nc = c.nativeCanvas
            p.setShadowLayer(blur, d, d, Neu.Dark.copy(alpha = if (Neu.dark) 1f else 0.9f).toArgb())
            nc.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
            p.setShadowLayer(blur, -d, -d, Neu.Light.toArgb())
            nc.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
            p.clearShadowLayer()
            nc.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
        }
    }.clip(if (circle) RoundedCornerShape(50) else RoundedCornerShape(radius)).padding(pad)
