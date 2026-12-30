package app.dpadmouse.service

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.dpadmouse.DLog
import app.dpadmouse.MouseHub
import app.dpadmouse.Prefs

/**
 * Experimental: reads the wireless debugging pairing dialog and pairs with it. Kept apart from the key
 * service so that one never needs screen content, and turns itself off after one use or a timeout.
 */
class PairingReaderService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { disableSelf() }
    private var done = false

    override fun onServiceConnected() {
        done = false
        handler.postDelayed(timeout, TIMEOUT_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (done || MouseHub.pairing) return
        // Vendors ship their own settings packages, so match by name instead of a fixed list.
        if (event.packageName?.contains("settings", ignoreCase = true) != true) return
        val roots = windows.mapNotNull { it.root } + listOfNotNull(rootInActiveWindow)
        val info = roots.firstNotNullOfOrNull { root ->
            parsePairing(mutableListOf<String>().also { collect(root, it, 0) })
        } ?: return
        done = true
        DLog.i("Pairing dialog found, pairing on port ${info.port}")
        MouseHub.switchMethod(Prefs.METHOD_ADB)
        MouseHub.pair(info.code, info.port)
        disableSelf()
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        node.text?.let { out += it.toString() }
        node.contentDescription?.let { out += it.toString() }
        if (depth >= MAX_DEPTH) return
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collect(it, out, depth + 1) }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        super.onDestroy()
    }

    private companion object {
        const val TIMEOUT_MS = 5 * 60_000L
        const val MAX_DEPTH = 40
    }
}
