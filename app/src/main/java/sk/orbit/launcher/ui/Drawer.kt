@file:OptIn(ExperimentalFoundationApi::class)

package sk.orbit.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sk.orbit.launcher.data.AppInfo
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.DrawerSort
import sk.orbit.launcher.data.DrawerStyle
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.Store
import sk.orbit.launcher.data.Sys
import sk.orbit.launcher.data.labelOf
import sk.orbit.launcher.data.letterOf
import sk.orbit.launcher.data.norm
import sk.orbit.launcher.data.rememberIcon
import java.text.Collator
import kotlin.math.abs

private class Entry(val app: AppInfo, val label: String, val letter: String)

/**
 * Zoznam všetkých aplikácií – rovnaké zoradenie a správanie ako vo Fold Launcheri:
 * zoznam s písmenami alebo mriežka, abecedný posuvník s vlnou (aj neviditeľný pás vľavo),
 * naposledy použité hore, triedenie abecedne / podľa používania / najnovšie, hľadanie aj na webe.
 * open = 0 (skrytý) … 1 (otvorený).
 */
@Composable
fun AppDrawer(
    open: Animatable<Float, AnimationVector1D>, query: String, onQuery: (String) -> Unit,
    focus: FocusRequester, s: Settings, full: Boolean = true,
    onDrag: (Float) -> Unit, onSettle: (Float) -> Unit, onLaunch: (AppInfo) -> Unit, onLong: (AppInfo) -> Unit, onSettings: () -> Unit,
) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps by Apps.list.collectAsState()
    val usage by Store.usage.collectAsState()
    val history by Store.history.collectAsState()
    val notifs by sk.orbit.launcher.data.Badges.state.collectAsState()
    val usageKey = if (s.drawerSort == DrawerSort.USAGE) usage else null
    val all = remember(apps, s.hidden, s.renames, s.showWork, s.drawerSort, usageKey) {
        val coll = Collator.getInstance()
        val base = apps.filter { it.key !in s.hidden && (s.showWork || !it.work) }
            .map { a -> labelOf(a, s).let { Entry(a, it, letterOf(it)) } }
            .sortedWith(compareBy(coll) { it.label })
        when (s.drawerSort) {
            DrawerSort.ALPHA -> base
            DrawerSort.USAGE -> base.sortedByDescending { usage[it.app.key] ?: 0 }
            DrawerSort.INSTALL -> base.sortedByDescending { it.app.installed }
        }
    }
    val recentApps = remember(apps, history, s.hidden) {
        history.map { it.key }.distinct().mapNotNull { k -> apps.firstOrNull { it.key == k && it.key !in s.hidden } }.take(5)
    }
    val visible = remember(all, query) {
        if (query.isBlank()) all else {
            val q = norm(query.trim())
            all.filter { norm(it.label).contains(q) || it.app.pkg.contains(q) }
                .sortedBy { if (norm(it.label).startsWith(q)) 0 else 1 }
        }
    }
    val letters = remember(visible) { visible.map { it.letter }.distinct() }
    val grid = rememberLazyGridState()

    // zatváranie ťahaním nadol – zoznam ide za prstom
    val pull = remember {
        object : NestedScrollConnection {
            var flinging = false
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0 && open.value < 1f) { onDrag(available.y); return Offset(0f, available.y) }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!flinging && source == NestedScrollSource.UserInput && available.y > 0) { onDrag(available.y); return Offset(0f, available.y) }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (open.value < 1f) { onSettle(available.y); return available }
                flinging = true
                return Velocity.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                flinging = false
                return Velocity.Zero
            }
        }
    }
    val headerDrag = Modifier.pointerInput(Unit) {
        val tracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = { tracker.resetTracking() },
            onVerticalDrag = { ch, d -> ch.consume(); tracker.addPosition(ch.uptimeMillis, ch.position); onDrag(d) },
            onDragEnd = { onSettle(tracker.calculateVelocity().y) },
            onDragCancel = { onSettle(0f) },
        )
    }

    val searchRow: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().then(if (s.drawerSearchBottom) Modifier else headerDrag).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(25.dp)).background(tint(Color(0x33103236)))
                    .border(1.dp, acc.copy(alpha = 0.3f), RoundedCornerShape(25.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = acc, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) T("Hľadať aplikácie alebo na webe", 14.sp, H.Faint)
                    BasicTextField(
                        query, onQuery, singleLine = true,
                        textStyle = TextStyle(color = H.Text, fontSize = 15.sp),
                        cursorBrush = SolidColor(acc),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            val first = visible.firstOrNull()
                            if (first != null) onLaunch(first.app) else if (query.isNotBlank()) Sys.webSearch(ctx, query)
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (query.isNotEmpty()) Icon(
                    Icons.Filled.Close, "Vymazať", tint = H.Dim,
                    modifier = Modifier.size(32.dp).clip(CircleShape).combinedClickable(onClick = { onQuery("") }).padding(7.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Filled.Settings, "Nastavenia", tint = H.Dim,
                modifier = Modifier.size(42.dp).clip(CircleShape).combinedClickable(onClick = onSettings).padding(10.dp))
        }

    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(tint(Color(0xE6041013)), tint(Color(0xF0020809)))))
            .glass(acc, 28.dp, 1.1f)
            .then(if (full) Modifier.statusBarsPadding() else Modifier)
            .then(if (s.drawerSearchBottom) Modifier.imePadding() else Modifier),
    ) {
        Box(Modifier.fillMaxWidth().then(headerDrag).padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(acc.copy(alpha = 0.5f)))
        }
        if (!s.drawerSearchBottom) searchRow()

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = s.drawerStyle == DrawerStyle.LIST
            val showBar = s.alphabet && query.isBlank() && letters.size > 1 && s.drawerSort == DrawerSort.ALPHA
            LazyVerticalGrid(
                columns = if (list) GridCells.Adaptive(320.dp) else GridCells.Adaptive((s.drawerIconSize + 44f).dp),
                state = grid,
                modifier = Modifier.fillMaxSize().then(if (s.drawerSearchBottom) Modifier else Modifier.imePadding()).nestedScroll(pull),
                contentPadding = PaddingValues(start = 8.dp, end = if (showBar) 40.dp else 8.dp, bottom = 24.dp),
            ) {
                if (s.drawerRecent && query.isBlank() && recentApps.isNotEmpty()) {
                    item(key = "recent", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            T("Naposledy", 13.sp, acc, Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp), FontWeight.SemiBold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                recentApps.forEach { a ->
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                            .combinedClickable(onClick = { onLaunch(a) }, onLongClick = { onLong(a) }).padding(vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        AppIcon(a, 46f, s)
                                        Text(labelOf(a, s), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            color = H.Text, modifier = Modifier.padding(horizontal = 2.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                itemsIndexed(visible, key = { _, e -> e.app.key }) { i, e ->
                    val firstOfLetter = query.isBlank() && s.drawerSort == DrawerSort.ALPHA && (i == 0 || visible[i - 1].letter != e.letter)
                    DrawerEntry(e, s, list, if (list && firstOfLetter) e.letter else null, visible.firstOrNull()?.letter, notifs[e.app.pkg],
                        { onLaunch(e.app) }, { onLong(e.app) })
                }
                if (query.isNotBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .combinedClickable(onClick = { Sys.webSearch(ctx, query) }).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Language, null, tint = acc)
                        Spacer(Modifier.width(12.dp))
                        T("Hľadať „$query“ na webe", 14.sp, H.Text)
                    }
                }
                if (!s.drawerSearchBottom) item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.navigationBarsPadding()) }
            }
            if (showBar) {
                var leftActive by remember { mutableIntStateOf(-1) }
                val jump: (String) -> Unit = { l ->
                    val idx = visible.indexOfFirst { it.letter == l }
                    val header = if (s.drawerRecent && recentApps.isNotEmpty()) 1 else 0
                    if (idx >= 0) scope.launch { grid.scrollToItem(idx + header) }
                }
                AlphabetBar(letters, Modifier.align(Alignment.CenterEnd), leftActive, jump)
                // neviditeľný pás na ľavom okraji – ovládanie abecedy ľavou rukou
                LeftScrubStrip(letters, Modifier.align(Alignment.CenterStart)) { i ->
                    leftActive = i
                    if (i >= 0) jump(letters[i])
                }
            }
        }
        if (s.drawerSearchBottom) Box(Modifier.navigationBarsPadding()) { searchRow() }
    }
}

@Composable
fun AppIcon(a: AppInfo, sizeDp: Float, s: Settings) {
    val ic = rememberIcon(a.key)
    val acc = LocalAccent.current
    Box(Modifier.size(sizeDp.dp)) {
        if (ic != null) Image(ic, null, Modifier.fillMaxSize(), colorFilter = if (s.holoIcons) holoFilter(acc) else null)
    }
}

@Composable
private fun DrawerEntry(e: Entry, s: Settings, list: Boolean, letter: String?, firstLetter: String?, n: sk.orbit.launcher.data.NotifInfo?, onClick: () -> Unit, onLong: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val acc = LocalAccent.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val updates by sk.orbit.launcher.data.Updates.state.collectAsState()
    val upd = s.updateMarks && updates.containsKey(e.app.pkg)
    val mod = Modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(
        onClick = onClick,
        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLong() },
    )
    if (list) {
        // medzera medzi skupinami písmen (A, B, C…), okrem úplne prvej
        Row(
            Modifier.padding(top = if (letter != null && letter != firstLetter) 30.dp else 0.dp)
                .then(mod).fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(letter ?: "", Modifier.width(36.dp), textAlign = TextAlign.Center, color = acc, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Box {
                AppIcon(e.app, s.drawerIconSize, s)
                if (s.badges && n != null) BadgeMark(n.count, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
                if (upd) UpdateMark(Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 4.dp)) { sk.orbit.launcher.data.Updates.open(ctx, e.app.pkg) }
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(e.label, color = H.Text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.notifText && n != null && n.line.isNotBlank())
                    Text(n.line, color = H.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        Column(mod.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                AppIcon(e.app, s.drawerIconSize, s)
                if (s.badges && n != null) BadgeMark(n.count, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
                if (upd) UpdateMark(Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 4.dp)) { sk.orbit.launcher.data.Updates.open(ctx, e.app.pkg) }
            }
            Spacer(Modifier.height(4.dp))
            Text(e.label, color = H.Text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp))
        }
    }
}

/** Malá značka aktualizácie pri ikone – ťuknutím sa otvorí aplikácia v obchode. */
@Composable
private fun UpdateMark(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(22.dp).clip(CircleShape).background(Color(0xFF34C759)).border(1.5.dp, Color(0xFF0B1A12), CircleShape)
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.ArrowUpward, "Aktualizovať", tint = Color.White, modifier = Modifier.size(14.dp)) }
}

/** Neviditeľný pás vľavo – posúvanie abecedy ľavou rukou. */
@Composable
private fun LeftScrubStrip(letters: List<String>, modifier: Modifier, onIndex: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val cb by rememberUpdatedState(onIndex)
    Box(
        modifier.fillMaxHeight().width(30.dp).padding(vertical = 8.dp)
            .pointerInput(letters) {
                awaitEachGesture {
                    var cur = -1
                    fun choose(y: Float) {
                        val i = (y / size.height * letters.size).toInt().coerceIn(0, letters.size - 1)
                        if (i != cur) { cur = i; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); cb(i) }
                    }
                    val down = awaitFirstDown()
                    down.consume()
                    choose(down.position.y)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        choose(c.position.y)
                    }
                    cb(-1)
                }
            },
    )
}

/** Abecedný posuvník s „vlnou“ písmen ako v Niagare. */
@Composable
private fun AlphabetBar(letters: List<String>, modifier: Modifier, extActive: Int, onPick: (String) -> Unit) {
    var own by remember { mutableIntStateOf(-1) }
    val active = if (own >= 0) own else extActive
    val haptic = LocalHapticFeedback.current
    val pick by rememberUpdatedState(onPick)
    val accent = LocalAccent.current
    val normal = H.Text.copy(alpha = 0.65f)
    val density = LocalDensity.current
    Box(
        modifier.fillMaxHeight().width(36.dp).padding(vertical = 8.dp)
            .pointerInput(letters) {
                awaitEachGesture {
                    fun choose(y: Float) {
                        val i = (y / size.height * letters.size).toInt().coerceIn(0, letters.size - 1)
                        if (i != own) { own = i; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); pick(letters[i]) }
                    }
                    val down = awaitFirstDown()
                    down.consume()
                    choose(down.position.y)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        choose(c.position.y)
                    }
                    own = -1
                }
            },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val slot = maxHeight / letters.size.coerceAtLeast(1)
            val fs = with(density) { (slot * 0.78f).coerceAtMost(15.dp).toSp() }
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                letters.forEachIndexed { i, l ->
                    val dist = if (active < 0) 99f else abs(i - active).toFloat()
                    val f = if (active < 0) 0f else kotlin.math.exp(-(dist / 6f) * (dist / 6f))
                    Text(
                        l, fontSize = fs, lineHeight = fs, maxLines = 1, fontWeight = if (i == active) FontWeight.Bold else FontWeight.Medium,
                        color = if (i == active) accent else normal, textAlign = TextAlign.Center,
                        modifier = Modifier.height(slot).wrapContentHeight().graphicsLayer {
                            translationX = -f * with(density) { 84.dp.toPx() }
                        },
                    )
                }
            }
            if (active in letters.indices) {
                val bub = 40.dp
                Box(
                    Modifier
                        .offset(x = -(84.dp + bub + 6.dp), y = slot * active + slot / 2 - bub / 2)
                        .size(bub).clip(CircleShape).background(accent.copy(alpha = 0.3f)).border(1.dp, accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(letters[active], color = H.Text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
