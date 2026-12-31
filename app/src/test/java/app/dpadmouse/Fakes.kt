package app.dpadmouse

import app.dpadmouse.data.KeySlot
import app.dpadmouse.data.LogRepository
import app.dpadmouse.data.MouseRepository
import app.dpadmouse.data.MouseStatus
import app.dpadmouse.data.SettingsRepository
import app.dpadmouse.data.UpdateRepository
import app.dpadmouse.shell.ShizukuLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow

class FakeSettingsRepository : SettingsRepository {
    override var method = "adb"
    override var setupDone = false
    override var adbAuto = true
    override var host = "127.0.0.1"
    override var port = 5555
    override var adbTls = false
    override var sensitivity = 50
    override var acceleration = 50
    override var scrollSpeed = 50
    override var language = "en"
    override var autoUpdate = true
    override var holdToToggle = false
    override var grabOnly = false

    val keys = HashMap<KeySlot, Int>()
    val protectedKeys = HashSet<Int>()
    private val whitelist = HashMap<Int, Int>()

    override fun key(slot: KeySlot) = keys[slot] ?: 0
    override fun setKey(slot: KeySlot, code: Int) {
        keys[slot] = code
    }

    override fun resetKeys() = keys.clear()
    override fun learnScan(scan: Int, key: Int) = Unit
    override fun addGrabDevice(name: String) = Unit
    override fun hasGrabDevices() = false
    override fun whitelist(): Map<Int, Int> = whitelist
    override fun addWhitelist(scan: Int, key: Int) {
        whitelist[scan] = key
    }

    override fun removeWhitelist(scan: Int) {
        whitelist.remove(scan)
    }

    override fun isProtected(scan: Int, key: Int) = key in protectedKeys
}

class FakeMouseRepository : MouseRepository {
    override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    var current = MouseStatus()
    val paired = ArrayList<Pair<String, Int>>()

    fun update(next: MouseStatus) {
        current = next
        changes.tryEmit(Unit)
    }

    override fun status() = current
    override fun shizukuState() = ShizukuLink.State.MISSING
    override fun requestShizukuPermission() = Unit
    override fun connect(quiet: Boolean) = Unit
    override fun pair(code: String, port: Int) {
        paired += code to port
    }

    override fun watchPairing(on: Boolean) = Unit
    override fun switchMethod(method: String) = Unit
    override fun setGrabOnly(on: Boolean) = Unit
    override fun setMouseMode(on: Boolean) = Unit
    override fun toggle() = Unit
    override fun setLearningKeys(learning: Boolean) = Unit
    override fun refreshGrabKeys() = Unit
    override fun allowBackground(onDone: () -> Unit) = onDone()
    override fun enableAccessibility(onError: (String) -> Unit) = Unit
    override fun nudge(dx: Int, dy: Int) = false
    override fun testClick() = false
    override fun diagnose(onDone: (Boolean) -> Unit) = onDone(true)
    override fun hasStorageAccess(): Boolean? = null
}

class FakeUpdateRepository : UpdateRepository {
    override fun pendingVersion(): String? = null
    override fun check(onChange: () -> Unit) = Unit
    override fun install(onError: (String) -> Unit) = Unit
    override fun setEnabled(enabled: Boolean, onChange: () -> Unit) = Unit
}

class FakeLogRepository : LogRepository {
    override val changes: Flow<Unit> = emptyFlow()
    override fun lines(level: Char?) = emptyList<DLog.Entry>()
    override fun dump() = ""
    override fun clear() = Unit
}
