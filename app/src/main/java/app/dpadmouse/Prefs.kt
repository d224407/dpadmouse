package app.dpadmouse

import android.content.Context
import android.view.KeyEvent
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Settings. Values read on hot paths (every key event, every cursor tick) are cached in memory
 * (write-through to SharedPreferences) so they never touch the SharedPreferences lock/map there.
 */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("dpadmouse", Context.MODE_PRIVATE)

    /** How shell access is obtained: [METHOD_ADB] or [METHOD_SHIZUKU]. */
    var method: String
        get() = sp.getString("method", METHOD_ADB) ?: METHOD_ADB
        set(v) = sp.edit().putString("method", v).apply()

    /** The first-run setup has been completed. */
    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) = sp.edit().putBoolean("setup_done", v).apply()

    /** ADB: find the local endpoint automatically; off = use [host] / [port] / [adbTls]. */
    var adbAuto: Boolean
        get() = sp.getBoolean("adb_auto", true)
        set(v) = sp.edit().putBoolean("adb_auto", v).apply()

    var host: String
        get() = sp.getString("host", "127.0.0.1") ?: "127.0.0.1"
        set(v) = sp.edit().putString("host", v).apply()

    var port: Int
        get() = sp.getInt("port", 5555)
        set(v) = sp.edit().putInt("port", v).apply()

    /** Manual ADB: wireless-debugging TLS instead of plain TCP. */
    var adbTls: Boolean
        get() = sp.getBoolean("adb_tls", false)
        set(v) = sp.edit().putBoolean("adb_tls", v).apply()

    /** Last ADB endpoint that worked ("tcp:5555" / "tls:41593"), tried first next time. */
    var lastEndpoint: String
        get() = sp.getString("last_endpoint", "") ?: ""
        set(v) = sp.edit().putString("last_endpoint", v).apply()

    /** 0..100; 0 = constant speed. */
    @Volatile
    var acceleration: Int = sp.getInt("acceleration", 50).coerceIn(0, 100)
        set(v) {
            val n = v.coerceIn(0, 100)
            field = n
            sp.edit().putInt("acceleration", n).apply()
        }

    /** 1..100 */
    @Volatile
    var scrollSpeed: Int = sp.getInt("scroll_speed", 50).coerceIn(1, 100)
        set(v) {
            val n = v.coerceIn(1, 100)
            field = n
            sp.edit().putInt("scroll_speed", n).apply()
        }

    /** 1..100 */
    @Volatile
    var sensitivity: Int = sp.getInt("sensitivity", 50).coerceIn(1, 100)
        set(v) {
            val n = v.coerceIn(1, 100)
            field = n
            sp.edit().putInt("sensitivity", n).apply()
        }

    /** UI language: "system", "en" or "vi". */
    var language: String
        get() = sp.getString("language", Strings.SYSTEM) ?: Strings.SYSTEM
        set(v) = sp.edit().putString("language", v).apply()

    /** Whether mouse mode was on the last time the app ran; used to resume it automatically on launch. */
    var wasMouseOn: Boolean
        get() = sp.getBoolean("was_mouse_on", false)
        set(v) = sp.edit().putBoolean("was_mouse_on", v).apply()

    // Mappable keys (cached). 0 (KEYCODE_UNKNOWN) = not used.
    @Volatile
    var toggleKey: Int = sp.getInt("key_toggle", DEF_TOGGLE)
        set(v) { field = v; sp.edit().putInt("key_toggle", v).apply() }

    @Volatile
    var clickKey: Int = sp.getInt("key_click", DEF_CLICK)
        set(v) { field = v; sp.edit().putInt("key_click", v).apply() }

    @Volatile
    var rightClickKey: Int = sp.getInt("key_right", KeyEvent.KEYCODE_UNKNOWN)
        set(v) { field = v; sp.edit().putInt("key_right", v).apply() }

    @Volatile
    var scrollUpKey: Int = sp.getInt("key_scroll_up", DEF_SCROLL_UP)
        set(v) { field = v; sp.edit().putInt("key_scroll_up", v).apply() }

    @Volatile
    var scrollDownKey: Int = sp.getInt("key_scroll_down", DEF_SCROLL_DOWN)
        set(v) { field = v; sp.edit().putInt("key_scroll_down", v).apply() }

    // Middle click: unmapped by default.
    @Volatile
    var middleClickKey: Int = sp.getInt("key_middle", KeyEvent.KEYCODE_UNKNOWN)
        set(v) { field = v; sp.edit().putInt("key_middle", v).apply() }

    // Horizontal scroll: unmapped by default.
    @Volatile
    var scrollLeftKey: Int = sp.getInt("key_scroll_left", KeyEvent.KEYCODE_UNKNOWN)
        set(v) { field = v; sp.edit().putInt("key_scroll_left", v).apply() }

    @Volatile
    var scrollRightKey: Int = sp.getInt("key_scroll_right", KeyEvent.KEYCODE_UNKNOWN)
        set(v) { field = v; sp.edit().putInt("key_scroll_right", v).apply() }

    // Extra actions on keys (unmapped by default). Back/Home/Recents/volume/screenshot run as a shell `input keyevent`.
    var backKey by KeyPref("key_back")
    var homeKey by KeyPref("key_home")
    var recentsKey by KeyPref("key_recents")
    var volumeUpKey by KeyPref("key_volume_up")
    var volumeDownKey by KeyPref("key_volume_down")
    var screenshotKey by KeyPref("key_screenshot")

    /** Press once to hold the left button (drag), press again to let go. */
    var dragLockKey by KeyPref("key_drag_lock")

    /** Press to slow the cursor down for small targets, press again for normal speed. */
    var precisionKey by KeyPref("key_precision")

    /** Toggle mouse mode only by holding the on/off key; a short press still reaches the app. */
    @Volatile
    var holdToToggle: Boolean = sp.getBoolean("hold_toggle", false)
        set(v) { field = v; sp.edit().putBoolean("hold_toggle", v).apply() }

    /** Check GitHub for a newer release when the app starts; off = never check and never show updates. */
    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

    private inner class KeyPref(private val name: String) : ReadWriteProperty<Any?, Int> {
        @Volatile private var value = sp.getInt(name, KeyEvent.KEYCODE_UNKNOWN)
        override fun getValue(thisRef: Any?, property: KProperty<*>): Int = value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            this.value = value
            sp.edit().putInt(name, value).apply()
        }
    }

    /** Newest release found by the update check ("version|url|size"), empty when up to date. */
    var pendingUpdate: String
        get() = sp.getString("pending_update", "") ?: ""
        set(v) = sp.edit().putString("pending_update", v).apply()

    /** Block keys with EVIOCGRAB only (no accessibility service). */
    @Volatile
    var grabOnly: Boolean = sp.getBoolean("grab_only", false)
        set(v) { field = v; sp.edit().putBoolean("grab_only", v).apply() }

    // Scan codes learned while mapping keys ("scan:keycode,..."): exact for remotes with custom key layouts.
    @Volatile private var scans: String = sp.getString("scans", "") ?: ""

    init {
        // Older builds allowed OK as the on/off key, which leaves the device without OK.
        if (toggleKey == KeyEvent.KEYCODE_DPAD_CENTER || toggleKey == KeyEvent.KEYCODE_ENTER ||
            toggleKey == KeyEvent.KEYCODE_NUMPAD_ENTER
        ) {
            toggleKey = DEF_TOGGLE
        }
    }

    fun learnedScans(): Map<Int, Int> = scans.split(',').mapNotNull {
        val p = it.split(':')
        val s = p.getOrNull(0)?.toIntOrNull()
        val k = p.getOrNull(1)?.toIntOrNull()
        if (s != null && k != null) s to k else null
    }.toMap()

    @Synchronized
    fun learnScan(scan: Int, key: Int) {
        if (scan <= 0) return
        val m = learnedScans().toMutableMap()
        m[scan] = key
        scans = m.entries.joinToString(",") { "${it.key}:${it.value}" }
        sp.edit().putString("scans", scans).apply()
    }

    /** Names of the input devices the EVIOCGRAB helper may grab (learned from the key mapper). */
    @Synchronized
    fun grabDevices(): Set<String> =
        (sp.getString("grab_devices", "") ?: "").split('\n').filter { it.isNotBlank() }.toSet()

    @Synchronized
    fun addGrabDevice(name: String) {
        if (name.isBlank() || name in grabDevices()) return
        sp.edit().putString("grab_devices", (grabDevices() + name).joinToString("\n")).apply()
    }

    /** User whitelist: scan code -> key code of keys that are never blocked. */
    @Synchronized
    fun whitelist(): Map<Int, Int> = (sp.getString("whitelist", "") ?: "").split(',').mapNotNull {
        val p = it.split(':')
        val s = p.getOrNull(0)?.toIntOrNull()
        val k = p.getOrNull(1)?.toIntOrNull()
        if (s != null && k != null) s to k else null
    }.toMap()

    @Synchronized
    fun addWhitelist(scan: Int, key: Int) {
        if (scan <= 0) return
        saveWhitelist(whitelist() + (scan to key))
    }

    @Synchronized
    fun removeWhitelist(scan: Int) = saveWhitelist(whitelist() - scan)

    private fun saveWhitelist(m: Map<Int, Int>) {
        sp.edit().putString("whitelist", m.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
    }

    fun resetKeys() {
        toggleKey = DEF_TOGGLE
        clickKey = DEF_CLICK
        rightClickKey = KeyEvent.KEYCODE_UNKNOWN
        middleClickKey = KeyEvent.KEYCODE_UNKNOWN
        scrollUpKey = DEF_SCROLL_UP
        scrollDownKey = DEF_SCROLL_DOWN
        scrollLeftKey = KeyEvent.KEYCODE_UNKNOWN
        scrollRightKey = KeyEvent.KEYCODE_UNKNOWN
        backKey = KeyEvent.KEYCODE_UNKNOWN
        homeKey = KeyEvent.KEYCODE_UNKNOWN
        recentsKey = KeyEvent.KEYCODE_UNKNOWN
        volumeUpKey = KeyEvent.KEYCODE_UNKNOWN
        volumeDownKey = KeyEvent.KEYCODE_UNKNOWN
        screenshotKey = KeyEvent.KEYCODE_UNKNOWN
        dragLockKey = KeyEvent.KEYCODE_UNKNOWN
        precisionKey = KeyEvent.KEYCODE_UNKNOWN
    }

    companion object {
        const val METHOD_ADB = "adb"
        const val METHOD_SHIZUKU = "shizuku"

        private const val DEF_TOGGLE = KeyEvent.KEYCODE_MENU
        private const val DEF_CLICK = KeyEvent.KEYCODE_DPAD_CENTER
        private const val DEF_SCROLL_UP = KeyEvent.KEYCODE_CHANNEL_UP
        private const val DEF_SCROLL_DOWN = KeyEvent.KEYCODE_CHANNEL_DOWN
    }
}
