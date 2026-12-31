package app.dpadmouse

import app.dpadmouse.data.KeySlot
import app.dpadmouse.data.MouseStatus
import app.dpadmouse.ui.InputField
import app.dpadmouse.ui.MainViewModel
import app.dpadmouse.ui.Page
import app.dpadmouse.ui.SetupStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Assert.assertFalse
import app.dpadmouse.service.RemoteDevices
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val settings = FakeSettingsRepository()
    private val mouse = FakeMouseRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        MainViewModel(settings, mouse, FakeUpdateRepository(), FakeLogRepository()) { "KEY_$it" }

    @Test
    fun firstRunOpensSetup() {
        assertEquals(listOf(Page.SETUP), viewModel().uiState.value.backStack)
    }

    @Test
    fun connectingDuringSetupMovesToOperatingMode() {
        val vm = viewModel()
        vm.pickAdb()
        mouse.update(MouseStatus(state = MouseHub.State.CONNECTED))
        assertEquals(SetupStep.MODE, vm.uiState.value.setup.step)
        assertTrue(settings.setupDone)
    }

    @Test
    fun backLeavesSetupOneStepAtATime() {
        settings.setupDone = true
        val vm = viewModel()
        vm.openSetup()
        vm.pickAdb()
        vm.back()
        assertEquals(SetupStep.CHOOSE, vm.uiState.value.setup.step)
        vm.back()
        assertEquals(listOf(Page.MAIN), vm.uiState.value.backStack)
    }

    @Test
    fun pairingWithoutPortShowsMessage() {
        val vm = viewModel()
        vm.submitInput(InputField.PAIR_CODE, "123456")
        vm.pair()
        assertNotNull(vm.uiState.value.message)
        assertTrue(mouse.paired.isEmpty())
        vm.onMessageShown()
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun codeAndPortStartPairing() {
        val vm = viewModel()
        vm.submitInput(InputField.PAIR_PORT, "37000")
        vm.submitInput(InputField.PAIR_CODE, "123456")
        assertEquals(listOf("123456" to 37000), mouse.paired)
    }

    @Test
    fun protectedKeyIsNotMappedInGrabMode() {
        settings.grabOnly = true
        settings.protectedKeys += 4
        viewModel().learnKey(KeySlot.LEFT_CLICK, 4, 158, null)
        assertEquals(0, settings.key(KeySlot.LEFT_CLICK))
    }

    @Test
    fun okCannotBeTheOnOffKey() {
        viewModel().learnKey(KeySlot.TOGGLE, 23, 353, null)
        assertEquals(0, settings.key(KeySlot.TOGGLE))
    }

    @Test
    fun aKeyMovesToItsNewAction() {
        settings.setKey(KeySlot.LEFT_CLICK, 23)
        viewModel().learnKey(KeySlot.RIGHT_CLICK, 23, 353, null)
        assertEquals(0, settings.key(KeySlot.LEFT_CLICK))
        assertEquals(23, settings.key(KeySlot.RIGHT_CLICK))
    }

    @Test
    fun virtualKeyboardsAreNeverGrabbed() {
        assertFalse(RemoteDevices.isUsable("Virtual"))
        assertFalse(RemoteDevices.isUsable("DpadMouse Virtual Mouse Consumer Control"))
        assertTrue(RemoteDevices.isUsable("MStar Smart TV IR Receiver"))
    }
}
