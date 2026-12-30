package app.dpadmouse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import app.dpadmouse.service.ScanMap
import app.dpadmouse.shell.ShellPhase
import app.dpadmouse.shell.ShizukuLink
import app.dpadmouse.ui.CheckUi
import app.dpadmouse.ui.Dimens
import app.dpadmouse.ui.DpadTheme
import app.dpadmouse.ui.LocalDimens
import app.dpadmouse.ui.SetupActions
import app.dpadmouse.ui.SetupScreen
import app.dpadmouse.ui.SetupState
import app.dpadmouse.ui.SetupStep
import app.dpadmouse.ui.InputDialog
import app.dpadmouse.ui.KeySlotUi
import app.dpadmouse.ui.KeysScreen
import app.dpadmouse.ui.LanguageDialog
import app.dpadmouse.ui.LearnDialog
import app.dpadmouse.ui.LogLine
import app.dpadmouse.ui.LogScreen
import app.dpadmouse.ui.MainActions
import app.dpadmouse.ui.MainScreen
import app.dpadmouse.ui.MainState
import app.dpadmouse.ui.WhitelistDialog
import kotlin.reflect.KMutableProperty0
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type

/**
 * Android TV UI in Jetpack Compose (Material 3 Expressive, dark only), designed for D-pad use.
 * Content stays inside the overscan-safe margins. Text entry (address/port) happens in a dialog.
 * Plain MouseHub/Prefs values are re-read whenever [rev] changes (see [render]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class MainActivity : ComponentActivity() {

    private val prefs get() = MouseHub.prefs

    private enum class Page { MAIN, SETUP, KEYS, LOG }

    private class Slot(val title: String, val desc: String, val prop: KMutableProperty0<Int>)

    private sealed interface Dlg {
        data object Language : Dlg
        data object Mode : Dlg
        class Input(val title: String, val initial: String, val numeric: Boolean, val onOk: (String) -> Unit) : Dlg
        class Learn(val slot: Slot) : Dlg
        data object Whitelist : Dlg
        data object WhitelistLearn : Dlg
    }

    /** Bumped whenever MouseHub/Prefs change; composables read it to refresh. */
    private var rev by mutableIntStateOf(0)
    private var page by mutableStateOf(Page.MAIN)
    private var setupStep by mutableStateOf(SetupStep.CHOOSE)
    private var pairCode by mutableStateOf("")
    private var pairPortManual by mutableIntStateOf(0)
    private var dialog by mutableStateOf<Dlg?>(null)
    private var logFilter by mutableStateOf<Char?>(null)

    private val masterFocus = FocusRequester()
    private val keysFocus = FocusRequester()
    private val setupFocus = FocusRequester()
    private val setupFirstFocus = FocusRequester()
    private val logFocus = FocusRequester()
    private val keysFirstFocus = FocusRequester()
    private val logPaneFocus = FocusRequester()
    /** The row that opened the current sub-page; gets focus back when returning. */
    private var returnFocus: FocusRequester? = null

    private val slots by lazy {
        listOf(
            Slot(Strings.slotToggleTitle, Strings.slotToggleDesc, prefs::toggleKey),
            Slot(Strings.slotLeftClickTitle, Strings.slotLeftClickDesc, prefs::clickKey),
            Slot(Strings.slotRightClickTitle, Strings.slotRightClickDesc, prefs::rightClickKey),
            Slot(Strings.slotMiddleClickTitle, Strings.slotMiddleClickDesc, prefs::middleClickKey),
            Slot(Strings.slotScrollUpTitle, Strings.slotScrollUpDesc, prefs::scrollUpKey),
            Slot(Strings.slotScrollDownTitle, Strings.slotScrollDownDesc, prefs::scrollDownKey),
            Slot(Strings.slotScrollLeftTitle, Strings.slotScrollLeftDesc, prefs::scrollLeftKey),
            Slot(Strings.slotScrollRightTitle, Strings.slotScrollRightDesc, prefs::scrollRightKey),
            Slot(Strings.slotDragLockTitle, Strings.slotDragLockDesc, prefs::dragLockKey),
            Slot(Strings.slotBackTitle, Strings.slotBackDesc, prefs::backKey),
            Slot(Strings.slotHomeTitle, Strings.slotHomeDesc, prefs::homeKey),
            Slot(Strings.slotRecentsTitle, Strings.slotRecentsDesc, prefs::recentsKey),
            Slot(Strings.slotVolumeUpTitle, Strings.slotVolumeUpDesc, prefs::volumeUpKey),
            Slot(Strings.slotVolumeDownTitle, Strings.slotVolumeDownDesc, prefs::volumeDownKey),
            Slot(Strings.slotScreenshotTitle, Strings.slotScreenshotDesc, prefs::screenshotKey)
        )
    }

    private val stateListener: () -> Unit = { render() }

    // The accessibility status is verified against the system; refresh it when the setting changes
    // (a service can be turned off without any callback reaching the app).
    private val a11ySettingObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            window?.decorView?.postDelayed({ render() }, 400)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Strings.lang = prefs.language
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        if (!prefs.setupDone) page = Page.SETUP
        setContent { DpadTheme { Root() } }
        if (DebugTools.ENABLED) DebugTools.requestStorageAccess(this)
    }

    override fun onStart() {
        super.onStart()
        MouseHub.addListener(stateListener)
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, a11ySettingObserver
        )
        if (DebugTools.ENABLED) DLog.listener = { runOnUiThread { render() } }
        render()
        if (prefs.setupDone && MouseHub.state == MouseHub.State.DISCONNECTED) MouseHub.connect(quiet = true)
        Updater.check(prefs) { if (!isFinishing && !isDestroyed) render() }
    }

    override fun onStop() {
        MouseHub.removeListener(stateListener)
        contentResolver.unregisterContentObserver(a11ySettingObserver)
        if (DebugTools.ENABLED) DLog.listener = null
        super.onStop()
    }

    private fun render() {
        rev++
    }

    // ================================================================== root

    @Composable
    private fun Root() {
        val cfg = LocalConfiguration.current
        val dimens = Dimens.of(cfg)
        val state = mainState()
        val setup = setupState()
        val mainScroll = rememberScrollState()
        val setupScroll = rememberScrollState()
        val keysScroll = rememberScrollState()
        val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val connected = MouseHub.state == MouseHub.State.CONNECTED
        val shizuku = if (page == Page.SETUP && setupStep == SetupStep.SHIZUKU) ShizukuLink.state(this) else null
        val firstRun = !prefs.setupDone

        BackHandler(enabled = page != Page.MAIN && !(page == Page.SETUP && setupStep == SetupStep.CHOOSE && firstRun)) {
            if (page == Page.SETUP) setupBack() else showPage(Page.MAIN)
        }

        LaunchedEffect(page, setupStep) {
            withFrameNanos { }
            withFrameNanos { }
            val target = when (page) {
                Page.MAIN -> returnFocus ?: masterFocus
                Page.SETUP -> setupFirstFocus
                Page.KEYS -> keysFirstFocus
                Page.LOG -> logPaneFocus
            }
            runCatching { target.requestFocus() }
        }

        // The pairing port only exists while the device's pairing dialog is open.
        val watchPairing = page == Page.SETUP && setupStep == SetupStep.ADB
        DisposableEffect(watchPairing) {
            if (watchPairing) MouseHub.watchPairing(true)
            onDispose { if (watchPairing) MouseHub.watchPairing(false) }
        }

        // Shizuku: ask for permission and connect as soon as it is possible, no taps needed.
        LaunchedEffect(shizuku) {
            when (shizuku) {
                ShizukuLink.State.READY -> if (MouseHub.state == MouseHub.State.DISCONNECTED) MouseHub.connect()
                ShizukuLink.State.NEEDS_PERMISSION -> ShizukuLink.requestPermission()
                else -> Unit
            }
        }

        // A working connection moves on to the operating mode.
        LaunchedEffect(page, setupStep, connected) {
            if (page == Page.SETUP && (setupStep == SetupStep.ADB || setupStep == SetupStep.SHIZUKU) && connected) {
                prefs.setupDone = true
                setupStep = SetupStep.MODE
            }
        }

        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val dir = LocalLayoutDirection.current
        val pad = PaddingValues(
            start = maxOf(insets.calculateLeftPadding(dir), dimens.marginH),
            end = maxOf(insets.calculateRightPadding(dir), dimens.marginH),
            top = maxOf(insets.calculateTopPadding(), dimens.marginV),
            bottom = maxOf(insets.calculateBottomPadding(), dimens.marginV)
        )

        CompositionLocalProvider(LocalDimens provides dimens) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier.padding(pad),
                    transitionSpec = {
                        (fadeIn(animationSpec = fade) + scaleIn(initialScale = 0.96f, animationSpec = spatial)) togetherWith
                            fadeOut(animationSpec = fade)
                    },
                    label = "page"
                ) { p ->
                    when (p) {
                        Page.MAIN -> MainScreen(
                            state, actions, mainScroll, masterFocus, keysFocus, setupFocus, logFocus
                        )
                        Page.SETUP -> SetupScreen(setup, setupActions, setupScroll, setupFirstFocus)
                        Page.KEYS -> KeysScreen(
                            slots = slots.map { KeySlotUi(it.title, it.desc, keyName(it.prop.get())) },
                            scroll = keysScroll,
                            firstFocus = keysFirstFocus,
                            onBack = { showPage(Page.MAIN) },
                            onLearn = { dialog = Dlg.Learn(slots[it]) },
                            onClear = { i ->
                                val s = slots[i]
                                s.prop.set(KeyEvent.KEYCODE_UNKNOWN)
                                MouseHub.refreshGrabKeys() // the helper must stop blocking the cleared key at once
                                render()
                                toast(Strings.keyClearedToast(s.title))
                            },
                            onReset = {
                                prefs.resetKeys()
                                MouseHub.refreshGrabKeys()
                                render()
                            }
                        )
                        Page.LOG -> LogScreen(
                            lines = DLog.snapshot(logFilter).map { LogLine(it.level, it.text) },
                            filter = logFilter,
                            paneFocus = logPaneFocus,
                            onBack = { showPage(Page.MAIN) },
                            onSave = {
                                DebugTools.saveLog(this@MainActivity, DLog.dumpAll()) { msg ->
                                    toast(if (msg.startsWith("Error")) msg else Strings.logSavedPrefix + msg)
                                }
                            },
                            onCopy = {
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("DpadMouse log", DLog.dumpAll()))
                                toast(Strings.logCopiedToast)
                            },
                            onClear = { DLog.clear() },
                            onFilter = { logFilter = it }
                        )
                    }
                }
            }

            Dialogs()
        }
    }

    @Composable
    private fun Dialogs() {
        val d = dialog
        // The accessibility service releases every key while learning so the dialog can receive it.
        if (d is Dlg.Learn || d is Dlg.WhitelistLearn) {
            DisposableEffect(d) {
                MouseHub.learningKeys = true
                onDispose {
                    MouseHub.learningKeys = false
                    MouseHub.refreshGrabKeys()
                }
            }
        }
        when (d) {
            null -> Unit
            Dlg.Language -> {
                val langs = Strings.languages
                LanguageDialog(
                    title = Strings.languageRowName,
                    names = langs.map { it.name },
                    selected = langs.indexOfFirst { it.code == prefs.language }.coerceAtLeast(0),
                    cancelText = Strings.cancelBtn,
                    onPick = { i ->
                        dialog = null
                        val code = langs[i].code
                        if (code != prefs.language) {
                            prefs.language = code
                            recreate()
                        }
                    },
                    onDismiss = { dialog = null }
                )
            }
            Dlg.Mode -> LanguageDialog(
                title = Strings.modeRowName,
                names = listOf(Strings.modeAccessibility, Strings.modeGrab),
                selected = if (prefs.grabOnly) 1 else 0,
                cancelText = Strings.cancelBtn,
                onPick = { i ->
                    dialog = null
                    MouseHub.setGrabOnly(i == 1)
                },
                onDismiss = { dialog = null }
            )
            is Dlg.Input -> InputDialog(
                title = d.title,
                initial = d.initial,
                numeric = d.numeric,
                okText = Strings.okBtn,
                cancelText = Strings.cancelBtn,
                onOk = { v ->
                    dialog = null
                    d.onOk(v)
                },
                onDismiss = { dialog = null }
            )
            is Dlg.Learn -> LearnDialog(
                title = d.slot.title,
                message = Strings.learnMessage,
                buttonText = Strings.dontUseKeyBtn,
                onButton = {
                    d.slot.prop.set(KeyEvent.KEYCODE_UNKNOWN)
                    dialog = null
                    render()
                },
                onDismiss = { dialog = null },
                onKey = { ev -> learnKey(d.slot, ev) }
            )
            Dlg.Whitelist -> {
                val entries = prefs.whitelist().entries.sortedBy { it.value }
                WhitelistDialog(
                    title = Strings.whitelistRowName,
                    entries = entries.map { it.key to keyName(it.value) },
                    addText = Strings.whitelistAddBtn,
                    closeText = Strings.closeBtn,
                    onRemove = { scan ->
                        prefs.removeWhitelist(scan)
                        MouseHub.refreshGrabKeys()
                        render()
                    },
                    onAdd = { dialog = Dlg.WhitelistLearn },
                    onClose = { dialog = null }
                )
            }
            Dlg.WhitelistLearn -> LearnDialog(
                title = Strings.whitelistRowName,
                message = Strings.learnMessage,
                buttonText = Strings.cancelBtn,
                onButton = { dialog = Dlg.Whitelist },
                onDismiss = { dialog = Dlg.Whitelist },
                onKey = { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) {
                        prefs.addWhitelist(ev.nativeKeyEvent.scanCode, ev.nativeKeyEvent.keyCode)
                        dialog = Dlg.Whitelist
                        render()
                    }
                }
            )
        }
    }

    // ================================================================== state + actions

    private fun mainState(): MainState {
        rev // subscribe: recompose when MouseHub/Prefs change
        val st = MouseHub.state
        val on = MouseHub.mouseModeOn
        val checks = Readiness.evaluate(keyName(prefs.toggleKey))
        val rel = if (prefs.autoUpdate) Updater.pending(prefs) else null
        return MainState(
            on = on,
            masterDesc = when {
                on -> Strings.masterDescOn
                st == MouseHub.State.CONNECTING -> Strings.masterDescConnecting
                else -> Strings.masterDescDefault
            },
            subtitle = if (on) Strings.subtitleOn else Strings.subtitleOff,
            checksTitle = Strings.sectionReady(checks.count { it.ok }, checks.size),
            checks = checks.map { CheckUi(it.ok, it.title, it.desc) },
            connectionDesc = when {
                prefs.method == Prefs.METHOD_SHIZUKU -> Strings.connectionShizuku
                prefs.adbAuto -> Strings.connectionAdbAuto
                else -> Strings.connectionAdbManual(prefs.host, prefs.port, prefs.adbTls)
            },
            sensitivity = prefs.sensitivity,
            acceleration = prefs.acceleration,
            scrollSpeed = prefs.scrollSpeed,
            toggleDesc = Strings.toggleDesc(keyName(prefs.toggleKey)),
            whitelistDesc = Strings.whitelistDesc(prefs.whitelist().size),
            grabOn = prefs.grabOnly,
            grabDesc = when {
                !prefs.grabOnly -> Strings.modeAccessibilityDesc
                MouseHub.grab != null -> Strings.grabRunning
                else -> Strings.grabNotRunning
            },
            autoUpdate = prefs.autoUpdate,
            updateDesc = rel?.let { Strings.updateMessage(it.version) },
            storageDesc = if (DebugTools.ENABLED) {
                if (DebugTools.hasStorageAccess(this)) Strings.storageGranted else Strings.storageNotGranted
            } else null
        )
    }

    private fun setupState(): SetupState {
        rev
        val st = MouseHub.state
        val connecting = st == MouseHub.State.CONNECTING
        val connected = st == MouseHub.State.CONNECTED
        val shizuku = setupStep == SetupStep.SHIZUKU
        val sh = if (shizuku) ShizukuLink.state(this) else null
        val status = when {
            connected -> Strings.adbConnected
            shizuku && sh != ShizukuLink.State.READY -> when (sh) {
                ShizukuLink.State.MISSING -> Strings.shizukuMissing
                ShizukuLink.State.STOPPED -> Strings.shizukuStopped
                ShizukuLink.State.DENIED -> Strings.shizukuDenied
                else -> Strings.shizukuAsk
            }
            connecting -> when (MouseHub.phase) {
                ShellPhase.DETECTING -> Strings.adbDetecting
                ShellPhase.ALLOW -> Strings.adbAllow
                else -> Strings.statusConnecting
            }
            MouseHub.pairing -> Strings.pairingBusy
            MouseHub.needsPairing -> Strings.pairingRequired
            else -> MouseHub.lastError ?: Strings.statusDisconnected
        }
        val port = effectivePairPort()
        return SetupState(
            step = setupStep,
            method = prefs.method,
            status = status,
            busy = connecting || MouseHub.pairing || sh == ShizukuLink.State.NEEDS_PERMISSION,
            connected = connected,
            showPairing = MouseHub.needsPairing || MouseHub.pairPort > 0 || !prefs.adbAuto,
            pairCode = pairCode,
            pairPort = if (port > 0) port.toString() else "",
            pairPortAuto = pairPortManual == 0,
            pairing = MouseHub.pairing,
            auto = prefs.adbAuto,
            host = prefs.host,
            port = prefs.port.toString(),
            tls = prefs.adbTls,
            shizukuAction = when (sh) {
                ShizukuLink.State.STOPPED, ShizukuLink.State.DENIED -> Strings.openShizuku
                ShizukuLink.State.NEEDS_PERMISSION -> Strings.grantPermission
                else -> null
            },
            grabOn = prefs.grabOnly
        )
    }

    private fun effectivePairPort(): Int = if (pairPortManual > 0) pairPortManual else MouseHub.pairPort

    private val actions by lazy {
        MainActions(
            onMaster = ::onMasterClick,
            onLanguage = { dialog = Dlg.Language },
            onUpdate = {
                Updater.pending(prefs)?.let { rel ->
                    toast(Strings.updateDownloading)
                    Updater.install(this, rel) { toast(Strings.updateFailed(it)) }
                }
            },
            onSetup = {
                setupStep = SetupStep.CHOOSE
                openPage(Page.SETUP, setupFocus)
            },
            onCheck = ::fixCheck,
            onSensSet = { prefs.sensitivity = it; render() },
            onSensStep = { prefs.sensitivity = prefs.sensitivity + it; render() },
            onAccelSet = { prefs.acceleration = it; render() },
            onAccelStep = { prefs.acceleration = prefs.acceleration + it; render() },
            onScrollSet = { prefs.scrollSpeed = it; render() },
            onScrollStep = { prefs.scrollSpeed = prefs.scrollSpeed + it; render() },
            onKeys = { openPage(Page.KEYS, keysFocus) },
            onWhitelist = { dialog = Dlg.Whitelist },
            onMode = { dialog = Dlg.Mode },
            onAutoUpdate = {
                prefs.autoUpdate = !prefs.autoUpdate
                if (prefs.autoUpdate) {
                    Updater.resetThrottle()
                    Updater.check(prefs) { render() }
                } else {
                    prefs.pendingUpdate = ""
                }
                render()
            },
            onOpenLog = { openPage(Page.LOG, logFocus) },
            onNudgeRight = { MouseHub.engine?.nudge(120, 0) ?: toast(Strings.notConnectedToast) },
            onNudgeDown = { MouseHub.engine?.nudge(0, 120) ?: toast(Strings.notConnectedToast) },
            onTestClick = { MouseHub.engine?.click() ?: toast(Strings.notConnectedToast) },
            onDiagnose = ::diagnose,
            onStorage = { DebugTools.requestStorageAccess(this) }
        )
    }

    private val setupActions by lazy {
        SetupActions(
            onBack = ::setupBack,
            onSkip = { if (setupStep == SetupStep.MODE) finishSetup() else setupStep = SetupStep.MODE },
            onPickMode = {
                MouseHub.setGrabOnly(it)
                finishSetup()
            },
            onPickAdb = {
                MouseHub.switchMethod(Prefs.METHOD_ADB)
                setupStep = SetupStep.ADB
                MouseHub.connect()
            },
            onPickShizuku = {
                MouseHub.switchMethod(Prefs.METHOD_SHIZUKU)
                setupStep = SetupStep.SHIZUKU
            },
            onRetry = ::retrySetup,
            onPairCode = {
                dialog = Dlg.Input(Strings.pairCodeRow, pairCode, numeric = true) { v ->
                    pairCode = v.filter { it.isDigit() }.take(6)
                    if (pairCode.length == 6 && effectivePairPort() > 0) pairNow()
                }
            },
            onPairPort = {
                dialog = Dlg.Input(Strings.pairPortRow, effectivePairPort().takeIf { it > 0 }?.toString().orEmpty(), numeric = true) { v ->
                    pairPortManual = v.toIntOrNull()?.takeIf { it in 1..65535 } ?: 0
                    render()
                }
            },
            onPair = ::pairNow,
            onPairReader = {
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .onFailure { toast(Strings.pairReaderNoSettings) }
            },
            onAuto = { prefs.adbAuto = !prefs.adbAuto; render() },
            onHost = {
                dialog = Dlg.Input(Strings.addressRowName, prefs.host, numeric = false) { v ->
                    prefs.host = v.ifEmpty { "127.0.0.1" }
                    render()
                }
            },
            onPort = {
                dialog = Dlg.Input(Strings.portRowName, prefs.port.toString(), numeric = true) { v ->
                    val p = v.toIntOrNull()
                    if (p != null && p in 1..65535) {
                        prefs.port = p
                        render()
                    } else {
                        toast(Strings.invalidPortToast)
                    }
                }
            },
            onProtocol = { prefs.adbTls = !prefs.adbTls; render() },
            onShizukuAction = {
                when (ShizukuLink.state(this)) {
                    ShizukuLink.State.NEEDS_PERMISSION -> ShizukuLink.requestPermission()
                    else -> ShizukuLink.openManager(this)
                }
            }
        )
    }

    // ================================================================== logic

    private fun showPage(p: Page) {
        page = p
    }

    private fun openPage(p: Page, from: FocusRequester) {
        returnFocus = from
        showPage(p)
    }

    private fun finishSetup() {
        prefs.setupDone = true
        setupStep = SetupStep.CHOOSE
        showPage(Page.MAIN)
    }

    private fun setupBack() {
        when {
            setupStep == SetupStep.MODE && prefs.setupDone -> finishSetup()
            setupStep != SetupStep.CHOOSE -> setupStep = SetupStep.CHOOSE
            prefs.setupDone -> showPage(Page.MAIN)
            else -> finish()
        }
    }

    private fun retrySetup() {
        if (setupStep == SetupStep.SHIZUKU) {
            if (ShizukuLink.state(this) == ShizukuLink.State.READY) MouseHub.connect()
        } else {
            MouseHub.connect()
        }
    }

    private fun pairNow() {
        val port = effectivePairPort()
        if (pairCode.length != 6 || port <= 0) {
            toast(Strings.pairInputError)
            return
        }
        MouseHub.pair(pairCode, port)
    }

    /** Tapping a check that is not ticked tries to fix it. */
    private fun fixCheck(index: Int) {
        val check = Readiness.evaluate(keyName(prefs.toggleKey)).getOrNull(index) ?: return
        val connected = MouseHub.state == MouseHub.State.CONNECTED
        when (check.id) {
            CheckId.SHELL -> if (MouseHub.needsPairing || !prefs.setupDone) {
                setupStep = SetupStep.CHOOSE
                openPage(Page.SETUP, setupFocus)
            } else {
                MouseHub.connect()
            }
            CheckId.KEYS -> when {
                prefs.grabOnly && prefs.grabDevices().isEmpty() -> openPage(Page.KEYS, keysFocus)
                !connected -> MouseHub.connect()
                prefs.grabOnly -> MouseHub.refreshGrabKeys()
                else -> retryAccessibility()
            }
            CheckId.BACKGROUND -> if (connected) {
                MouseHub.execOnce(MouseHub.allowBackgroundCommand()) { render() }
            } else {
                MouseHub.connect()
            }
            CheckId.TOGGLE -> openPage(Page.KEYS, keysFocus)
        }
    }

    private fun retryAccessibility() {
        if (MouseHub.keysReady || prefs.grabOnly) return
        toast(Strings.a11yEnablingToast)
        MouseHub.enableAccessibilityService { r ->
            r.onFailure { toast("${Strings.diagnoseErrorPrefix}${it.message}") }
        }
    }

    private fun onMasterClick() {
        when {
            MouseHub.state == MouseHub.State.CONNECTING -> Unit
            // ON but the accessibility service is dead: repair it instead of switching OFF.
            MouseHub.mouseModeOn && !MouseHub.keysReady -> {
                if (!prefs.grabOnly) toast(Strings.a11yEnablingToast)
                MouseHub.setMouseMode(true)
            }
            MouseHub.mouseModeOn -> MouseHub.setMouseMode(false)
            MouseHub.state == MouseHub.State.CONNECTED -> MouseHub.setMouseMode(true)
            else -> MouseHub.toggleFromService() // connect then turn on
        }
    }

    private fun diagnose() {
        val cmd = "echo uid=$(id -u); getprop ro.build.version.release; getprop ro.build.version.sdk; " +
            "getprop ro.product.model; ls -l /dev/uhid 2>&1; " +
            "settings get secure enabled_accessibility_services"
        MouseHub.execOnce(cmd) { r ->
            DLog.i(Strings.diagnosePrefix + r.getOrElse { "${Strings.diagnoseErrorPrefix}${it.message}" })
        }
    }

    /** Stores the pressed key in [slot]. Called for every key except Back while the learn dialog is open. */
    private fun learnKey(slot: Slot, ev: ComposeKeyEvent) {
        val n = ev.nativeKeyEvent
        if (ev.type != KeyEventType.KeyDown || n.repeatCount != 0) return
        if (prefs.grabOnly && ScanMap.isProtected(prefs, n.scanCode, n.keyCode)) {
            toast(Strings.keyProtectedToast(keyName(n.keyCode)))
            return
        }
        slot.prop.set(n.keyCode)
        prefs.learnScan(n.scanCode, n.keyCode)
        // The remote this key came from is the only device EVIOCGRAB may grab.
        n.device?.name?.removePrefix("dpadmouse-")?.let { prefs.addGrabDevice(it) }
        dialog = null
        render()
    }

    private fun keyName(code: Int): String =
        if (code == KeyEvent.KEYCODE_UNKNOWN) Strings.notUsedKeyName
        else KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
