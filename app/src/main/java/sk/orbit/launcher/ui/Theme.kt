package sk.orbit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Farby – tmavé pozadie, tyrkysové žiarenie, jemné sklo. */
/** Aktuálna farba témy – podľa nej sa prefarbuje sklo, pozadia aj texty. */
val themeTintState = androidx.compose.runtime.mutableStateOf(Color(0xFF4FF0E6))
private val tintCache = HashMap<Long, Color>()
private var tintFor: Color = Color.Unspecified

/** Prefarbí pôvodnú tyrkysovú farbu na odtieň aktuálnej farby témy (zachová jas a priehľadnosť). */
fun tint(c: Color): Color {
    // plochá téma: okná majú farbu pozadia, jemné výplne sú len o trochu tmavšie
    flatState.value?.let { p -> return if (c.alpha >= 0.6f) p.base else p.dark.copy(alpha = c.alpha * 1.6f) }
    val a = themeTintState.value
    if (a != tintFor) { tintCache.clear(); tintFor = a }
    val key = c.value.toLong()
    return tintCache.getOrPut(key) {
        val ah = FloatArray(3); android.graphics.Color.colorToHSV(a.toArgbI(), ah)
        val ch = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgbI(), ch)
        ch[0] = ah[0]
        ch[1] = (ch[1] * (ah[1] / 0.67f)).coerceIn(0f, 1f)
        Color(android.graphics.Color.HSVToColor((c.alpha * 255).toInt(), ch))
    }
}
private fun Color.toArgbI(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

/** Farby – tmavé pozadie, žiarenie vo farbe témy, jemné sklo. */
object H {
    val Bg get() = flatState.value?.base ?: tint(Color(0xFF02080B))
    val Bg2 get() = flatState.value?.base ?: tint(Color(0xFF051519))
    val Text get() = flatState.value?.text ?: tint(Color(0xFFDDF6F3))
    val Dim get() = flatState.value?.dim ?: tint(Color(0xB0A9D6D2))
    val Faint get() = flatState.value?.faint ?: tint(Color(0x667FB8B3))
    val Orange get() = flatState.value?.orange ?: Color(0xFFFFB061)
    val Purple get() = flatState.value?.purple ?: Color(0xFFB98CFF)
    val Red get() = flatState.value?.red ?: Color(0xFFFF6B7A)
    /** Najjasnejší detail – biela, na svetlej plochej téme tmavá. */
    val Hi get() = flatState.value?.text ?: Color.White
    /** Stmavenie plochy za dialógom. */
    val Scrim get() = flatState.value?.base?.copy(alpha = 0.82f) ?: Color(0x99000000)
}

val Accents = listOf(
    Color(0xFF4FF0E6), Color(0xFF55C8FF), Color(0xFFB98CFF), Color(0xFFFFB061),
    Color(0xFF7DFF9A), Color(0xFFFF6B7A), Color(0xFFFFE27A),
)
val AccentNames = listOf("Tyrkys", "Modrá", "Fialová", "Oranžová", "Zelená", "Červená", "Žltá")

const val CUSTOM_ACCENT = 100
fun themeAccent(s: sk.orbit.launcher.data.Settings): Color =
    if (s.accent == CUSTOM_ACCENT) Color(s.customAccent) else Accents.getOrElse(s.accent) { Accents[0] }

val LocalAccent = compositionLocalOf { Accents[0] }

fun accentOf(i: Int, global: Color): Color = if (i in Accents.indices) Accents[i] else global

/** Sklenený panel – priehľadná výplň, odlesk a žiariaca hrana. */
fun Modifier.glass(accent: Color, radius: Dp = 22.dp, strength: Float = 1f, inset: Boolean = false): Modifier {
    val p = flatState.value ?: return holoGlass(accent, radius, strength)
    return (if (inset) this.well(p, radius) else this.raised(p, radius)).clip(RoundedCornerShape(radius))
}

private fun Modifier.holoGlass(accent: Color, radius: Dp, strength: Float): Modifier =
    this.clip(RoundedCornerShape(radius)).drawWithContent {
        val r = radius.toPx()
        drawRect(
            Brush.verticalGradient(
                listOf(tint(Color(0xFF0E2E33)).copy(alpha = 0.46f * strength), tint(Color(0xFF061719)).copy(alpha = 0.34f * strength), tint(Color(0xFF0A2428)).copy(alpha = 0.40f * strength))
            )
        )
        drawContent()
        drawRect(
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.07f * strength),
                0.35f to Color.Transparent,
                1f to accent.copy(alpha = 0.05f * strength),
                start = Offset.Zero, end = Offset(size.width, size.height),
            )
        )
        val sw = 1.dp.toPx()
        drawRoundRect(
            Brush.linearGradient(
                listOf(accent.copy(alpha = 0.42f * strength), accent.copy(alpha = 0.06f), Color.White.copy(alpha = 0.10f), accent.copy(alpha = 0.30f * strength)),
                start = Offset.Zero, end = Offset(size.width, size.height),
            ),
            topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw),
            cornerRadius = CornerRadius(r - sw / 2), style = Stroke(sw),
        )
    }

/** Jednoriadkový text. */
@Composable
fun T(
    text: String, size: TextUnit = 13.sp, color: Color = H.Text, modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal, lines: Int = 1, spacing: TextUnit = TextUnit.Unspecified,
) {
    Text(
        text, modifier, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontSize = size, fontWeight = weight, letterSpacing = spacing, lineHeight = size * 1.25f),
    )
}

/** Malý „čip“ ako v hornej lište. */
@Composable
fun Chip(text: String, icon: ImageVector? = null, dot: Color? = null, onClick: (() -> Unit)? = null) {
    val acc = LocalAccent.current
    Row(
        Modifier
            .soft(50.dp, tint(Color(0x33103236)), acc.copy(alpha = 0.18f), inset = true)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
        }
        if (icon != null) {
            Icon(icon, null, tint = acc.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
        }
        T(text, 11.sp, H.Dim)
    }
}

/** Tlačidlo na skle. */
@Composable
fun GlassButton(text: String, icon: ImageVector? = null, primary: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val acc = LocalAccent.current
    Row(
        modifier
            .soft(14.dp, if (primary) acc.copy(alpha = 0.22f) else tint(Color(0x33103236)), acc.copy(alpha = if (primary) 0.6f else 0.22f),
                flatFill = if (primary) lerp(H.Bg, acc, 0.16f) else null)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = acc, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        T(text, 13.sp, if (primary) H.Text else H.Dim, weight = FontWeight.Medium)
    }
}

/** Monochromatický „hologram“ z ikony aplikácie. */
fun holoFilter(c: Color): ColorFilter {
    val r = c.red; val g = c.green; val b = c.blue
    // jas pixelu -> odtieň farby, alfa zostáva
    val m = floatArrayOf(
        0.30f * r * 1.5f, 0.59f * r * 1.5f, 0.11f * r * 1.5f, 0f, 18f * r,
        0.30f * g * 1.5f, 0.59f * g * 1.5f, 0.11f * g * 1.5f, 0f, 18f * g,
        0.30f * b * 1.5f, 0.59f * b * 1.5f, 0.11f * b * 1.5f, 0f, 18f * b,
        0f, 0f, 0f, 0.92f, 0f,
    )
    return ColorFilter.colorMatrix(ColorMatrix(m))
}

/** Klik bez efektu vlnenia. */
@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier =
    this.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

/** Červený odznak s počtom notifikácií (ako vo Fold Launcheri). */
@Composable
fun BadgeMark(count: Int, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    if (count <= 0) return
    Box(
        modifier.height(size).widthIn(min = size).clip(RoundedCornerShape(50)).background(flatState.value?.base ?: Color.White).padding(1.5.dp)
            .clip(RoundedCornerShape(50)).background(Color(0xFFFF3B30)).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 99) "99+" else "$count", color = Color.White, fontSize = (size.value * 0.55f).sp, fontWeight = FontWeight.Bold,
            maxLines = 1, style = TextStyle(lineHeight = (size.value * 0.6f).sp))
    }
}
