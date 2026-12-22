package sk.orbit.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.orbit.launcher.data.Agenda
import sk.orbit.launcher.data.Apps
import sk.orbit.launcher.data.Battery
import sk.orbit.launcher.data.CalEvent
import sk.orbit.launcher.data.DeviceStats
import sk.orbit.launcher.data.Launch
import sk.orbit.launcher.data.Orb
import sk.orbit.launcher.data.Settings
import sk.orbit.launcher.data.Store
import sk.orbit.launcher.data.Sys
import sk.orbit.launcher.data.WeatherNow
import sk.orbit.launcher.data.rememberIcon
import sk.orbit.launcher.data.skyOf
import sk.orbit.launcher.data.skyText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val SK = Locale.forLanguageTag("sk")
private val HM = DateTimeFormatter.ofPattern("HH:mm")
private val HMS = DateTimeFormatter.ofPattern("HH:mm:ss")
private val DATE = DateTimeFormatter.ofPattern("EEEE d. MMMM", SK)
private val SHORT = DateTimeFormatter.ofPattern("EEE d. M. yyyy", SK)

fun fmt(ms: Long, f: DateTimeFormatter): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(f)
fun cap(s: String) = s.replaceFirstChar { it.uppercase() }

/** Všetky údaje pre panely na jednom mieste. */
class PanelData(
    private val nowState: androidx.compose.runtime.State<Long>, val battery: Battery, val stats: DeviceStats, val weather: WeatherNow?,
    val events: List<CalEvent>, val history: List<Launch>, val orbs: List<Orb>, val appCount: Int,
) {
    /** Čítané až v paneloch – každú sekundu sa prekreslia len hodiny, nie celá plocha. */
    val now: Long get() = nowState.value
}

// ======================= DROBNÉ PRVKY =======================

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = T(text, 13.sp, H.Text.copy(alpha = 0.85f), modifier, FontWeight.Medium)

@Composable
fun WeatherView(w: WeatherNow?, time: FloatState, size: Dp, showText: Boolean = true) {
    val acc = LocalAccent.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(size)) {
            drawWeatherGlyph(skyOf(w?.code ?: 3), w?.isDay ?: true, time.floatValue, acc)
        }
        if (showText) Column(Modifier.padding(start = 6.dp)) {
            T(if (w != null) "${w.temp}°" else "–°", (size.value * 0.36f).sp, H.Text, weight = FontWeight.Light)
            if (w != null) T(listOf(skyText(w.code), w.place).filter { it.isNotBlank() }.joinToString(" · "), 10.sp, H.Dim)
        }
    }
}

@Composable
fun BatteryRing(b: Battery, dim: Dp, stroke: Dp = 3.dp) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    Box(Modifier.size(dim).clip(CircleShape).clickable { Sys.openBattery(ctx) }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val col = if (b.level <= 15 && !b.charging) H.Red else acc
            drawCircle(col.copy(alpha = 0.15f), size.minDimension / 2 - sw, style = Stroke(sw))
            drawArc(col, -90f, 360f * b.level / 100f, false, Offset(sw, sw), Size(size.width - sw * 2, size.height - sw * 2), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("${b.level}", (dim.value * 0.32f).sp, H.Text, weight = FontWeight.Light)
            if (dim >= 50.dp) T(if (b.charging) "nabíja" else "batéria", 8.sp, H.Dim)
        }
    }
}

@Composable
fun Bar(frac: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = 0.15f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(frac.coerceIn(0f, 1f)).clip(RoundedCornerShape(2.dp)).background(color))
    }
}

@Composable
fun InfoCard(icon: androidx.compose.ui.graphics.vector.ImageVector, lead: String, title: String, sub: String, hot: Boolean, onClick: () -> Unit) {
    val acc = LocalAccent.current
    val col = if (hot) H.Orange else acc
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .soft(14.dp, if (hot) H.Orange.copy(alpha = 0.10f) else tint(Color(0x22103236)), col.copy(alpha = if (hot) 0.5f else 0.14f), inset = true, depth = 3.dp)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = col, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        T(lead, 12.sp, if (hot) H.Orange else H.Dim, Modifier.width(60.dp), FontWeight.Medium)
        Column(Modifier.weight(1f)) {
            T(title, 12.sp, H.Text, weight = FontWeight.Medium, lines = 2)
            if (sub.isNotBlank()) T(sub, 10.sp, if (hot) H.Orange.copy(alpha = 0.8f) else H.Dim)
        }
    }
}

private fun eventLead(e: CalEvent): String =
    if (e.day == LocalDate.now() && !e.allDay) fmt(e.begin, HM) else Agenda.relative(e.day)

private fun eventSub(e: CalEvent, now: Long): String = when {
    e.allDay -> "celý deň"
    e.begin > now && e.begin - now < 6 * 3600_000L -> {
        val m = (e.begin - now) / 60000
        if (m < 60) "o $m min" else "o ${m / 60} h ${m % 60} min"
    }
    e.begin <= now -> "práve prebieha"
    else -> if (e.day == LocalDate.now()) "dnes" else fmt(e.begin, HM)
}

@Composable
fun EventsBlock(d: PanelData, max: Int, onAskCalendar: () -> Unit) {
    val ctx = LocalContext.current
    if (!Agenda.hasPermission(ctx)) {
        InfoCard(Icons.Filled.CalendarMonth, "", "Zobraziť udalosti z kalendára", "ťukni a povoľ prístup", false, onAskCalendar)
        return
    }
    val list = d.events.take(max)
    if (list.isEmpty()) {
        InfoCard(Icons.Filled.CalendarMonth, "", "Žiadne udalosti", "nasledujúcich 30 dní", false) { Agenda.openApp(ctx) }
    }
    list.forEachIndexed { i, e ->
        val hot = i == 0 && !e.allDay && e.begin - d.now < 3 * 3600_000L
        InfoCard(Icons.Filled.Event, eventLead(e), e.title, eventSub(e, d.now), hot) { Agenda.open(ctx, e) }
    }
}

@Composable
fun AlarmBlock(d: PanelData) {
    val ctx = LocalContext.current
    val a = d.stats.alarm ?: return
    val inMin = (a - d.now) / 60000
    val sub = if (inMin < 60) "o $inMin min" else "o ${inMin / 60} h ${inMin % 60} min"
    InfoCard(Icons.Filled.Alarm, fmt(a, HM), "Budík" + (d.stats.alarmApp?.let { " · $it" } ?: ""), sub, inMin < 60) { Sys.openAlarm(ctx, d.stats.alarmIntent) }
}

/** Časová os naposledy spustených aplikácií (ako „Rutiny“ vo videu). */
@Composable
fun Timeline(d: PanelData, max: Int) {
    val acc = LocalAccent.current
    val apps by Apps.list.collectAsState()
    val items = d.history.distinctBy { it.key }.take(max)
    if (items.isEmpty()) { T("Zatiaľ nič – spusti aplikáciu z orbu", 11.sp, H.Faint); return }
    Column {
        items.forEach { l ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(14.dp)) {
                    drawCircle(acc.copy(alpha = 0.25f), size.minDimension / 2)
                    drawCircle(acc, size.minDimension / 2, style = Stroke(1.dp.toPx()))
                    drawCircle(acc, size.minDimension / 6)
                }
                Spacer(Modifier.width(10.dp))
                T(fmt(l.at, HM), 11.sp, H.Dim, Modifier.width(40.dp))
                T(apps.firstOrNull { it.key == l.key }?.label ?: "—", 12.sp, H.Text, Modifier.weight(1f))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(7.dp).clip(CircleShape).background(H.Hi)) }
            Spacer(Modifier.width(10.dp))
            T("teraz  ${fmt(d.now, HM)}", 11.sp, H.Text, weight = FontWeight.Medium)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.height(1.dp).weight(1f).background(Brush.horizontalGradient(listOf(acc.copy(alpha = 0.6f), Color.Transparent))))
        }
    }
}

// ======================= NA ŠÍRKU =======================

@Composable
fun TopBar(s: Settings, d: PanelData, time: FloatState, onSettings: () -> Unit, onHold: () -> Unit) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().height(44.dp).holdFor(onHold, { Sys.expandNotifications(ctx) }).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(22.dp)) { drawLogo(time.floatValue, acc) }
        Spacer(Modifier.width(10.dp))
        T("ORBIT", 15.sp, H.Text, weight = FontWeight.Medium, spacing = 3.sp)
        Spacer(Modifier.width(18.dp))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (s.topChips) {
            Chip("Batéria ${d.battery.level} %", if (d.battery.charging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd) { Sys.openBattery(ctx) }
            Chip(d.stats.net, Icons.Filled.Wifi, dot = if (d.stats.net == "Offline") H.Red else acc)
            d.weather?.let { Chip("${it.temp} °C  ${skyText(it.code)}", dot = H.Orange) { Sys.openWeather(ctx) } }
            d.stats.alarm?.let { Chip("Budík ${fmt(it, HM)}" + (d.stats.alarmApp?.let { a -> " · $a" } ?: ""), Icons.Filled.Alarm) { Sys.openAlarm(ctx, d.stats.alarmIntent) } }
            Chip("${d.orbs.size} orbov", dot = acc)
            Chip("${d.appCount} aplikácií", Icons.Filled.Apps)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onSettings), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Settings, "Nastavenia", tint = H.Dim, modifier = Modifier.size(18.dp))
        }
        // hodiny v lište len vtedy, keď ich neukazuje ľavý panel „Dnes“
        if (!(s.leftPanel && s.lpClock)) Spacer(Modifier.width(10.dp))
        if (!(s.leftPanel && s.lpClock)) Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable { Sys.openClock(ctx) }.padding(horizontal = 4.dp), horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.Bottom) {
                T(fmt(d.now, HM), 20.sp, H.Text, weight = FontWeight.Light)
                if (s.seconds) T(fmt(d.now, DateTimeFormatter.ofPattern("ss")), 11.sp, H.Dim, Modifier.padding(start = 2.dp, bottom = 2.dp))
            }
            T(fmt(d.now, SHORT), 9.sp, H.Dim)
        }
    }
}

@Composable
fun LeftPanel(s: Settings, d: PanelData, time: FloatState, modifier: Modifier, onAskCalendar: () -> Unit, onHold: () -> Unit) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    val scroll = rememberScrollState()
    Column(modifier.holdFor(onHold, { Sys.expandNotifications(ctx) }, { scroll.value == 0 }).glass(acc, strength = s.panelAlpha).verticalScroll(scroll).padding(16.dp)) {
        SectionTitle("Dnes")
        Spacer(Modifier.height(4.dp))
        if (s.lpClock || (s.weather && s.lpWeather)) Row(verticalAlignment = Alignment.CenterVertically) {
            if (s.lpClock) Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { Sys.openClock(ctx) }) {
                T(fmt(d.now, HM), 50.sp, H.Text, weight = FontWeight.ExtraLight)
                T(cap(fmt(d.now, DATE)), 11.sp, H.Dim)
            } else Spacer(Modifier.weight(1f))
            if (s.weather && s.lpWeather) Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { Sys.openWeather(ctx) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                WeatherView(d.weather, time, 46.dp, showText = false)
                T(d.weather?.let { "${it.temp} °C" } ?: "–", 12.sp, H.Text)
            }
        }
        if (s.lpDevice) Spacer(Modifier.height(14.dp))
        if (s.lpDevice) Row(verticalAlignment = Alignment.CenterVertically) {
            BatteryRing(d.battery, 58.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("${"%.0f".format(d.stats.storageFreeGb)} GB voľných", 13.sp, H.Text)
                T("úložisko", 9.sp, H.Dim)
                Spacer(Modifier.height(3.dp))
                Bar(1f - d.stats.storageFreeGb / d.stats.storageTotalGb, acc)
                Spacer(Modifier.height(7.dp))
                Row {
                    T("RAM", 9.sp, H.Dim, Modifier.weight(1f))
                    T("${"%.1f".format(d.stats.ramFreeGb)} / ${"%.0f".format(d.stats.ramTotalGb)} GB", 9.sp, H.Dim)
                }
                Spacer(Modifier.height(3.dp))
                Bar(1f - d.stats.ramFreeGb / d.stats.ramTotalGb, H.Purple)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (s.lpEvents > 0) EventsBlock(d, s.lpEvents, onAskCalendar)
        if (s.lpAlarm) AlarmBlock(d)
        if (s.lpRecent > 0) {
            Spacer(Modifier.height(14.dp))
            SectionTitle("Naposledy")
            Spacer(Modifier.height(6.dp))
            Timeline(d, s.lpRecent)
        }
    }
}

@Composable
fun RightPanel(s: Settings, d: PanelData, time: FloatState, modifier: Modifier, onHold: () -> Unit) {
    val acc = LocalAccent.current
    val note by Store.note.collectAsState()
    val apps by Apps.list.collectAsState()
    val ctx = LocalContext.current
    val scroll = rememberScrollState()
    Column(modifier.holdFor(onHold, { Sys.expandNotifications(ctx) }, { scroll.value == 0 }).glass(acc, strength = s.panelAlpha).verticalScroll(scroll).padding(16.dp)) {
        if (s.rpNote) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Poznámka", Modifier.weight(1f))
            Canvas(Modifier.size(44.dp)) { drawAtom(time.floatValue, acc) }
        }
        var text by remember(note) { mutableStateOf(note) }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 170.dp)
                .soft(14.dp, tint(Color(0x22103236)), acc.copy(alpha = 0.12f), inset = true, depth = 3.dp).padding(10.dp)
        ) {
            if (text.isEmpty()) T("Napíš si poznámku…", 12.sp, H.Faint)
            BasicTextField(
                text, { text = it; Store.saveNote(it) },
                textStyle = TextStyle(color = H.Text, fontSize = 13.sp, lineHeight = 18.sp),
                cursorBrush = SolidColor(acc), modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(16.dp))
        }
        if (s.rpStats) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Prehľad", Modifier.weight(1f))
            Canvas(Modifier.size(56.dp, 40.dp)) { drawStack(time.floatValue, acc) }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            T("${d.appCount}", 40.sp, H.Text, weight = FontWeight.ExtraLight)
            Spacer(Modifier.width(8.dp))
            T("aplikácií v telefóne", 10.sp, H.Dim, Modifier.padding(bottom = 8.dp))
        }
        val today = LocalDate.now()
        val launchesToday = d.history.count { Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).toLocalDate() == today }
        val top = d.history.groupingBy { it.key }.eachCount().maxByOrNull { it.value }?.key
        val stats = listOf(
            "Orby" to "${d.orbs.count { !it.folder }}",
            "Priečinky" to "${d.orbs.count { it.folder }}",
            "Dnes spustené" to "$launchesToday",
            "Teplota bat." to "${"%.0f".format(d.battery.tempC)} °C",
            "Pripojenie" to d.stats.net,
            "Najčastejšie" to (apps.firstOrNull { it.key == top }?.label ?: "—"),
        )
        Spacer(Modifier.height(6.dp))
        stats.chunked(2).forEach { pair ->
            Row(Modifier.padding(vertical = 3.dp)) {
                pair.forEachIndexed { i, (k, v) ->
                    Row(Modifier.weight(1f).padding(end = if (i == 0) 10.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(Brush.radialGradient(listOf(if (flatState.value != null) acc else Color.White, acc))))
                        Spacer(Modifier.width(6.dp))
                        T(k, 10.sp, H.Dim, Modifier.weight(1f))
                        T(v, 10.sp, H.Text)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        }
        if (s.rpLog > 0) {
        SectionTitle("Log")
        Spacer(Modifier.height(6.dp))
        val log = d.history.take(s.rpLog)
        if (log.isEmpty()) T("—", 11.sp, H.Faint)
        log.forEach { l ->
            Row(Modifier.padding(vertical = 2.dp)) {
                T(fmt(l.at, HMS), 10.sp, H.Faint, Modifier.width(62.dp), spacing = 0.5.sp)
                T(apps.firstOrNull { it.key == l.key }?.label ?: "?", 10.sp, H.Dim)
            }
        }
        }
    }
}

@Composable
fun SearchPill(
    s: Settings, time: FloatState, modifier: Modifier, onSearch: () -> Unit, onVoice: () -> Unit,
    onUp: ((Float) -> Unit)? = null, onUpEnd: ((Float) -> Unit)? = null, onHold: () -> Unit,
) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    Row(
        modifier.height(54.dp).holdFor(onHold, { Sys.expandNotifications(ctx) }, onUp = onUp, onUpEnd = onUpEnd).glass(acc, 27.dp, s.panelAlpha, inset = true).clickable(onClick = onSearch).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!s.searchMic) Spacer(Modifier.width(8.dp))
        if (s.searchMic) Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onVoice), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                flatState.value?.let { raisedCircle(it, center, r * 0.92f, 2.5.dp.toPx()); return@Canvas }
                val p = 0.85f + 0.15f * kotlin.math.sin(time.floatValue * 2f)
                drawCircle(Brush.radialGradient(listOf(acc.copy(alpha = 0.45f * p), acc.copy(alpha = 0.08f)), center, r), r)
                drawCircle(acc.copy(alpha = 0.7f), r - 1.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
            Icon(Icons.Filled.Mic, "Hlas", tint = if (flatState.value != null) acc else H.Text, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Filled.Search, null, tint = H.Dim, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        T("Hľadaj aplikáciu…", 14.sp, H.Dim, Modifier.weight(1f))
        Hint("↑", "všetky aplikácie")
        Spacer(Modifier.width(6.dp))
    }
}

@Composable
private fun Hint(key: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(tint(Color(0x33A9D6D2))).padding(horizontal = 6.dp, vertical = 2.dp)) {
            T(key, 10.sp, H.Text, weight = FontWeight.Medium)
        }
        Spacer(Modifier.width(5.dp))
        T(text, 10.sp, H.Faint)
    }
}

// ======================= NA VÝŠKU =======================

/** Úzky widget hore: hodiny, dátum, počasie, batéria a najbližšia udalosť. */
@Composable
fun PortraitTop(
    s: Settings, d: PanelData, time: FloatState, modifier: Modifier, onSettings: () -> Unit, onAskCalendar: () -> Unit,
    fixedHeight: Boolean = false, onHold: () -> Unit,
) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    BoxWithConstraints(modifier.holdFor(onHold, { Sys.expandNotifications(ctx) }).glass(acc, strength = s.panelAlpha)) {
        // rozloženie sa prispôsobí šírke widgetu – aj úzky widget ukáže hodiny, počasie a prvú udalosť
        val w = maxWidth
        // pri zväčšenej výške widgetu sa zmestí viac udalostí pod sebou
        val rows = if (fixedHeight) (((maxHeight - 112.dp) / 34.dp).toInt() + 1).coerceIn(1, 5) else 1
        val compact = w < 400.dp
        val tiny = w < 300.dp
        val hp = if (compact) 12.dp else 16.dp
        Column(Modifier.padding(horizontal = hp, vertical = if (compact) 10.dp else 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { Sys.openClock(ctx) }) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        T(fmt(d.now, HM), if (tiny) 30.sp else if (compact) 34.sp else 38.sp, H.Text, weight = FontWeight.ExtraLight)
                        if (s.seconds && !tiny) T(fmt(d.now, DateTimeFormatter.ofPattern("ss")), 11.sp, H.Dim, Modifier.padding(start = 2.dp, bottom = 5.dp))
                    }
                    T(cap(fmt(d.now, if (compact) DateTimeFormatter.ofPattern("EEE d. MMMM", SK) else DATE)), 11.sp, H.Dim)
                }
                if (s.weather && s.ptWeather) {
                    // teplota pred ikonou počasia, väčším písmom
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp)).clickable { Sys.openWeather(ctx) }.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            T(d.weather?.let { "${it.temp}°" } ?: "–°", if (tiny) 22.sp else if (compact) 26.sp else 30.sp, H.Text, weight = FontWeight.Light)
                            if (!compact && d.weather != null) T(skyText(d.weather.code), 10.sp, H.Dim)
                        }
                        Spacer(Modifier.width(4.dp))
                        WeatherView(d.weather, time, if (tiny) 30.dp else if (compact) 34.dp else 40.dp, showText = false)
                    }
                }
                if (!compact) {
                    Spacer(Modifier.width(10.dp))
                    if (s.ptBattery) BatteryRing(d.battery, 40.dp, 2.5.dp)
                    Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onSettings), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Settings, "Nastavenia", tint = H.Dim, modifier = Modifier.size(17.dp))
                    }
                } else if (s.ptBattery && !tiny) {
                    Spacer(Modifier.width(6.dp))
                    BatteryRing(d.battery, 34.dp, 2.dp)
                }
            }
            val e = d.events.firstOrNull()
            val alarm = d.stats.alarm
            val alarmText = alarm?.let { "Budík ${fmt(it, HM)}" + (d.stats.alarmApp?.let { a -> " · $a" } ?: "") }
            if (s.ptChips && (e != null || alarm != null || !Agenda.hasPermission(ctx))) Spacer(Modifier.height(6.dp))
            if (s.ptChips) {
                if (compact) {
                    // úzky widget: udalosti cez celú šírku pod sebou (podľa výšky widgetu), budík ak ostane miesto
                    if (!Agenda.hasPermission(ctx)) Chip("Povoliť kalendár", Icons.Filled.CalendarMonth, onClick = onAskCalendar)
                    else {
                        val evs = d.events.take(rows)
                        evs.forEachIndexed { i, ev ->
                            if (i > 0) Spacer(Modifier.height(5.dp))
                            WideChip("${eventLead(ev)}  ${ev.title}", Icons.Filled.Event) { Agenda.open(ctx, ev) }
                        }
                        if (alarmText != null && evs.size < rows) {
                            if (evs.isNotEmpty()) Spacer(Modifier.height(5.dp))
                            WideChip(alarmText, Icons.Filled.Alarm) { Sys.openAlarm(ctx, d.stats.alarmIntent) }
                        }
                    }
                } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    if (!Agenda.hasPermission(ctx)) Chip("Povoliť kalendár", Icons.Filled.CalendarMonth, onClick = onAskCalendar)
                    if (e != null) Chip("${eventLead(e)}  ${e.title}", Icons.Filled.Event, dot = null) { Agenda.open(ctx, e) }
                    if (alarmText != null) Chip(alarmText, Icons.Filled.Alarm) { Sys.openAlarm(ctx, d.stats.alarmIntent) }
                }
                if (!compact && rows > 1) d.events.drop(1).take(rows - 1).forEach { ev ->
                    Spacer(Modifier.height(5.dp))
                    WideChip("${eventLead(ev)}  ${ev.title}", Icons.Filled.Event) { Agenda.open(ctx, ev) }
                }
            }
        }
    }
}

/** Čip cez celú šírku – dlhý text sa skráti trojbodkou. */
@Composable
private fun WideChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val acc = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().soft(50.dp, tint(Color(0x33103236)), acc.copy(alpha = 0.18f), inset = true).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = acc.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(5.dp))
        T(text, 11.sp, H.Dim, Modifier.weight(1f))
    }
}

/** Lišta s naposledy použitými aplikáciami. */
@Composable
fun RecentBar(s: Settings, d: PanelData, modifier: Modifier, onHold: () -> Unit) {
    val acc = LocalAccent.current
    val ctx = LocalContext.current
    val recent = d.history.map { it.key }.distinct().filter { Apps.find(it) != null }.take(s.recentCount)
    val notifs by sk.orbit.launcher.data.Badges.state.collectAsState()
    Row(
        modifier.height(54.dp).holdFor(onHold, { Sys.expandNotifications(ctx) }).glass(acc, 22.dp, s.panelAlpha).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (recent.isEmpty()) T("Tu sa zobrazia naposledy použité aplikácie", 12.sp, H.Faint)
        recent.forEach { k ->
            val ic = rememberIcon(k)
            val n = notifs[k.substringBefore('/')]
            Box {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { Apps.launch(ctx, k) }, contentAlignment = Alignment.Center) {
                    if (ic != null) Image(ic, null, Modifier.size(36.dp))
                }
                if (s.badges && n != null) BadgeMark(n.count, Modifier.align(Alignment.TopEnd), 16.dp)
            }
        }
    }
}

@Composable
fun Mono(text: String) = T(text, 10.sp, H.Faint, spacing = 0.5.sp)

@Suppress("unused")
private val monoFamily = FontFamily.Monospace

@Composable
fun EmptyHint(modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        T("Podrž prázdne miesto a pridaj si orb", 13.sp, H.Dim)
    }
}

@Composable
fun FullBox(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) { content() }

/**
 * Gestá panelu (pozoruje dotyk ešte pred prvkami v ňom):
 * - podržanie kdekoľvek → nastavenia panelu (zvyšok dotyku sa spotrebuje, aby sa nespustil prvok pod prstom),
 * - potiahnutie zhora nadol → systémový panel notifikácií (pri posúvateľnom paneli len keď je na začiatku).
 */
fun Modifier.holdFor(
    onHold: () -> Unit, onPull: (() -> Unit)? = null, canPull: () -> Boolean = { true },
    onUp: ((Float) -> Unit)? = null, onUpEnd: ((Float) -> Unit)? = null,
): Modifier = this.then(
    Modifier.pointerInput(onHold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val slop = viewConfiguration.touchSlop
            val longMs = viewConfiguration.longPressTimeoutMillis
            val pullPx = 56.dp.toPx()
            var moved = false
            var pulled = false
            var last = down.uptimeMillis
            val startOk = canPull()
            var upMode = false
            var prevY = down.position.y
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            while (true) {
                val ev = if (!moved) withTimeoutOrNull((longMs - (last - down.uptimeMillis)).coerceAtLeast(1L)) { awaitPointerEvent(PointerEventPass.Initial) }
                else awaitPointerEvent(PointerEventPass.Initial)
                if (ev == null) {
                    onHold()
                    while (true) {
                        val e2 = awaitPointerEvent(PointerEventPass.Initial)
                        e2.changes.forEach { it.consume() }
                        if (e2.changes.none { it.pressed }) break
                    }
                    break
                }
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                last = ch.uptimeMillis
                tracker.addPosition(ch.uptimeMillis, ch.position)
                if (!ch.pressed) {
                    if (upMode) onUpEnd?.invoke(tracker.calculateVelocity().y)
                    break
                }
                val d = ch.position - down.position
                if (!moved && d.getDistance() > slop) moved = true
                // potiahnutie nahor (lišta vyhľadávania) – zoznam aplikácií ide za prstom
                if (moved && !upMode && !pulled && onUp != null && d.y < -slop && abs(d.y) > abs(d.x)) {
                    upMode = true
                    onUp(d.y)
                    prevY = ch.position.y
                }
                if (upMode) {
                    val dy = ch.position.y - prevY
                    if (dy != 0f) onUp?.invoke(dy)
                    prevY = ch.position.y
                    ch.consume()
                    continue
                }
                if (moved && !pulled && onPull != null && startOk && d.y > pullPx && d.y > abs(d.x) * 1.4f) {
                    pulled = true
                    onPull()
                }
            }
        }
    }
)
