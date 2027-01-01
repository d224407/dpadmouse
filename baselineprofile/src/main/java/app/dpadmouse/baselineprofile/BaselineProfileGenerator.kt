package app.dpadmouse.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val APP = "app.dpadmouse.profile"
private const val DRIVER = "app.dpadmouse.profileonly.ReplayActivity"
private const val TIMEOUT = 12_000L
private const val CONNECT_TIMEOUT = 45_000L
private const val ITERATIONS = 8

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before
    fun prepare() {
        val target = InstrumentationRegistry.getArguments().getString("targetAppId") ?: APP
        check(target == APP) { "Unexpected profile target: $target" }
        // Only the disposable profile app is reset. Never clear the release app.
        check(device.executeShellCommand("pm clear $APP").trim() == "Success")
        runDriver("prepare")
        device.executeShellCommand("am force-stop $APP")
    }

    @Test
    fun startup() = rule.collect(
        packageName = APP, includeInStartupProfile = true, maxIterations = ITERATIONS
    ) { launchHome() }

    @Test
    fun homeDpad() = collectHome()

    @Test
    fun homeLandscape() {
        // Keep an already-landscape TV in its native orientation.
        if (device.displayWidth >= device.displayHeight) {
            collectHome()
            return
        }
        try {
            device.setOrientationLeft()
            device.waitForIdle()
            collectHome(landscape = true)
        } finally {
            try { device.setOrientationNatural() } finally { device.unfreezeRotation() }
        }
    }

    private fun collectHome(landscape: Boolean = false) = rule.collect(packageName = APP, includeInStartupProfile = false, maxIterations = ITERATIONS) {
        launchHome()
        // Checked with the app in front: a portrait-only launcher keeps the screen upright.
        check(!landscape || device.displayWidth >= device.displayHeight) { "Landscape rotation failed" }
        // No OK, Back, external screens or popup labels. Visit focus, scrolling and sliders.
        repeat(12) { device.pressDPadDown() }
        repeat(12) { device.pressDPadUp() }
        repeat(6) {
            device.pressDPadDown()
            device.pressDPadLeft()
            device.pressDPadRight()
        }
        device.waitForIdle()
        expectHome()
    }

    private fun MacrobenchmarkScope.launchHome() {
        pressHome()
        startActivityAndWait()
        expectHome()
    }

    private fun expectHome() {
        check(device.wait(Until.hasObject(By.res("tab_MAIN").pkg(APP)), TIMEOUT)) {
            "Home not visible in $APP, foreground=${device.currentPackageName}"
        }
    }

    @Test
    fun mousePipeline() = rule.collect(packageName = APP, includeInStartupProfile = false, maxIterations = ITERATIONS) {
        pressHome()
        runDriver("mouse")
    }

    // The first launch as a user sees it: setup, a real ADB connection, then home.
    @Test
    fun firstConnect() {
        val port = device.executeShellCommand("getprop service.adb.tcp.port").trim().toIntOrNull()
        check(port != null && port > 0) { "adbd has no TCP port: run tools/baseline_profile.py" }
        try {
            rule.collect(packageName = APP, includeInStartupProfile = false, maxIterations = ITERATIONS) {
                // A new key every time, so pairing with adbd is part of the profile.
                check(device.executeShellCommand("pm clear $APP").trim() == "Success")
                removeHelpers()
                pressHome()
                startActivityAndWait()
                click("setup_adb")
                // Absent when adbd does not authenticate. "Always allow" stays unticked.
                device.wait(Until.findObject(By.res("android", "button1")), TIMEOUT)?.click()
                check(device.wait(Until.hasObject(By.res("setup_mode").pkg(APP)), CONNECT_TIMEOUT)) {
                    "ADB did not connect, foreground=${device.currentPackageName}"
                }
                click("setup_skip")
                expectHome()
            }
        } finally {
            device.executeShellCommand("am force-stop $APP")
            device.executeShellCommand("cmd deviceidle whitelist -$APP")
        }
    }

    private fun click(tag: String) {
        checkNotNull(device.wait(Until.findObject(By.res(tag).pkg(APP)), TIMEOUT)) { "Not found: $tag" }.click()
        device.waitForIdle()
    }

    // The app pushes its helper only when it is missing. No globs: there is no shell here.
    private fun removeHelpers() {
        device.executeShellCommand("ls /data/local/tmp").lines()
            .filter { it.startsWith("dpadmouse-") }
            .forEach { device.executeShellCommand("rm -f /data/local/tmp/$it") }
    }

    private fun runDriver(mode: String) {
        // Unique status prevents a previous iteration from satisfying this wait.
        val token = java.lang.Long.toHexString(System.nanoTime())
        val result = device.executeShellCommand(
            "am start -W -f 0x10008000 -n $APP/$DRIVER --es mode $mode --es token $token"
        )
        if ("Error:" in result || "Error type" in result || "Exception" in result) {
            val apk = device.executeShellCommand("pm path $APP").trim()
            val resolved = device.executeShellCommand(
                "cmd package resolve-activity --brief -n $APP/$DRIVER"
            ).trim()
            error("Cannot start $mode: $result; installed=$apk; resolved=$resolved")
        }
        val status = device.wait(
            Until.findObject(By.pkg(APP).text(Pattern.compile("BP-$token-(OK|FAIL.*)"))), TIMEOUT
        )?.text
        check(status == "BP-$token-OK") { "Profile $mode: ${status ?: "timeout"} ($result)" }
    }
}
