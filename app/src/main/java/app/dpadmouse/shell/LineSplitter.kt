package app.dpadmouse.shell

/** Turns arbitrary text chunks into complete lines (blank lines dropped). Single reader thread only. */
class LineSplitter(private val onLine: (String) -> Unit) {
    private val pending = StringBuilder()

    fun feed(text: String) {
        pending.append(text)
        var i = pending.indexOf("\n")
        while (i >= 0) {
            val line = pending.substring(0, i).trim()
            pending.delete(0, i + 1)
            if (line.isNotEmpty()) onLine(line)
            i = pending.indexOf("\n")
        }
    }
}
