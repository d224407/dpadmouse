package app.dpadmouse.service

private val ADDRESS = Regex("""(?:\d{1,3}\.){3}\d{1,3}:(\d{1,5})""")
private val CODE = Regex("""(?<![\d.:])\d{6}(?![\d.:])""")

data class PairingInfo(val code: String, val port: Int)

/**
 * Finds the pairing code and port among the texts of one window. Both must be present and unambiguous:
 * the wireless debugging screen behind the pairing dialog shows only the connect address.
 */
fun parsePairing(texts: List<String>): PairingInfo? {
    val port = texts.flatMap { text -> ADDRESS.findAll(text).map { it.groupValues[1].toInt() } }
        .distinct().singleOrNull()?.takeIf { it in 1..65535 } ?: return null
    val code = texts.flatMap { text -> CODE.findAll(ADDRESS.replace(text, " ")).map { it.value } }
        .distinct().singleOrNull() ?: return null
    return PairingInfo(code, port)
}
