package app.dpadmouse.shell

import java.io.Closeable
import java.io.IOException

/** Progress of [ShellBackend.connect], shown while connecting. */
enum class ShellPhase { DETECTING, CONNECTING, ALLOW }

/** The device wants this app paired first (wireless debugging); [port] is the TLS port that refused us. */
class NeedsPairing(val port: Int) : IOException("Pairing required")

/** A channel for running commands with shell permission: local ADB (adb-kt) or Shizuku. */
interface ShellBackend : Closeable {
    val label: String
    val isConnected: Boolean

    /** stdout/stderr of the uhid helper (per line, READY excluded). */
    var onHidOutput: ((String) -> Unit)?

    /** Called when the connection is lost unexpectedly. */
    var onDisconnected: (() -> Unit)?

    /** Called while [connect] makes progress. */
    var onPhase: ((ShellPhase) -> Unit)?

    @Throws(IOException::class)
    fun connect()

    /** Runs a command, returning stdout+stderr. */
    @Throws(IOException::class)
    fun exec(command: String, timeoutMs: Long = 10_000): String

    /** Runs the uhid helper ([command]) and waits until it reports READY; throws if it fails. */
    @Throws(IOException::class)
    fun startHid(command: String)

    /** Writes a report line to the helper's stdin (appends '\n' automatically). */
    @Throws(IOException::class)
    fun writeHid(data: String)

    fun stopHid()

    /** Writes [bytes] to [path] on the device (as the shell user), executable. */
    @Throws(IOException::class)
    fun push(path: String, bytes: ByteArray)

    /** Starts a long-lived native helper; each stdout line goes to [onLine] (reader thread: never write from it). */
    @Throws(IOException::class)
    fun startEvGrab(command: String, onLine: (String) -> Unit)

    @Throws(IOException::class)
    fun writeEvGrab(line: String)

    fun stopEvGrab()
}
