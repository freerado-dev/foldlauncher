package sk.orbit.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.orbit.launcher.data.AppInfo
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.Sys
import sk.orbit.launcher.data.norm
import sk.orbit.launcher.data.rememberIcon

/**
 * Zoznam všetkých aplikácií – vysúva sa zdola za prstom.
 * open = 0 (skrytý) … 1 (otvorený).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppDrawer(
    open: Animatable<Float, AnimationVector1D>, heightPx: Float, query: String, onQuery: (String) -> Unit,
    focus: FocusRequester, holo: Boolean,
    onDrag: (Float) -> Unit, onSettle: (Float) -> Unit, onLaunch: (AppInfo) -> Unit, onLong: (AppInfo) -> Unit,
) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    val all by Apps.list.collectAsState()
    val q = norm(query.trim())
    val list = remember(all, q) {
        if (q.isEmpty()) all else all.filter { norm(it.label).contains(q) || it.pkg.contains(q) }
            .sortedBy { if (it.sortKey.startsWith(q)) 0 else 1 }
    }
    val grid = rememberLazyGridState()
    val conn = remember(grid) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // ťahanie hore, kým zoznam nie je úplne otvorený – najprv ho dotiahneme
                if (source == NestedScrollSource.UserInput && available.y < 0 && open.value < 1f) { onDrag(available.y); return Offset(0f, available.y) }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // zoznam je na vrchu a prst ide dole – zatvárame
                if (source == NestedScrollSource.UserInput && available.y > 0) { onDrag(available.y); return Offset(0f, available.y) }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (open.value < 1f) { onSettle(available.y); return available }
                return Velocity.Zero
            }
        }
    }
    val dragState = rememberDraggableState { onDrag(it) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xE6041013), Color(0xF0020809))))
            .glass(acc, 28.dp, 1.1f)
            .statusBarsPadding()
            .nestedScroll(conn),
    ) {
        // úchyt a hlavička – ťahaním sa dá zoznam zavrieť
        Column(
            Modifier.fillMaxWidth().draggable(dragState, Orientation.Vertical, onDragStopped = { onSettle(it) }).padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(acc.copy(alpha = 0.5f)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Aplikácie", 20.sp, H.Text, weight = FontWeight.Light, modifier = Modifier.weight(1f))
                T("${list.size}", 13.sp, H.Dim)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x33103236))
                    .border(1.dp, acc.copy(alpha = 0.3f), RoundedCornerShape(24.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = acc, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) T("Hľadaj aplikáciu…", 14.sp, H.Faint)
                    BasicTextField(
                        query, onQuery, singleLine = true,
                        textStyle = TextStyle(color = H.Text, fontSize = 15.sp),
                        cursorBrush = SolidColor(acc),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            val first = list.firstOrNull()
                            if (first != null) onLaunch(first) else if (query.isNotBlank()) Sys.webSearch(ctx, query)
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (query.isNotEmpty()) Icon(
                    Icons.Filled.Close, "Vymazať", tint = H.Dim,
                    modifier = Modifier.size(32.dp).clip(CircleShape).combinedClickable(onClick = { onQuery("") }).padding(7.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        LazyVerticalGrid(
            GridCells.Adaptive(84.dp), Modifier.fillMaxSize().imePadding(), grid,
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(list, key = { it.key }) { a -> DrawerItem(a, holo, acc, { onLaunch(a) }, { onLong(a) }) }
            if (q.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.padding(16.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x22103236))
                        .combinedClickable(onClick = { Sys.webSearch(ctx, query) }).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Language, null, tint = acc, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    T("Hľadať „$query“ na webe", 13.sp, H.Text)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerItem(a: AppInfo, holo: Boolean, acc: Color, onClick: () -> Unit, onLong: () -> Unit) {
    val ic = rememberIcon(a.key)
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = onClick, onLongClick = onLong).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
            if (ic != null) Image(ic, a.label, Modifier.size(50.dp), colorFilter = if (holo) holoFilter(acc) else null)
        }
        Spacer(Modifier.height(5.dp))
        Text(
            a.label, color = H.Text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
    }
}
