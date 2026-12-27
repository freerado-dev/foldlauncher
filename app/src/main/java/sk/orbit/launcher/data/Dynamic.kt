package sk.orbit.launcher.data

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.MutableStateFlow

/** Sleduje, či sú pripojené slúchadlá (Bluetooth aj káblové). */
object Headphones {
    val connected = MutableStateFlow(false)
    private var started = false

    private val TYPES = buildSet {
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            add(AudioDeviceInfo.TYPE_BLE_HEADSET)
            add(AudioDeviceInfo.TYPE_BLE_BROADCAST)
        }
    }

    fun start(ctx: Context) {
        if (started) return
        started = true
        val am = ctx.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun check() {
            connected.value = runCatching {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in TYPES }
            }.getOrDefault(false)
        }
        check()
        am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = check()
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = check()
        }, Handler(Looper.getMainLooper()))
    }
}

/** Orby, ktoré sa objavujú samé: Spotify pri slúchadlách, orb notifikácií a nákupný zoznam. */
object Dyn {
    const val MUSIC = "dyn:music"
    const val NOTIF = "dyn:notif"
    const val SHOP = "dyn:shop"
    val shopOrb = Orb(id = SHOP, folder = true, name = "Nákup")
    const val SPOTIFY = "com.spotify.music"

    fun isDyn(o: Orb) = o.id.startsWith("dyn:")
}

/** Uložené orby + dočasné orby (na konci zoznamu). */
@Composable
fun rememberAllOrbs(orbs: List<Orb>, s: Settings): List<Orb> {
    val apps by Apps.list.collectAsState()
    val phones by Headphones.connected.collectAsState()
    val items by Badges.items.collectAsState()
    val shop by Shopping.items.collectAsState()
    val hasShop = shop.isNotEmpty()
    return remember(orbs, apps, phones, items, hasShop, s.headphoneOrb, s.notifOrb, s.shopOrb) {
        val extra = ArrayList<Orb>(3)
        if (s.headphoneOrb && phones) {
            val sp = apps.firstOrNull { it.pkg == Dyn.SPOTIFY && !it.work } ?: apps.firstOrNull { it.pkg == Dyn.SPOTIFY }
            if (sp != null) extra += Orb(id = Dyn.MUSIC, app = sp.key, name = "Spotify")
        }
        if (s.notifOrb && items.isNotEmpty()) {
            // ikony aplikácií s notifikáciami (najnovšie prvé)
            val keys = items.sortedByDescending { it.time }.map { it.pkg }.distinct().mapNotNull { pkg ->
                (apps.firstOrNull { it.pkg == pkg && !it.work } ?: apps.firstOrNull { it.pkg == pkg })?.key
            }
            extra += Orb(id = Dyn.NOTIF, folder = true, name = "Notifikácie", apps = keys)
        }
        if (s.shopOrb && hasShop) extra += Dyn.shopOrb
        if (extra.isEmpty()) orbs else orbs + extra
    }
}
