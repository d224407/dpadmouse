package app.dpadmouse.shell

import java.io.IOException

/** [needsPairing]: wireless debugging was found but this app is not paired with it yet. */
class AdbSetupException(message: String, val needsPairing: Boolean = false, cause: Throwable? = null) :
    IOException(message, cause)
