package app.dpadmouse.service

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import app.dpadmouse.DLog
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Turns the key-capture accessibility service on and off through the secure settings, waits for it to
 * bind and re-enables it if the system drops it while [shouldRun] is true.
 */
class AccessibilityController(
    private val appContext: Context,
    private val shell: (String) -> String,
    private val shouldRun: () -> Boolean,
    private val onChanged: () -> Unit,
    private val onDetached: () -> Unit
) {
    private val main = Handler(Looper.getMainLooper())

    /** Enabling can block for seconds, so it never shares a thread with connect/disconnect. */
    private val executor = ThreadPoolExecutor(0, 1, 10L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>())

    @Volatile var serviceConnected = false
        private set

    fun attach() {
        svcLock.withLock {
            serviceConnected = true
            svcCond.signalAll()
        }
        onChanged()
    }

    fun detach() {
        // Only note that keys are no longer captured. Do NOT turn mouse mode off here: the service
        // also unbinds briefly while enable() re-binds it, and that must not
        // cancel the user's choice (or the saved "resume on launch" state).
        serviceConnected = false
        onDetached()
        onChanged()
    }

    fun canWriteSecure(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    // --- accessibility enabling (single in-flight run, extra callers just wait for its result)
    private val a11yWaiters = ArrayList<(Result<String>) -> Unit>()
    @Volatile private var a11yBusy = false
    private val svcLock = ReentrantLock()
    private val svcCond = svcLock.newCondition()

    // --- auto-recovery when the system drops our accessibility entry while mouse mode is ON
    private var watching = false
    private var recoverWindowStart = 0L
    private var recoverCount = 0
    private val a11yObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            main.removeCallbacks(recoverRunnable)
            main.postDelayed(recoverRunnable, RECOVER_DELAY_MS)
        }
    }
    private val recoverRunnable = Runnable {
        if (!shouldRun() || isActive() || a11yBusy) return@Runnable
        // Our entry is still listed -> the system is (re)binding it, give it time.
        if (isListed()) return@Runnable
        val now = SystemClock.uptimeMillis()
        if (now - recoverWindowStart > RECOVER_WINDOW_MS) {
            recoverWindowStart = now
            recoverCount = 0
        }
        // Rate limit so we never fight a user who disables the service on purpose.
        if (recoverCount >= RECOVER_MAX) {
            DLog.w("Accessibility keeps being disabled; giving up auto-recovery")
            return@Runnable
        }
        recoverCount++
        DLog.i("Accessibility service was disabled - re-enabling")
        enable { r -> r.onFailure { DLog.w("Auto-recover failed: ${it.message}") } }
    }

    fun startWatching() {
        synchronized(this) {
            if (watching) return
            watching = true
        }
        appContext.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, a11yObserver
        )
    }

    fun stopWatching() {
        synchronized(this) {
            if (!watching) return
            watching = false
        }
        appContext.contentResolver.unregisterContentObserver(a11yObserver)
        main.removeCallbacks(recoverRunnable)
    }

    private val myComponent by lazy { ComponentName(appContext, MouseAccessibilityService::class.java) }

    private fun enabledServices(): List<String> =
        Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').filter { it.isNotBlank() }

    /** Compared as components so both the long and short ("pkg/.Cls") spellings of our entry match. */
    private fun isListed(): Boolean =
        enabledServices().any { ComponentName.unflattenFromString(it) == myComponent }

    private fun write(list: List<String>, enable: Boolean) {
        val value = list.joinToString(":")
        if (canWriteSecure()) {
            try {
                val cr = appContext.contentResolver
                Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, value)
                if (enable) Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                return
            } catch (e: SecurityException) {
                DLog.w("Direct settings write refused, using shell: ${e.message}")
            }
        }
        val cmd = "settings put secure enabled_accessibility_services '$value'" +
            (if (enable) " && settings put secure accessibility_enabled 1" else "") + " && echo OK"
        val out = shell(cmd)
        if (!out.contains("OK")) throw IOException(out.ifBlank { "settings put failed" })
    }

    /** Whether the system itself reports our service as bound (not just our own flag). */
    private fun isBoundBySystem(): Boolean {
        val am = appContext.getSystemService(AccessibilityManager::class.java) ?: return serviceConnected
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
            val si = it.resolveInfo?.serviceInfo
            si != null && si.packageName == myComponent.packageName && si.name == myComponent.className
        }
    }

    /**
     * True only while the service is really running. The connected flag alone can go stale (service
     * disabled without an unbind callback), so it is checked against the system's bound-service list.
     */
    fun isActive(): Boolean {
        if (!serviceConnected) return false
        if (isBoundBySystem()) return true
        svcLock.withLock { serviceConnected = false }
        return false
    }

    private fun awaitService(timeoutMs: Long): Boolean {
        var nanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        svcLock.lock()
        try {
            while (!serviceConnected) {
                if (nanos <= 0L) return false
                nanos = svcCond.awaitNanos(nanos)
            }
            return true
        } finally {
            svcLock.unlock()
        }
    }

    /**
     * Enables the accessibility service and waits until it is bound. Android rebinds only when the setting
     * changes, so the list is written without us first, then with us. Concurrent callers share one run.
     */
    fun enable(callback: (Result<String>) -> Unit = {}) {
        if (isActive()) {
            main.post { callback(Result.success("running")) }
            return
        }
        synchronized(a11yWaiters) {
            a11yWaiters.add(callback)
            if (a11yBusy) return
            a11yBusy = true
        }
        executor.execute {
            val result = runCatching { doEnableAccessibility() }
            val waiters = synchronized(a11yWaiters) {
                a11yBusy = false
                a11yWaiters.toList().also { a11yWaiters.clear() }
            }
            main.post { waiters.forEach { it(result) } }
        }
    }

    private fun doEnableAccessibility(): String {
        val me = myComponent.flattenToString()
        for (attempt in 0 until A11Y_ATTEMPTS) {
            if (isActive()) return "running"
            val current = enabledServices()
            val others = current.filter { ComponentName.unflattenFromString(it) != myComponent }
            val listed = others.size != current.size
            if (listed || attempt > 0) {
                write(others, enable = false)
                // Whatever the old binding did, only a fresh onServiceConnected may count from here.
                svcLock.withLock { serviceConnected = false }
                Thread.sleep(A11Y_REBIND_GAP_MS * (attempt + 1))
            }
            write(others + me, enable = true)
            if (awaitService(A11Y_BIND_TIMEOUT_MS + attempt * 1_500L)) return "OK"
            DLog.w("Accessibility did not bind (attempt ${attempt + 1}/$A11Y_ATTEMPTS)")
        }
        throw IOException("Accessibility service did not start")
    }


    /** Removes our entry; used when the EVIOCGRAB mode makes the service unnecessary. */
    fun release() {
        executor.execute {
            runCatching {
                write(enabledServices().filter { ComponentName.unflattenFromString(it) != myComponent }, false)
            }
        }
    }

    private companion object {
        const val A11Y_ATTEMPTS = 3
        const val A11Y_REBIND_GAP_MS = 400L
        const val A11Y_BIND_TIMEOUT_MS = 3_000L
        const val RECOVER_DELAY_MS = 1_000L
        const val RECOVER_WINDOW_MS = 30_000L
        const val RECOVER_MAX = 3
    }
}
