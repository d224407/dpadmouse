package app.dpadmouse.shell

import android.content.Context
import android.os.Build
import java.io.IOException
import java.security.MessageDigest

/** Puts a native helper (assets/<name>/<abi>, built by tools/build-native.sh) on the device. */
object HelperInstaller {
    /** Copies the helper for this device's ABI to /data/local/tmp (once per build) and returns its path. */
    fun install(context: Context, shell: ShellBackend, name: String): String {
        val have = context.assets.list(name)?.toSet().orEmpty()
        val abi = Build.SUPPORTED_ABIS.firstOrNull { it in have }
            ?: throw IOException("$name helper missing (run tools/build-native.sh)")
        val bytes = context.assets.open("$name/$abi").use { it.readBytes() }
        val hash = MessageDigest.getInstance("MD5").digest(bytes).take(4).joinToString("") { "%02x".format(it) }
        val remote = "/data/local/tmp/dpadmouse-$name-$hash"
        if (!shell.exec("[ -x $remote ] && echo Y").contains("Y")) {
            // Pushed over the shell channel: app-private and shared storage are unreadable or blocked for the shell on some ROMs.
            shell.exec("rm -f /data/local/tmp/dpadmouse-$name-*")
            shell.push(remote, bytes)
            val out = shell.exec("chmod 755 $remote && echo Y")
            if (!out.contains("Y")) throw IOException("Helper install failed: ${out.trim()}")
        }
        return remote
    }
}
