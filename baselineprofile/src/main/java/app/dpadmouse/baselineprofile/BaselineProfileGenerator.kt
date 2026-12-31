package app.dpadmouse.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PACKAGE = "app.dpadmouse"
private const val TIMEOUT_MS = 3_000L

// Labels from strings.xml; the app follows the device language (English or Vietnamese).
private val SKIP = Pattern.compile("Skip|B\u1ECF qua")
private val HOME = Pattern.compile("Home|Trang ch\u00EDnh")
private val KEYS = Pattern.compile("Keys|G\u00E1n ph\u00EDm")
private val SETTINGS = Pattern.compile("Settings|C\u00E0i \u0111\u1EB7t")

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    // Kept apart so the startup profile only holds what a launch needs.
    @Test
    fun startup() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
    }

    @Test
    fun tabs() = rule.collect(packageName = PACKAGE) {
        pressHome()
        startActivityAndWait()
        skipSetup()
        listOf(KEYS, SETTINGS, HOME).forEach { openTab(it) }
    }

    // The two setup steps only show until they have been skipped once.
    private fun MacrobenchmarkScope.skipSetup() {
        repeat(2) {
            if (device.wait(Until.hasObject(By.text(HOME)), TIMEOUT_MS)) return
            val skip = checkNotNull(findScrolling(SKIP)) { "Skip button not found" }
            skip.click()
            device.waitForIdle()
        }
    }

    private fun MacrobenchmarkScope.openTab(label: Pattern) {
        val tab = device.wait(Until.findObject(By.text(label)), TIMEOUT_MS)
        checkNotNull(tab) { "Tab not found: $label" }.click()
        device.waitForIdle()
        swipe(up = true)
        swipe(up = false)
    }

    private fun MacrobenchmarkScope.findScrolling(label: Pattern): UiObject2? {
        repeat(4) {
            device.wait(Until.findObject(By.text(label)), TIMEOUT_MS)?.let { return it }
            swipe(up = true)
        }
        return null
    }

    private fun MacrobenchmarkScope.swipe(up: Boolean) {
        val x = device.displayWidth / 2
        val low = device.displayHeight * 7 / 10
        val high = device.displayHeight * 3 / 10
        device.swipe(x, if (up) low else high, x, if (up) high else low, 20)
        device.waitForIdle()
    }
}
