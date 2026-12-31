package app.dpadmouse.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import app.dpadmouse.BuildConfig
import app.dpadmouse.DLog
import app.dpadmouse.MouseHub

/**
 * Intercepts controller keys (flagRequestFilterKeyEvents). While mouse mode is ON:
 *   arrows = move, OK/Enter = left click, mapped keys = right click / scroll.
 * The mouse on/off key is always captured, even while the mouse is off.
 */
class MouseAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        DLog.i("Accessibility service connected")
        MouseHub.attachService()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        MouseHub.engine?.releaseAll()
    }

    override fun onDestroy() {
        instance = null
        MouseHub.detachService()
        super.onDestroy()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        DLog.i("Accessibility service unbound")
        instance = null
        MouseHub.detachService()
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Mapping a key: release all keys to the dialog (including the mouse on/off key).
        if (MouseHub.learningKeys || MouseHub.prefs.grabOnly) return false
        if (MouseHub.isReplay(event)) return false

        val prefs = MouseHub.prefs
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val first = down && event.repeatCount == 0

        if (BuildConfig.DEBUG) {
            DLog.d(
                "key ${KeyEvent.keyCodeToString(code)} ${if (down) "DOWN" else "UP"} " +
                    "rep=${event.repeatCount} dev=${event.deviceId} mouse=${MouseHub.mouseModeOn}"
            )
        }

        return KeyRouter.handle(prefs, code, down, first)
    }

    companion object {
        @Volatile private var instance: MouseAccessibilityService? = null

        /** Runs [keyCode] as an instant system action; false if there is none or the service is not bound. */
        fun perform(keyCode: Int): Boolean {
            val action = when {
                keyCode == KeyEvent.KEYCODE_BACK -> GLOBAL_ACTION_BACK
                keyCode == KeyEvent.KEYCODE_HOME -> GLOBAL_ACTION_HOME
                keyCode == KeyEvent.KEYCODE_APP_SWITCH -> GLOBAL_ACTION_RECENTS
                keyCode == KeyEvent.KEYCODE_SYSRQ && Build.VERSION.SDK_INT >= 28 -> GLOBAL_ACTION_TAKE_SCREENSHOT
                else -> return false
            }
            return instance?.performGlobalAction(action) == true
        }
    }
}
