package app.dpadmouse.shell

import java.io.IOException

/** How the local adbd is reached. AUTO tries plain TCP first, then wireless debugging (TLS). */
enum class AdbMode { AUTO, TCP, TLS }

/** [needsPairing]: wireless debugging was found but this app is not paired with it yet. */
class AdbSetupException(message: String, val needsPairing: Boolean = false, cause: Throwable? = null) :
    IOException(message, cause)
