package app.dpadmouse.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// The generation build has its own application id, so the installed app and its data stay untouched.
private const val DEFAULT_PACKAGE = "app.dpadmouse.profile"
private const val ACTIVITY = "app.dpadmouse.MainActivity"
private const val TIMEOUT_MS = 3_000L
private const val ITERATIONS = 8
private const val FOCUS_STEPS = 14

// Labels from strings.xml; the app follows the device language (English or Vietnamese).
private val SKIP = Pattern.compile("Skip|B\\u1ECF qua")
private val HOME = Pattern.compile("Home|Trang ch\\u00EDnh")
private val KEYS = Pattern.compile("Keys|G\\u00E1n ph\\u00EDm")
private val SETTINGS = Pattern.compile("Settings|C\\u00E0i \\u0111\\u1EB7t")
private val LEFT_CLICK = Pattern.compile("Left click|Click tr\\u00E1i")
private val MODE = Pattern.compile("Operating mode|Ch\\u1EBF \\u0111\\u1ED9 ho\\u1EA1t \\u0111\\u1ED9ng")
private val LANGUAGE = Pattern.compile("(Language|Ng\\u00F4n ng\\u1EEF): .*")
private val CONNECTION = Pattern.compile("Connection|K\\u1EBFt n\\u1ED1i")
private val ADB = Pattern.compile("ADB")

/**
 * Covers what the UI can reach without shell access. The key, cursor and shell paths need a live
 * session, so they have hand-written rules in app/src/main/baseline-prof.txt.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    private val packageName =
        InstrumentationRegistry.getArguments().getString("targetAppId") ?: DEFAULT_PACKAGE

    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    // Done outside the measured blocks, so the startup profile holds a normal launch only.
    @Before
    fun finishSetup() {
        // Guards the pm clear in firstRun() against wiping a real install.
        check(packageName.endsWith(".profile")) { "Refusing to drive $packageName" }
        device.executeShellCommand("am start -W -n $packageName/$ACTIVITY")
        device.skipSetup()
        device.executeShellCommand("am force-stop $packageName")
    }

    @Test
    fun startup() = rule.collect(packageName = packageName, includeInStartupProfile = true) {
        launch()
    }

    @Test
    fun firstRun() = rule.collect(packageName = packageName, maxIterations = ITERATIONS) {
        device.executeShellCommand("pm clear $packageName")
        pressHome()
        startActivityAndWait()
        device.skipSetup()
    }

    // Phone layout: bottom bar.
    @Test
    fun browse() = rule.collect(packageName = packageName, maxIterations = ITERATIONS) {
        launch()
        visitPages()
    }

    // TV and tablet layout: navigation rail and wider sizes.
    @Test
    fun browseLandscape() {
        device.setOrientationLeft()
        try {
            rule.collect(packageName = packageName, maxIterations = ITERATIONS) {
                launch()
                visitPages()
            }
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }

    private fun MacrobenchmarkScope.launch() {
        pressHome()
        startActivityAndWait()
        device.skipSetup()
    }

    private fun MacrobenchmarkScope.visitPages() {
        // Home: D-pad focus, sliders, then the connection pages.
        device.moveFocus()
        device.open(CONNECTION)
        device.open(ADB)
        device.returnHome()

        device.open(KEYS)
        device.moveFocus()
        device.open(LEFT_CLICK)
        device.goBack()

        device.open(SETTINGS)
        device.moveFocus()
        device.open(MODE)
        device.goBack()
        device.open(LANGUAGE)
        device.goBack()

        device.open(HOME)
    }

    // The two setup steps only show until they have been skipped once.
    private fun UiDevice.skipSetup() {
        repeat(2) {
            if (wait(Until.hasObject(By.text(HOME)), TIMEOUT_MS)) return
            checkNotNull(findScrolling(SKIP)) { "Skip button not found" }.click()
            waitForIdle()
        }
        check(wait(Until.hasObject(By.text(HOME)), TIMEOUT_MS)) { "Home tab not found" }
    }

    // Left then right leaves a slider's value unchanged and visits the navigation rail elsewhere.
    private fun UiDevice.moveFocus() {
        repeat(FOCUS_STEPS) {
            pressDPadDown()
            pressDPadLeft()
            pressDPadRight()
        }
        repeat(FOCUS_STEPS) { pressDPadUp() }
        waitForIdle()
    }

    private fun UiDevice.open(label: Pattern) {
        checkNotNull(findScrolling(label)) { "Not found: $label" }.click()
        waitForIdle()
    }

    private fun UiDevice.goBack() {
        pressBack()
        waitForIdle()
    }

    // The tabs are hidden on sub-pages. Checking first avoids pressing Back out of the app.
    private fun UiDevice.returnHome() {
        repeat(3) {
            if (wait(Until.hasObject(By.text(HOME)), TIMEOUT_MS)) return
            goBack()
        }
    }

    // Looks down the page first, then back up, as D-pad moves leave the scroll position anywhere.
    private fun UiDevice.findScrolling(label: Pattern): UiObject2? {
        wait(Until.findObject(By.text(label)), TIMEOUT_MS)?.let { return it }
        for (up in listOf(true, false)) {
            repeat(5) {
                swipeVertically(up)
                findObject(By.text(label))?.let { return it }
            }
        }
        return null
    }

    private fun UiDevice.swipeVertically(up: Boolean) {
        val x = displayWidth / 2
        val low = displayHeight * 7 / 10
        val high = displayHeight * 3 / 10
        swipe(x, if (up) low else high, x, if (up) high else low, 20)
        waitForIdle()
    }
}
