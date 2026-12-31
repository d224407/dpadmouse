package app.dpadmouse.data

import app.dpadmouse.Prefs
import app.dpadmouse.service.ScanMap
import kotlin.reflect.KMutableProperty0

/** A remappable action; the order is the order of the key list. */
enum class KeySlot {
    TOGGLE, LEFT_CLICK, RIGHT_CLICK, MIDDLE_CLICK, SCROLL_UP, SCROLL_DOWN, SCROLL_LEFT, SCROLL_RIGHT,
    DRAG_LOCK, PRECISION, BACK, HOME, RECENTS, VOLUME_UP, VOLUME_DOWN, SCREENSHOT
}

interface SettingsRepository {
    var method: String
    var setupDone: Boolean
    var adbAuto: Boolean
    var host: String
    var port: Int
    var adbTls: Boolean
    var sensitivity: Int
    var acceleration: Int
    var scrollSpeed: Int
    var language: String
    var autoUpdate: Boolean
    var holdToToggle: Boolean

    /** Changed through [MouseRepository.setGrabOnly], which also switches the running session. */
    val grabOnly: Boolean

    fun key(slot: KeySlot): Int
    fun setKey(slot: KeySlot, code: Int)
    fun resetKeys()
    fun learnScan(scan: Int, key: Int)
    fun addGrabDevice(name: String)
    fun hasGrabDevices(): Boolean
    fun whitelist(): Map<Int, Int>
    fun addWhitelist(scan: Int, key: Int)
    fun removeWhitelist(scan: Int)
    fun isProtected(scan: Int, key: Int): Boolean
}

class DefaultSettingsRepository(private val prefs: Prefs) : SettingsRepository {
    override var method by prefs::method
    override var setupDone by prefs::setupDone
    override var adbAuto by prefs::adbAuto
    override var host by prefs::host
    override var port by prefs::port
    override var adbTls by prefs::adbTls
    override var sensitivity by prefs::sensitivity
    override var acceleration by prefs::acceleration
    override var scrollSpeed by prefs::scrollSpeed
    override var language by prefs::language
    override var autoUpdate by prefs::autoUpdate
    override var holdToToggle by prefs::holdToToggle
    override val grabOnly get() = prefs.grabOnly

    private fun property(slot: KeySlot): KMutableProperty0<Int> = when (slot) {
        KeySlot.TOGGLE -> prefs::toggleKey
        KeySlot.LEFT_CLICK -> prefs::clickKey
        KeySlot.RIGHT_CLICK -> prefs::rightClickKey
        KeySlot.MIDDLE_CLICK -> prefs::middleClickKey
        KeySlot.SCROLL_UP -> prefs::scrollUpKey
        KeySlot.SCROLL_DOWN -> prefs::scrollDownKey
        KeySlot.SCROLL_LEFT -> prefs::scrollLeftKey
        KeySlot.SCROLL_RIGHT -> prefs::scrollRightKey
        KeySlot.DRAG_LOCK -> prefs::dragLockKey
        KeySlot.PRECISION -> prefs::precisionKey
        KeySlot.BACK -> prefs::backKey
        KeySlot.HOME -> prefs::homeKey
        KeySlot.RECENTS -> prefs::recentsKey
        KeySlot.VOLUME_UP -> prefs::volumeUpKey
        KeySlot.VOLUME_DOWN -> prefs::volumeDownKey
        KeySlot.SCREENSHOT -> prefs::screenshotKey
    }

    override fun key(slot: KeySlot): Int = property(slot).get()
    override fun setKey(slot: KeySlot, code: Int) = property(slot).set(code)
    override fun resetKeys() = prefs.resetKeys()
    override fun learnScan(scan: Int, key: Int) = prefs.learnScan(scan, key)
    override fun addGrabDevice(name: String) = prefs.addGrabDevice(name)
    override fun hasGrabDevices() = prefs.grabDevices().isNotEmpty()
    override fun whitelist() = prefs.whitelist()
    override fun addWhitelist(scan: Int, key: Int) = prefs.addWhitelist(scan, key)
    override fun removeWhitelist(scan: Int) = prefs.removeWhitelist(scan)
    override fun isProtected(scan: Int, key: Int) = ScanMap.isProtected(prefs, scan, key)
}
