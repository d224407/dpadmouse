package app.dpadmouse

import app.dpadmouse.data.MouseStatus

enum class CheckId { SHELL, KEYS, BACKGROUND, TOGGLE }

class Check(val id: CheckId, val ok: Boolean, val title: String, val desc: String)

/** What the app needs to work fully, and which of it is in place. */
object Readiness {
    fun evaluate(
        status: MouseStatus,
        grabOnly: Boolean,
        hasGrabDevices: Boolean,
        toggleSet: Boolean,
        toggleName: String
    ): List<Check> {
        val connected = status.state == MouseHub.State.CONNECTED

        val shell = Check(
            CheckId.SHELL, connected, Strings.checkShell,
            when {
                connected -> Strings.checkShellOk(status.backendLabel)
                status.state == MouseHub.State.CONNECTING -> Strings.statusConnecting
                status.needsPairing -> Strings.pairingRequired
                else -> status.lastError ?: Strings.statusDisconnected
            }
        )

        val keys = if (grabOnly) {
            val running = status.grabRunning
            Check(
                CheckId.KEYS, running, Strings.checkKeys,
                when {
                    running -> Strings.grabRunning
                    !hasGrabDevices -> Strings.mapKeyFirst
                    else -> Strings.grabNotRunning
                }
            )
        } else {
            val active = status.serviceActive
            val ready = active || status.canWriteSecure
            Check(
                CheckId.KEYS, ready, Strings.checkKeys,
                when {
                    active -> Strings.a11yRunning
                    ready -> Strings.a11yReady
                    else -> Strings.a11yNeedsGrant
                }
            )
        }

        val background = status.backgroundAllowed
        return listOf(
            shell,
            keys,
            Check(CheckId.BACKGROUND, background, Strings.checkBackground, if (background) Strings.backgroundOk else Strings.backgroundNo),
            Check(CheckId.TOGGLE, toggleSet, Strings.checkToggle, if (toggleSet) toggleName else Strings.toggleNotSet)
        )
    }
}
