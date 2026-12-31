package app.dpadmouse.data

import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import app.dpadmouse.BuildConfig
import app.dpadmouse.DLog
import app.dpadmouse.DebugTools
import app.dpadmouse.MouseHub
import app.dpadmouse.Strings
import app.dpadmouse.shell.ShellPhase
import app.dpadmouse.shell.ShizukuLink
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** A snapshot of the running session. */
data class MouseStatus(
    val state: MouseHub.State = MouseHub.State.DISCONNECTED,
    val mouseOn: Boolean = false,
    val lastError: String? = null,
    val phase: ShellPhase? = null,
    val needsPairing: Boolean = false,
    val pairing: Boolean = false,
    val pairPort: Int = 0,
    val backendLabel: String = "",
    val grabRunning: Boolean = false,
    val serviceActive: Boolean = false,
    val canWriteSecure: Boolean = false,
    val backgroundAllowed: Boolean = false
)

interface MouseRepository {
    /** Emits whenever [status] may have changed. */
    val changes: Flow<Unit>

    fun status(): MouseStatus
    fun shizukuState(): ShizukuLink.State
    fun requestShizukuPermission()
    fun connect(quiet: Boolean = false)
    fun pair(code: String, port: Int)
    fun watchPairing(on: Boolean)
    fun switchMethod(method: String)
    fun setGrabOnly(on: Boolean)
    fun setMouseMode(on: Boolean)

    /** Connects first if needed, then turns mouse mode on. */
    fun toggle()
    fun setLearningKeys(learning: Boolean)
    fun refreshGrabKeys()
    fun allowBackground(onDone: () -> Unit)
    fun enableAccessibility(onError: (String) -> Unit)

    /** The pointer actions return false when not connected. */
    fun nudge(dx: Int, dy: Int): Boolean
    fun testClick(): Boolean
    /** Writes a report to the Download folder through the shell. */
    fun diagnose(onDone: (Boolean) -> Unit)

    /** Null when the build has no use for storage access. */
    fun hasStorageAccess(): Boolean?
}

class DefaultMouseRepository(private val context: Context) : MouseRepository {
    override val changes: Flow<Unit> = callbackFlow {
        val main = Handler(Looper.getMainLooper())
        val notify = Runnable { trySend(Unit) }
        val listener: () -> Unit = { trySend(Unit) }
        // A service can be turned off without any callback reaching the app, so watch the setting too.
        val observer = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) {
                main.postDelayed(notify, SETTLE_MS)
            }
        }
        MouseHub.addListener(listener)
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, observer
        )
        awaitClose {
            MouseHub.removeListener(listener)
            context.contentResolver.unregisterContentObserver(observer)
            main.removeCallbacks(notify)
        }
    }

    override fun status() = MouseStatus(
        state = MouseHub.state,
        mouseOn = MouseHub.mouseModeOn,
        lastError = MouseHub.lastError,
        phase = MouseHub.phase,
        needsPairing = MouseHub.needsPairing,
        pairing = MouseHub.pairing,
        pairPort = MouseHub.pairPort,
        backendLabel = MouseHub.backendLabel,
        grabRunning = MouseHub.grab != null,
        serviceActive = MouseHub.serviceActive(),
        canWriteSecure = MouseHub.canWriteSecure(),
        backgroundAllowed = MouseHub.backgroundAllowed()
    )

    override fun shizukuState() = ShizukuLink.state(context)
    override fun requestShizukuPermission() = ShizukuLink.requestPermission()
    override fun connect(quiet: Boolean) = MouseHub.connect(quiet)
    override fun pair(code: String, port: Int) = MouseHub.pair(code, port)
    override fun watchPairing(on: Boolean) = MouseHub.watchPairing(on)
    override fun switchMethod(method: String) = MouseHub.switchMethod(method)
    override fun setGrabOnly(on: Boolean) = MouseHub.setGrabOnly(on)
    override fun setMouseMode(on: Boolean) = MouseHub.setMouseMode(on)
    override fun toggle() = MouseHub.toggleFromService()

    override fun setLearningKeys(learning: Boolean) {
        MouseHub.learningKeys = learning
    }

    override fun refreshGrabKeys() = MouseHub.refreshGrabKeys()

    override fun allowBackground(onDone: () -> Unit) =
        MouseHub.execOnce(MouseHub.allowBackgroundCommand()) { onDone() }

    override fun enableAccessibility(onError: (String) -> Unit) =
        MouseHub.enableAccessibilityService { r -> r.onFailure { onError(it.message.orEmpty()) } }

    override fun nudge(dx: Int, dy: Int): Boolean {
        val engine = MouseHub.engine ?: return false
        engine.nudge(dx, dy)
        return true
    }

    override fun testClick(): Boolean {
        val engine = MouseHub.engine ?: return false
        engine.click()
        return true
    }

    override fun diagnose(onDone: (Boolean) -> Unit) {
        // Facts only the app knows. No addresses or account data: people attach this file to bug reports.
        val prefs = MouseHub.prefs
        val app = "app=${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE})\n" +
            "device=${Build.MANUFACTURER} ${Build.MODEL}, API ${Build.VERSION.SDK_INT}\n" +
            "method=${prefs.method} grabOnly=${prefs.grabOnly} toggleKey=${prefs.toggleKey}\n" +
            "grabDevices=${prefs.grabDevices().joinToString()}\n" +
            "${MouseHub.grabReport}\n"
        val header = Base64.encodeToString(app.toByteArray(), Base64.NO_WRAP)
        val cmd = "{ echo $header | base64 -d; id; ls -l /dev/uhid /dev/uinput /dev/input; " +
            "getevent -p | grep -E 'add device|name:'; " +
            "ps -A -o ARGS | grep '[e]vgrab'; " +
            "dumpsys input | grep -E '^    -?[0-9]+: |Identifier:'; " +
            "settings get secure enabled_accessibility_services; } > $REPORT 2>&1; test -s $REPORT && echo OK"
        MouseHub.execOnce(cmd) { r ->
            val ok = r.getOrNull()?.contains("OK") == true
            DLog.i("Diagnostics: ${if (ok) REPORT else r.exceptionOrNull()?.message ?: r.getOrNull()}")
            onDone(ok)
        }
    }

    override fun hasStorageAccess(): Boolean? =
        if (DebugTools.ENABLED) DebugTools.hasStorageAccess(context) else null

    private companion object {
        const val SETTLE_MS = 400L
        const val REPORT = "/sdcard/Download/dpadmouse-diagnostics.txt"
    }
}
