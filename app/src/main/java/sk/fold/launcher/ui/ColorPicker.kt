package sk.fold.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/**
 * Farebná paleta: štvorec sýtosť × jas a pás odtieňa, oboje s krúžkom, ktorý sa posúva prstom.
 * Výsledná farba sa ukazuje v náhľade aj ako HEX.
 */
@Composable
fun ColorPickerDialog(title: String, initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val hsv0 = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv0[0]) }
    var sat by remember { mutableFloatStateOf(hsv0[1]) }
    var value by remember { mutableFloatStateOf(hsv0[2]) }
    val color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
    val pure = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                // štvorec: vodorovne sýtosť, zvisle jas
                Box(
                    Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                fun set(p: Offset) {
                                    sat = (p.x / size.width).coerceIn(0f, 1f)
                                    value = 1f - (p.y / size.height).coerceIn(0f, 1f)
                                }
                                val d = awaitFirstDown(); d.consume(); set(d.position)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == d.id } ?: break
                                    if (!c.pressed) break
                                    c.consume(); set(c.position)
                                }
                            }
                        },
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        val c = Offset(sat * size.width, (1f - value) * size.height)
                        drawCircle(Color.Black.copy(alpha = 0.35f), 13.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                        drawCircle(Color.White, 11.dp.toPx(), c, style = Stroke(3.dp.toPx()))
                        drawCircle(color, 8.dp.toPx(), c)
                    }
                }
                Spacer(Modifier.height(16.dp))
                // pás odtieňa
                Box(
                    Modifier.fillMaxWidth().height(30.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                fun set(p: Offset) { hue = (p.x / size.width).coerceIn(0f, 1f) * 360f }
                                val d = awaitFirstDown(); d.consume(); set(d.position)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == d.id } ?: break
                                    if (!c.pressed) break
                                    c.consume(); set(c.position)
                                }
                            }
                        },
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        val hues = (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }
                        val r = size.height / 2f
                        drawRoundRect(Brush.horizontalGradient(hues), cornerRadius = CornerRadius(r, r))
                        val c = Offset((hue / 360f) * size.width, r)
                        drawCircle(Color.Black.copy(alpha = 0.35f), r + 2.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                        drawCircle(Color.White, r, c, style = Stroke(3.dp.toPx()))
                        drawCircle(pure, r - 3.dp.toPx(), c)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(color)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text("#%06X".format(color.toArgb() and 0xFFFFFF), fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.titleMedium)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text("Použiť") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zrušiť") } },
    )
}

/** Farba ako Long (0xFFRRGGBB) pre nastavenia. */
fun Color.toLongArgb(): Long = 0xFF000000L or (toArgb().toLong() and 0xFFFFFF)
