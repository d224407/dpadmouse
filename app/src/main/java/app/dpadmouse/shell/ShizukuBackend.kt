package app.dpadmouse.shell

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import app.dpadmouse.BuildConfig
import app.dpadmouse.DLog
import rikka.shizuku.Shizuku
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs commands as shell through a Shizuku user service ([ShellService]); needs Shizuku running and permitted. */
class ShizukuBackend(private val context: Context) : ShellBackend {

    override val label = "Shizuku"
    override var onHidOutput: ((String) -> Unit)? = null
    override var onDisconnected: (() -> Unit)? = null

    private var service: IShellService? = null
    private var conn: ServiceConnection? = null
    private var hidId = 0
    private var grabId = 0
    @Volatile private var closing = false
    @Volatile private var hidExited = false

    override val isConnected: Boolean get() = service?.asBinder()?.isBinderAlive == true && !hidExited

    override fun connect() {
        if (!available()) throw IOException("Shizuku is not running")
        if (!granted()) throw IOException("Shizuku permission not granted")
        val latch = CountDownLatch(1)
        val c = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                binder.linkToDeath({ if (!closing) onDisconnected?.invoke() }, 0)
                service = IShellService.Stub.asInterface(binder)
                latch.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName) {
                service = null
                if (!closing) onDisconnected?.invoke()
            }
        }
        conn = c
        Shizuku.bindUserService(args(context), c)
        if (!latch.await(10, TimeUnit.SECONDS)) throw IOException("Shizuku service did not start")
    }

    override fun exec(command: String, timeoutMs: Long): String = remote { it.exec(command, timeoutMs) }

    override fun startHid() {
        val tail = StringBuffer()
        val lines = LineSplitter { line ->
            DLog.w("hid: $line")
            if (tail.length < 512) tail.append(line).append(' ')
            onHidOutput?.invoke(line)
        }
        hidExited = false
        hidId = remote {
            it.spawn("hid -", object : IShellCallback.Stub() {
                override fun onOutput(text: String) = lines.feed(text)
                override fun onExit(code: Int) {
                    hidExited = true
                    if (!closing) onDisconnected?.invoke()
                }
            })
        }
        Thread.sleep(300) // if `hid` fails it exits almost immediately
        if (hidExited) throw IOException("`hid` exited immediately: ${tail.toString().trim()}")
    }

    override fun writeHid(data: String) {
        remote { it.write(hidId, (data + "\n").toByteArray()) }
    }

    override fun stopHid() {
        if (hidId != 0) runCatching { service?.kill(hidId) }
        hidId = 0
    }

    override fun push(path: String, bytes: ByteArray) {
        remote { it.push(path, bytes) }
    }

    override fun startEvGrab(command: String, onLine: (String) -> Unit) {
        val lines = LineSplitter(onLine)
        grabId = remote {
            it.spawn(command, object : IShellCallback.Stub() {
                override fun onOutput(text: String) = lines.feed(text)
                override fun onExit(code: Int) = Unit
            })
        }
    }

    override fun writeEvGrab(line: String) {
        remote { it.write(grabId, (line + "\n").toByteArray()) }
    }

    override fun stopEvGrab() {
        if (grabId != 0) runCatching { service?.kill(grabId) }
        grabId = 0
    }

    override fun close() {
        closing = true
        stopEvGrab()
        stopHid()
        conn?.let { runCatching { Shizuku.unbindUserService(args(context), it, true) } }
        conn = null
        service = null
    }

    private fun <T> remote(block: (IShellService) -> T): T {
        val s = service ?: throw IOException("Shizuku service is not connected")
        try {
            return block(s)
        } catch (e: android.os.RemoteException) {
            throw IOException(e.message ?: "Shizuku call failed", e)
        }
    }

    companion object {
        const val PACKAGE = "moe.shizuku.privileged.api"

        /** Shizuku (or Sui) is running and its binder reached this app. */
        fun available(): Boolean = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)

        fun granted(): Boolean =
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

        fun installed(context: Context): Boolean =
            runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess

        private fun args(context: Context) =
            Shizuku.UserServiceArgs(ComponentName(context.packageName, ShellService::class.java.name))
                .processNameSuffix("shell")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE)
                .daemon(false)
    }
}
