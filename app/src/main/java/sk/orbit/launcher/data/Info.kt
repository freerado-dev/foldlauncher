package sk.orbit.launcher.data

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

// ======================= POČASIE =======================

data class WeatherNow(val temp: Int, val code: Int, val isDay: Boolean, val place: String, val at: Long)

enum class Sky { CLEAR, PARTLY, CLOUD, FOG, RAIN, SNOW, STORM }

fun skyOf(code: Int): Sky = when (code) {
    0 -> Sky.CLEAR
    1, 2 -> Sky.PARTLY
    3 -> Sky.CLOUD
    45, 48 -> Sky.FOG
    in 51..67, in 80..82 -> Sky.RAIN
    in 71..77, 85, 86 -> Sky.SNOW
    in 95..99 -> Sky.STORM
    else -> Sky.CLOUD
}

fun skyText(code: Int): String = when (skyOf(code)) {
    Sky.CLEAR -> "Jasno"
    Sky.PARTLY -> "Polojasno"
    Sky.CLOUD -> "Zamračené"
    Sky.FOG -> "Hmla"
    Sky.RAIN -> "Dážď"
    Sky.SNOW -> "Sneženie"
    Sky.STORM -> "Búrka"
}

object Weather {
    val state = MutableStateFlow<WeatherNow?>(null)
    val error = MutableStateFlow<String?>(null)
    private val lock = Mutex()
    private const val MAX_AGE = 30 * 60 * 1000L

    fun hasLocation(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(ctx: Context, force: Boolean = false): Unit = lock.withLock {
        val s = Store.settings.value
        if (!s.weather) return@withLock
        val cur = state.value
        if (!force && cur != null && System.currentTimeMillis() - cur.at < MAX_AGE) return@withLock
        withContext(Dispatchers.IO) {
            runCatching {
                val (lat, lon, place) = coords(ctx, s) ?: run {
                    error.value = if (s.city.isBlank()) "Povoľ polohu alebo zadaj mesto" else "Mesto „${s.city}“ sa nenašlo"
                    return@runCatching
                }
                val o = JSONObject(get(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,weather_code,is_day&timezone=auto"
                )).getJSONObject("current")
                state.value = WeatherNow(
                    Math.round(o.getDouble("temperature_2m")).toInt(),
                    o.optInt("weather_code", 0), o.optInt("is_day", 1) == 1, place, System.currentTimeMillis(),
                )
                error.value = null
            }.onFailure { error.value = "Počasie sa nepodarilo načítať" }
        }
        Unit
    }

    private fun coords(ctx: Context, s: Settings): Triple<Double, Double, String>? {
        val city = s.city.trim()
        if (city.isNotEmpty()) {
            val p = ctx.getSharedPreferences("weather", Context.MODE_PRIVATE)
            if (p.getString("city", null) == city) {
                return Triple(p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble(), p.getString("name", city) ?: city)
            }
            val r = JSONObject(get(
                "https://geocoding-api.open-meteo.com/v1/search?count=1&language=sk&name=" + URLEncoder.encode(city, "UTF-8")
            )).optJSONArray("results")?.optJSONObject(0) ?: return null
            val lat = r.getDouble("latitude")
            val lon = r.getDouble("longitude")
            val name = r.optString("name", city)
            p.edit().putString("city", city).putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putString("name", name).apply()
            return Triple(lat, lon, name)
        }
        if (!hasLocation(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        var best: Location? = null
        for (prov in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)) {
            val l = runCatching { lm.getLastKnownLocation(prov) }.getOrNull() ?: continue
            if (best == null || l.time > best.time) best = l
        }
        val b = best ?: return null
        return Triple(b.latitude, b.longitude, "")
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "OrbitLauncher")
        return try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }
}

// ======================= KALENDÁR =======================

data class CalEvent(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean) {
    val day: LocalDate get() =
        Instant.ofEpochMilli(begin).atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()).toLocalDate()
}

object Agenda {
    val events = MutableStateFlow<List<CalEvent>>(emptyList())

    fun hasPermission(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) { events.value = load(ctx) }

    private fun load(ctx: Context, days: Int = 30): List<CalEvent> {
        if (!hasPermission(ctx)) return emptyList()
        val now = System.currentTimeMillis()
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val end = now + days * 24L * 3600 * 1000
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, start - 24L * 3600 * 1000)
            ContentUris.appendId(it, end)
        }.build()
        val cols = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.VISIBLE,
        )
        val out = ArrayList<CalEvent>()
        runCatching {
            ctx.contentResolver.query(uri, cols, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(5) == 0 || Shopping.isShoppingEvent(c.getString(1))) continue
                    val allDay = c.getInt(4) == 1
                    val b = c.getLong(2)
                    var e = c.getLong(3)
                    if (e <= b) e = b + if (allDay) 24L * 3600 * 1000 else 3600 * 1000
                    val endLocal = if (allDay) Instant.ofEpochMilli(e).atZone(ZoneOffset.UTC).toLocalDate()
                        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() else e
                    if (endLocal <= now) continue
                    out += CalEvent(c.getLong(0), c.getString(1)?.ifBlank { null } ?: "(bez názvu)", b, e, allDay)
                }
            }
        }
        return out.sortedWith(compareBy({ it.day }, { !it.allDay }, { it.begin })).take(12)
    }

    fun relative(day: LocalDate): String {
        val n = ChronoUnit.DAYS.between(LocalDate.now(), day)
        return when {
            n <= 0L -> "dnes"
            n == 1L -> "zajtra"
            n in 2..4 -> "o $n dni"
            else -> "o $n dní"
        }
    }

    fun open(ctx: Context, e: CalEvent) {
        runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openApp(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

// ======================= ZARIADENIE =======================

data class Battery(val level: Int = 0, val charging: Boolean = false, val tempC: Float = 0f)

@Composable
fun rememberBattery(): State<Battery> {
    val ctx = LocalContext.current
    val st = remember { mutableStateOf(Battery()) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                i ?: return
                val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0)
                st.value = Battery(
                    lvl * 100 / scale,
                    status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
                    i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
                )
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(r) } }
    }
    return st
}

/** Aktuálny čas, obnovuje sa každú sekundu. */
@Composable
fun rememberNow(): State<Long> {
    val st = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            st.longValue = System.currentTimeMillis()
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }
    return st
}

data class DeviceStats(
    val storageFreeGb: Float = 0f, val storageTotalGb: Float = 1f,
    val ramFreeGb: Float = 0f, val ramTotalGb: Float = 1f,
    val net: String = "", val alarm: Long? = null,
    /** Aplikácia, ktorá najbližší budík nastavila (nemusí to byť aplikácia Hodiny). */
    val alarmApp: String? = null,
    val alarmIntent: android.app.PendingIntent? = null,
)

object Device {
    fun read(ctx: Context): DeviceStats {
        val gb = 1024f * 1024f * 1024f
        val fs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val mi = ActivityManager.MemoryInfo()
        runCatching { ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(mi) }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val net = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobilné dáta"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
        val info = runCatching { ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock }.getOrNull()
        val alarm = info?.triggerTime
        val pi = info?.showIntent
        val pkg = runCatching { pi?.creatorPackage }.getOrNull()
        val alarmApp = pkg?.let { p ->
            runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull()
        }
        return DeviceStats(
            storageFreeGb = (fs?.availableBytes ?: 0L) / gb,
            storageTotalGb = ((fs?.totalBytes ?: 1L) / gb).coerceAtLeast(0.01f),
            ramFreeGb = mi.availMem / gb,
            ramTotalGb = (mi.totalMem / gb).coerceAtLeast(0.01f),
            net = net, alarm = alarm, alarmApp = alarmApp, alarmIntent = pi,
        )
    }
}
