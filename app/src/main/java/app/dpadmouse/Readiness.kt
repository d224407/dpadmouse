package app.dpadmouse

import android.view.KeyEvent

enum class CheckId { SHELL, KEYS, BACKGROUND, TOGGLE }

class Check(val id: CheckId, val ok: Boolean, val title: String, val desc: String)

/** What the app needs to work fully, and which of it is in place. */
object Readiness {
    fun evaluate(toggleName: String): List<Check> {
        val prefs = MouseHub.prefs
        val connected = MouseHub.state == MouseHub.State.CONNECTED

        val shell = Check(
            CheckId.SHELL, connected, Strings.checkShell,
            when {
                connected -> Strings.checkShellOk(MouseHub.backendLabel)
                MouseHub.state == MouseHub.State.CONNECTING -> Strings.statusConnecting
                MouseHub.needsPairing -> Strings.pairingRequired
                else -> MouseHub.lastError ?: Strings.statusDisconnected
            }
        )

        val keys = if (prefs.grabOnly) {
            val running = MouseHub.grab != null
            Check(
                CheckId.KEYS, running, Strings.checkKeys,
                when {
                    running -> Strings.grabRunning
                    prefs.grabDevices().isEmpty() -> Strings.mapKeyFirst
                    else -> Strings.grabNotRunning
                }
            )
        } else {
            val active = MouseHub.serviceActive()
            val ready = active || MouseHub.canWriteSecure()
            Check(
                CheckId.KEYS, ready, Strings.checkKeys,
                when {
                    active -> Strings.a11yRunning
                    ready -> Strings.a11yReady
                    else -> Strings.a11yNeedsGrant
                }
            )
        }

        val background = MouseHub.backgroundAllowed()
        val toggleSet = prefs.toggleKey != KeyEvent.KEYCODE_UNKNOWN
        return listOf(
            shell,
            keys,
            Check(CheckId.BACKGROUND, background, Strings.checkBackground, if (background) Strings.backgroundOk else Strings.backgroundNo),
            Check(CheckId.TOGGLE, toggleSet, Strings.checkToggle, if (toggleSet) toggleName else Strings.toggleNotSet)
        )
    }
}
