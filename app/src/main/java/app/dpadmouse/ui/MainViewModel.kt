package app.dpadmouse.ui

import android.view.KeyEvent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dpadmouse.CheckId
import app.dpadmouse.MouseHub
import app.dpadmouse.Prefs
import app.dpadmouse.Readiness
import app.dpadmouse.Strings
import app.dpadmouse.service.RemoteDevices
import app.dpadmouse.data.DefaultLogRepository
import app.dpadmouse.data.DefaultMouseRepository
import app.dpadmouse.data.DefaultSettingsRepository
import app.dpadmouse.data.DefaultUpdateRepository
import app.dpadmouse.data.KeySlot
import app.dpadmouse.data.LogRepository
import app.dpadmouse.data.MouseRepository
import app.dpadmouse.data.MouseStatus
import app.dpadmouse.data.SettingsRepository
import app.dpadmouse.data.UpdateRepository
import app.dpadmouse.shell.ShellPhase
import app.dpadmouse.shell.ShizukuLink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class Page { MAIN, SETUP, KEYS, SETTINGS, LOG }

enum class InputField { PAIR_CODE, PAIR_PORT, HOST, PORT }

sealed interface DialogState {
    data object Language : DialogState
    data object Mode : DialogState
    data class Input(val field: InputField, val initial: String) : DialogState
    data class Learn(val slot: KeySlot) : DialogState
    data object Whitelist : DialogState
    data object WhitelistLearn : DialogState
}

class UiState(
    val backStack: List<Page>,
    val main: MainState,
    val setup: SetupState,
    val firstRun: Boolean,
    val keys: List<KeySlotUi>,
    val whitelist: List<Pair<Int, String>>,
    val logLines: List<LogLine>,
    val logFilter: Char?,
    val language: String,
    val dialog: DialogState?,
    /** Shown once, then cleared with [MainViewModel.onMessageShown]. */
    val message: String?
)

class MainViewModel(
    private val settings: SettingsRepository,
    private val mouse: MouseRepository,
    private val updates: UpdateRepository,
    private val logs: LogRepository,
    private val androidKeyName: (Int) -> String
) : ViewModel() {

    private var backStack = listOf(if (settings.setupDone) Page.MAIN else Page.SETUP)
    private var step = SetupStep.CHOOSE
    private var pairCode = ""
    private var pairPortManual = 0
    private var dialog: DialogState? = null
    private var logFilter: Char? = null
    private var message: String? = null
    private var lastShizuku: ShizukuLink.State? = null
    private var watchingPairing = false

    private val _uiState: MutableStateFlow<UiState>
    val uiState: StateFlow<UiState>

    init {
        Strings.lang = settings.language
        _uiState = MutableStateFlow(build(mouse.status()))
        uiState = _uiState.asStateFlow()
        viewModelScope.launch { mouse.changes.collect { refresh() } }
        viewModelScope.launch { logs.changes.collect { refresh() } }
    }

    fun onStart() {
        refresh()
        if (settings.setupDone && mouse.status().state == MouseHub.State.DISCONNECTED) mouse.connect(quiet = true)
        updates.check(::refresh)
    }

    override fun onCleared() {
        if (watchingPairing) mouse.watchPairing(false)
    }

    // ------------------------------------------------------------------ navigation

    fun openSetup() {
        step = SetupStep.CHOOSE
        open(Page.SETUP)
    }

    fun openKeys() = open(Page.KEYS)

    fun selectTab(page: Page) {
        backStack = if (page == Page.MAIN) listOf(Page.MAIN) else listOf(Page.MAIN, page)
        refresh()
    }

    fun openLog() = open(Page.LOG)

    private fun open(page: Page) {
        backStack = listOf(Page.MAIN, page)
        refresh()
    }

    fun back() {
        if (backStack.last() == Page.SETUP) return setupBack()
        if (backStack.size > 1) backStack = backStack.dropLast(1)
        refresh()
    }

    // ------------------------------------------------------------------ home

    fun onMasterClick() {
        val status = mouse.status()
        when {
            status.state == MouseHub.State.CONNECTING -> Unit
            // ON but key capture is dead: repair it instead of switching OFF.
            status.mouseOn && !keysReady(status) -> {
                if (!settings.grabOnly) message = Strings.a11yEnablingToast
                mouse.setMouseMode(true)
            }
            status.mouseOn -> mouse.setMouseMode(false)
            status.state == MouseHub.State.CONNECTED -> mouse.setMouseMode(true)
            else -> mouse.toggle()
        }
        refresh()
    }

    /** Selecting a check that is not ticked tries to fix it. */
    fun onCheck(index: Int) {
        val status = mouse.status()
        val check = checks(status).getOrNull(index) ?: return
        val connected = status.state == MouseHub.State.CONNECTED
        when (check.id) {
            CheckId.SHELL -> if (status.needsPairing || !settings.setupDone) openSetup() else mouse.connect()
            CheckId.KEYS -> when {
                settings.grabOnly && !settings.hasGrabDevices() -> openKeys()
                !connected -> mouse.connect()
                settings.grabOnly -> mouse.refreshGrabKeys()
                !keysReady(status) -> {
                    message = Strings.a11yEnablingToast
                    mouse.enableAccessibility { show("${Strings.diagnoseErrorPrefix}$it") }
                }
            }
            CheckId.BACKGROUND -> if (connected) mouse.allowBackground(::refresh) else mouse.connect()
            CheckId.TOGGLE -> openKeys()
        }
        refresh()
    }

    fun setSensitivity(value: Int) {
        settings.sensitivity = value
        refresh()
    }

    fun stepSensitivity(delta: Int) = setSensitivity(settings.sensitivity + delta)

    fun setAcceleration(value: Int) {
        settings.acceleration = value
        refresh()
    }

    fun stepAcceleration(delta: Int) = setAcceleration(settings.acceleration + delta)

    fun setScrollSpeed(value: Int) {
        settings.scrollSpeed = value
        refresh()
    }

    fun stepScrollSpeed(delta: Int) = setScrollSpeed(settings.scrollSpeed + delta)

    fun setLanguage(code: String) {
        settings.language = code
        Strings.lang = code
        dialog = null
        refresh()
    }

    fun setGrabOnly(on: Boolean) {
        mouse.setGrabOnly(on)
        dialog = null
        refresh()
    }

    fun toggleHoldToToggle() {
        settings.holdToToggle = !settings.holdToToggle
        refresh()
    }

    fun toggleAutoUpdate() {
        updates.setEnabled(!settings.autoUpdate, ::refresh)
        refresh()
    }

    fun installUpdate() {
        if (updates.pendingVersion() == null) return
        updates.install { show(Strings.updateFailed(it)) }
        show(Strings.updateDownloading)
    }

    fun nudge(dx: Int, dy: Int) {
        if (!mouse.nudge(dx, dy)) show(Strings.notConnectedToast)
    }

    fun testClick() {
        if (!mouse.testClick()) show(Strings.notConnectedToast)
    }

    fun diagnose() = mouse.diagnose { ok ->
        show(if (ok) Strings.diagnosticsSaved else Strings.diagnosticsFailed)
    }

    // ------------------------------------------------------------------ setup

    fun setupBack() {
        when {
            step == SetupStep.MODE && settings.setupDone -> finishSetup()
            step != SetupStep.CHOOSE -> step = SetupStep.CHOOSE
            settings.setupDone -> backStack = listOf(Page.MAIN)
        }
        refresh()
    }

    fun skipStep() {
        if (step == SetupStep.MODE) finishSetup() else step = SetupStep.MODE
        refresh()
    }

    fun pickMode(grabOnly: Boolean) {
        mouse.setGrabOnly(grabOnly)
        finishSetup()
        refresh()
    }

    private fun finishSetup() {
        settings.setupDone = true
        step = SetupStep.CHOOSE
        backStack = listOf(Page.MAIN)
    }

    fun pickAdb() {
        mouse.switchMethod(Prefs.METHOD_ADB)
        step = SetupStep.ADB
        mouse.connect()
        refresh()
    }

    fun pickShizuku() {
        mouse.switchMethod(Prefs.METHOD_SHIZUKU)
        step = SetupStep.SHIZUKU
        refresh()
    }

    fun retry() {
        if (step != SetupStep.SHIZUKU || mouse.shizukuState() == ShizukuLink.State.READY) mouse.connect()
        refresh()
    }

    fun requestShizukuPermission() = mouse.requestShizukuPermission()

    fun toggleAdbAuto() {
        settings.adbAuto = !settings.adbAuto
        refresh()
    }

    fun toggleAdbTls() {
        settings.adbTls = !settings.adbTls
        refresh()
    }

    fun pair() {
        val port = pairPort(mouse.status())
        if (pairCode.length != 6 || port <= 0) {
            message = Strings.pairInputError
        } else {
            mouse.pair(pairCode, port)
        }
        refresh()
    }

    private fun pairPort(status: MouseStatus) = if (pairPortManual > 0) pairPortManual else status.pairPort

    // ------------------------------------------------------------------ dialogs

    fun showLanguageDialog() = showDialog(DialogState.Language)

    fun showModeDialog() = showDialog(DialogState.Mode)

    fun showWhitelist() = showDialog(DialogState.Whitelist)

    fun showWhitelistLearn() = showDialog(DialogState.WhitelistLearn)

    fun showLearn(index: Int) = showDialog(DialogState.Learn(KeySlot.entries[index]))

    fun dismissDialog() = showDialog(null)

    fun showInput(field: InputField) {
        val initial = when (field) {
            InputField.PAIR_CODE -> pairCode
            InputField.PAIR_PORT -> pairPort(mouse.status()).takeIf { it > 0 }?.toString().orEmpty()
            InputField.HOST -> settings.host
            InputField.PORT -> settings.port.toString()
        }
        showDialog(DialogState.Input(field, initial))
    }

    fun submitInput(field: InputField, value: String) {
        dialog = null
        when (field) {
            InputField.PAIR_CODE -> {
                pairCode = value.filter { it.isDigit() }.take(6)
                if (pairCode.length == 6 && pairPort(mouse.status()) > 0) {
                    pair()
                    return
                }
            }
            InputField.PAIR_PORT -> pairPortManual = value.toIntOrNull()?.takeIf { it in 1..65535 } ?: 0
            InputField.HOST -> settings.host = value.ifEmpty { "127.0.0.1" }
            InputField.PORT -> {
                val port = value.toIntOrNull()
                if (port != null && port in 1..65535) settings.port = port else message = Strings.invalidPortToast
            }
        }
        refresh()
    }

    private fun showDialog(next: DialogState?) {
        dialog = next
        refresh()
    }

    // ------------------------------------------------------------------ keys

    /** While learning, key capture releases every key so the dialog can receive it. */
    fun setLearning(learning: Boolean) {
        mouse.setLearningKeys(learning)
        if (!learning) mouse.refreshGrabKeys()
    }

    fun learnKey(slot: KeySlot, keyCode: Int, scanCode: Int, deviceName: String?) {
        if (settings.grabOnly && settings.isProtected(scanCode, keyCode)) {
            show(Strings.keyProtectedToast(keyName(keyCode)))
            return
        }
        // The on/off key is captured even while the mouse is off: OK there would lock the whole device.
        if (slot == KeySlot.TOGGLE && keyCode in CONFIRM_KEYS) {
            show(Strings.toggleCannotBeOk)
            return
        }
        if (slot != KeySlot.TOGGLE && keyCode == settings.key(KeySlot.TOGGLE)) {
            show(Strings.keyUsedByToggle(keyName(keyCode)))
            return
        }
        // One key, one action: the router would silently ignore the second one.
        KeySlot.entries.filter { it != slot && settings.key(it) == keyCode }
            .forEach { settings.setKey(it, KeyEvent.KEYCODE_UNKNOWN) }
        settings.setKey(slot, keyCode)
        settings.learnScan(scanCode, keyCode)
        // The remote this key came from is the only device EVIOCGRAB may grab.
        deviceName?.removePrefix("dpadmouse-")?.takeIf(RemoteDevices::isUsable)?.let { settings.addGrabDevice(it) }
        dialog = null
        refresh()
    }

    fun unmapKey(slot: KeySlot) {
        settings.setKey(slot, KeyEvent.KEYCODE_UNKNOWN)
        dialog = null
        refresh()
    }

    fun clearKey(index: Int) {
        val slot = KeySlot.entries[index]
        settings.setKey(slot, KeyEvent.KEYCODE_UNKNOWN)
        mouse.refreshGrabKeys() // the helper must stop blocking the cleared key at once
        show(Strings.keyClearedToast(slotText(slot).first))
    }

    fun resetKeys() {
        settings.resetKeys()
        mouse.refreshGrabKeys()
        refresh()
    }

    fun addWhitelist(scanCode: Int, keyCode: Int) {
        settings.addWhitelist(scanCode, keyCode)
        showDialog(DialogState.Whitelist)
    }

    fun removeWhitelist(scanCode: Int) {
        settings.removeWhitelist(scanCode)
        mouse.refreshGrabKeys()
        refresh()
    }

    // ------------------------------------------------------------------ log

    fun setLogFilter(level: Char?) {
        logFilter = level
        refresh()
    }

    fun logText(): String = logs.dump()

    fun clearLog() {
        logs.clear()
        refresh()
    }

    fun onLogCopied() = show(Strings.logCopiedToast)

    fun onMessageShown() {
        message = null
        refresh()
    }

    fun show(text: String) {
        message = text
        refresh()
    }

    // ------------------------------------------------------------------ state

    private fun refresh() {
        var status = mouse.status()
        val onSetup = backStack.last() == Page.SETUP

        // A working connection moves on to the operating mode.
        if (onSetup && (step == SetupStep.ADB || step == SetupStep.SHIZUKU) &&
            status.state == MouseHub.State.CONNECTED
        ) {
            settings.setupDone = true
            step = SetupStep.MODE
        }

        // Shizuku: ask for permission and connect as soon as it is possible, no taps needed.
        val shizuku = if (onSetup && step == SetupStep.SHIZUKU) mouse.shizukuState() else null
        if (shizuku != lastShizuku) {
            lastShizuku = shizuku
            if (shizuku == ShizukuLink.State.READY && status.state == MouseHub.State.DISCONNECTED) {
                mouse.connect()
                status = mouse.status()
            } else if (shizuku == ShizukuLink.State.NEEDS_PERMISSION) {
                mouse.requestShizukuPermission()
            }
        }

        // The pairing port only exists while the device's pairing dialog is open.
        val watch = onSetup && step == SetupStep.ADB
        if (watch != watchingPairing) {
            watchingPairing = watch
            mouse.watchPairing(watch)
        }

        _uiState.value = build(status)
    }

    private fun build(status: MouseStatus) = UiState(
        backStack = backStack,
        main = mainState(status),
        setup = setupState(status),
        firstRun = !settings.setupDone,
        keys = KeySlot.entries.map {
            val (title, desc) = slotText(it)
            KeySlotUi(title, desc, keyName(settings.key(it)))
        },
        whitelist = settings.whitelist().entries.sortedBy { it.value }.map { it.key to keyName(it.value) },
        logLines = logs.lines(logFilter).map { LogLine(it.level, it.text) },
        logFilter = logFilter,
        language = settings.language,
        dialog = dialog,
        message = message
    )

    private fun keysReady(status: MouseStatus) =
        if (settings.grabOnly) status.grabRunning else status.serviceActive

    private fun checks(status: MouseStatus): List<app.dpadmouse.Check> {
        val toggle = settings.key(KeySlot.TOGGLE)
        return Readiness.evaluate(
            status, settings.grabOnly, settings.hasGrabDevices(), toggle != KeyEvent.KEYCODE_UNKNOWN, keyName(toggle)
        )
    }

    private fun mainState(status: MouseStatus): MainState {
        val checks = checks(status)
        val storage = mouse.hasStorageAccess()
        return MainState(
            on = status.mouseOn,
            masterDesc = when {
                status.mouseOn -> Strings.masterDescOn
                status.state == MouseHub.State.CONNECTING -> Strings.masterDescConnecting
                else -> Strings.masterDescDefault
            },
            subtitle = if (status.mouseOn) Strings.subtitleOn else Strings.subtitleOff,
            checksTitle = Strings.sectionReady(checks.count { it.ok }, checks.size),
            checks = checks.map { CheckUi(it.ok, it.title, it.desc) },
            connectionDesc = when {
                settings.method == Prefs.METHOD_SHIZUKU -> Strings.connectionShizuku
                settings.adbAuto -> Strings.connectionAdbAuto
                else -> Strings.connectionAdbManual(settings.host, settings.port, settings.adbTls)
            },
            sensitivity = settings.sensitivity,
            acceleration = settings.acceleration,
            scrollSpeed = settings.scrollSpeed,
            whitelistDesc = Strings.whitelistDesc(settings.whitelist().size),
            grabOn = settings.grabOnly,
            grabDesc = when {
                !settings.grabOnly -> Strings.modeAccessibilityDesc
                status.grabRunning -> Strings.grabRunning
                else -> Strings.grabNotRunning
            },
            autoUpdate = settings.autoUpdate,
            holdToToggle = settings.holdToToggle,
            updateDesc = updates.pendingVersion()?.let { Strings.updateMessage(it) },
            storageDesc = storage?.let { if (it) Strings.storageGranted else Strings.storageNotGranted }
        )
    }

    private fun setupState(status: MouseStatus): SetupState {
        val connecting = status.state == MouseHub.State.CONNECTING
        val connected = status.state == MouseHub.State.CONNECTED
        val shizuku = step == SetupStep.SHIZUKU
        val sh = if (shizuku) mouse.shizukuState() else null
        val text = when {
            connected -> Strings.adbConnected
            shizuku && sh != ShizukuLink.State.READY -> when (sh) {
                ShizukuLink.State.MISSING -> Strings.shizukuMissing
                ShizukuLink.State.STOPPED -> Strings.shizukuStopped
                ShizukuLink.State.DENIED -> Strings.shizukuDenied
                else -> Strings.shizukuAsk
            }
            connecting -> when (status.phase) {
                ShellPhase.DETECTING -> Strings.adbDetecting
                ShellPhase.ALLOW -> Strings.adbAllow
                else -> Strings.statusConnecting
            }
            status.pairing -> Strings.pairingBusy
            status.needsPairing -> Strings.pairingRequired
            else -> status.lastError ?: Strings.statusDisconnected
        }
        val port = pairPort(status)
        return SetupState(
            step = step,
            method = settings.method,
            status = text,
            busy = connecting || status.pairing || sh == ShizukuLink.State.NEEDS_PERMISSION,
            connected = connected,
            showPairing = status.needsPairing || status.pairPort > 0 || !settings.adbAuto,
            pairCode = pairCode,
            pairPort = if (port > 0) port.toString() else "",
            pairPortAuto = pairPortManual == 0,
            pairing = status.pairing,
            auto = settings.adbAuto,
            host = settings.host,
            port = settings.port.toString(),
            tls = settings.adbTls,
            shizukuAction = when (sh) {
                ShizukuLink.State.STOPPED, ShizukuLink.State.DENIED -> Strings.openShizuku
                ShizukuLink.State.NEEDS_PERMISSION -> Strings.grantPermission
                else -> null
            },
            grabOn = settings.grabOnly
        )
    }

    private fun slotText(slot: KeySlot): Pair<String, String> = when (slot) {
        KeySlot.TOGGLE -> Strings.slotToggleTitle to Strings.slotToggleDesc
        KeySlot.LEFT_CLICK -> Strings.slotLeftClickTitle to Strings.slotLeftClickDesc
        KeySlot.RIGHT_CLICK -> Strings.slotRightClickTitle to Strings.slotRightClickDesc
        KeySlot.MIDDLE_CLICK -> Strings.slotMiddleClickTitle to Strings.slotMiddleClickDesc
        KeySlot.SCROLL_UP -> Strings.slotScrollUpTitle to Strings.slotScrollUpDesc
        KeySlot.SCROLL_DOWN -> Strings.slotScrollDownTitle to Strings.slotScrollDownDesc
        KeySlot.SCROLL_LEFT -> Strings.slotScrollLeftTitle to Strings.slotScrollLeftDesc
        KeySlot.SCROLL_RIGHT -> Strings.slotScrollRightTitle to Strings.slotScrollRightDesc
        KeySlot.DRAG_LOCK -> Strings.slotDragLockTitle to Strings.slotDragLockDesc
        KeySlot.PRECISION -> Strings.slotPrecisionTitle to Strings.slotPrecisionDesc
        KeySlot.BACK -> Strings.slotBackTitle to Strings.slotBackDesc
        KeySlot.HOME -> Strings.slotHomeTitle to Strings.slotHomeDesc
        KeySlot.RECENTS -> Strings.slotRecentsTitle to Strings.slotRecentsDesc
        KeySlot.VOLUME_UP -> Strings.slotVolumeUpTitle to Strings.slotVolumeUpDesc
        KeySlot.VOLUME_DOWN -> Strings.slotVolumeDownTitle to Strings.slotVolumeDownDesc
        KeySlot.SCREENSHOT -> Strings.slotScreenshotTitle to Strings.slotScreenshotDesc
    }

    private fun keyName(code: Int): String =
        if (code == KeyEvent.KEYCODE_UNKNOWN) Strings.notUsedKeyName else androidKeyName(code)

    companion object {
        private val CONFIRM_KEYS =
            intArrayOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MainViewModel(
                    DefaultSettingsRepository(MouseHub.prefs),
                    DefaultMouseRepository(MouseHub.appContext),
                    DefaultUpdateRepository(MouseHub.appContext, MouseHub.prefs),
                    DefaultLogRepository(),
                    { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") }
                )
            }
        }
    }
}
