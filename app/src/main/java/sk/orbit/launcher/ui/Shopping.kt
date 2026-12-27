package sk.orbit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.orbit.launcher.data.ShopItem
import sk.orbit.launcher.data.Shopping

/** Okno nákupného zoznamu – ťuknutím sa položka odškrtne, krížikom vymaže. */
@Composable
fun ShoppingWindow(modifier: Modifier, onClose: () -> Unit) {
    val acc = LocalAccent.current
    val all by Shopping.items.collectAsState()
    var text by remember { mutableStateOf("") }
    fun add() { if (text.isNotBlank()) Shopping.add(text); text = "" }
    val left = all.count { !it.done }
    Column(
        modifier
            .background(tint(Color(0xC0030A0C)), RoundedCornerShape(26.dp))
            .glass(acc, 26.dp, 1.2f)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Opustiť", Icons.AutoMirrored.Filled.ArrowBack, onClick = onClose)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                T("Nákup", 22.sp, H.Text, weight = FontWeight.Light)
                T(if (all.isEmpty()) "prázdny" else if (left == 0) "všetko kúpené" else "zostáva $left z ${all.size}", 11.sp, H.Dim)
            }
            if (left < all.size) GlassButton("Kúpené", Icons.Filled.ClearAll, primary = left == 0, onClick = {
                Shopping.removeDone()
                if (left == 0) onClose()
            })
        }
        // pole je hore, aby ho klávesnica nezakryla
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).soft(14.dp, tint(Color(0x33103236)), acc.copy(alpha = 0.3f), inset = true, depth = 3.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (text.isEmpty()) T("Pridať položku", 14.sp, H.Faint)
                BasicTextField(
                    text, { text = it }, singleLine = true, textStyle = TextStyle(color = H.Text, fontSize = 14.sp),
                    cursorBrush = SolidColor(acc), modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (text.isBlank()) defaultKeyboardAction(ImeAction.Done) else add() }),
                )
            }
            Spacer(Modifier.width(8.dp))
            GlassButton("Pridať", Icons.Filled.Add, primary = true, onClick = { add() })
        }
        if (all.isEmpty()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                T("Zoznam je prázdny", 15.sp, H.Dim)
            }
            return@Column
        }
        // kúpené položky klesnú na koniec
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            items(all.sortedBy { it.done }, key = { it.id }) { ShopRow(it, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun ShopRow(item: ShopItem, modifier: Modifier) {
    val acc = LocalAccent.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(18.dp)).clickable { Shopping.toggle(item.id) }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (item.done) acc.copy(alpha = 0.25f) else Color.Transparent)
                .border(1.5.dp, if (item.done) acc else H.Dim, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (item.done) Icon(Icons.Filled.Check, null, tint = acc, modifier = Modifier.size(16.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(
            item.text, Modifier.weight(1f), color = if (item.done) H.Dim else H.Text, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
            textDecoration = if (item.done) TextDecoration.LineThrough else null,
        )
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { Shopping.remove(item.id) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Close, "Vymazať", tint = H.Dim, modifier = Modifier.size(20.dp))
        }
    }
}
