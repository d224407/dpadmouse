package app.dpadmouse.data

import android.content.Context
import app.dpadmouse.Prefs
import app.dpadmouse.Updater

interface UpdateRepository {
    /** Version of a newer release, if one is known and updates are enabled. */
    fun pendingVersion(): String?
    fun check(onChange: () -> Unit)
    fun install(onError: (String) -> Unit)
    fun setEnabled(enabled: Boolean, onChange: () -> Unit)
}

class DefaultUpdateRepository(private val context: Context, private val prefs: Prefs) : UpdateRepository {
    override fun pendingVersion() = if (prefs.autoUpdate) Updater.pending(prefs)?.version else null

    override fun check(onChange: () -> Unit) = Updater.check(prefs, onChange)

    override fun install(onError: (String) -> Unit) {
        val release = Updater.pending(prefs) ?: return
        Updater.install(context, release, onError)
    }

    override fun setEnabled(enabled: Boolean, onChange: () -> Unit) {
        prefs.autoUpdate = enabled
        if (enabled) {
            Updater.resetThrottle()
            Updater.check(prefs, onChange)
        } else {
            prefs.pendingUpdate = ""
        }
    }
}
