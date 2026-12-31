package app.dpadmouse.service

import android.view.InputDevice
import android.view.KeyEvent

/** Picks the input devices the EVIOCGRAB helper may grab. */
object RemoteDevices {
    /**
     * Android reports some keys (media keys, injected ones) as coming from its "Virtual" keyboard,
     * which has no /dev/input node. Our own virtual mouse must never be grabbed either.
     */
    fun isUsable(name: String) = name != "Virtual" && !name.startsWith("dpadmouse", ignoreCase = true)

    /** The learned remotes; without a usable one, every present device with the on/off or Up key. */
    fun resolve(saved: Set<String>, toggleKey: Int): List<String> {
        val learned = saved.filter(::isUsable)
        if (learned.isNotEmpty()) return learned.sorted()
        return InputDevice.getDeviceIds().toList()
            .mapNotNull { InputDevice.getDevice(it) }
            .filter { device ->
                !device.isVirtual && isUsable(device.name) &&
                    device.hasKeys(toggleKey, KeyEvent.KEYCODE_DPAD_UP).any { it }
            }
            .map { it.name }.distinct().sorted().take(MAX_DEVICES)
    }

    private const val MAX_DEVICES = 8 // MAX_ALLOW in native/evgrab.c
}
