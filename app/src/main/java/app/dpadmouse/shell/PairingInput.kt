package app.dpadmouse.shell

/** Validation of what the user types for wireless debugging pairing. */
object PairingInput {
    const val CODE_LENGTH = 6

    fun cleanCode(raw: String): String = raw.filter(Char::isDigit).take(CODE_LENGTH)

    fun cleanPort(raw: String): String = raw.filter(Char::isDigit).take(5)

    fun portOrNull(raw: String): Int? = raw.toIntOrNull()?.takeIf { it in 1..65535 }

    fun isReady(port: String, code: String): Boolean =
        portOrNull(port) != null && code.length == CODE_LENGTH
}
