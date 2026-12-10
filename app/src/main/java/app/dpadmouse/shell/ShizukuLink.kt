package app.dpadmouse.shell

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import rikka.shizuku.Shizuku

/** Shizuku availability, permission and the remote shell process. */
object ShizukuLink {
    enum class State { MISSING, STOPPED, NEEDS_PERMISSION, DENIED, READY }

    private const val PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 4217

    fun init(onChange: () -> Unit) {
        Shizuku.addBinderReceivedListenerSticky { onChange() }
        Shizuku.addBinderDeadListener { onChange() }
        Shizuku.addRequestPermissionResultListener { _, _ -> onChange() }
    }

    fun state(context: Context): State = try {
        when {
            Shizuku.pingBinder() -> when {
                Shizuku.isPreV11() -> State.STOPPED
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> State.READY
                Shizuku.shouldShowRequestPermissionRationale() -> State.DENIED
                else -> State.NEEDS_PERMISSION
            }
            launchIntent(context) != null -> State.STOPPED
            else -> State.MISSING
        }
    } catch (_: Throwable) {
        State.STOPPED
    }

    fun requestPermission() {
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
    }

    fun openManager(context: Context) {
        val i = launchIntent(context) ?: return
        runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun launchIntent(context: Context): Intent? {
        val pm = context.packageManager
        return pm.getLaunchIntentForPackage(PACKAGE) ?: pm.getLeanbackLaunchIntentForPackage(PACKAGE)
    }

    private val newProcessMethod by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        ).apply { isAccessible = true }
    }

    /** Starts `sh -c <script>` as the Shizuku user, stderr merged into stdout. */
    fun newProcess(script: String): Process {
        val cmd = arrayOf("sh", "-c", "exec 2>&1; $script")
        try {
            return newProcessMethod.invoke(null, cmd, null, null) as Process
        } catch (e: InvocationTargetException) {
            val t = e.targetException ?: e
            throw IOException(t.message ?: t.javaClass.simpleName, t)
        } catch (e: ReflectiveOperationException) {
            throw IOException("Shizuku API not available: ${e.message}", e)
        }
    }
}
