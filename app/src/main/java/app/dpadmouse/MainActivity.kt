package app.dpadmouse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import app.dpadmouse.data.KeySlot
import app.dpadmouse.shell.ShizukuLink
import app.dpadmouse.ui.DialogState
import app.dpadmouse.ui.Dimens
import app.dpadmouse.ui.DpadTheme
import app.dpadmouse.ui.InputDialog
import app.dpadmouse.ui.InputField
import app.dpadmouse.ui.KeysScreen
import app.dpadmouse.ui.LanguageDialog
import app.dpadmouse.ui.LearnDialog
import app.dpadmouse.ui.LocalDimens
import app.dpadmouse.ui.LogScreen
import app.dpadmouse.ui.MainActions
import app.dpadmouse.ui.MainScreen
import app.dpadmouse.ui.MainViewModel
import app.dpadmouse.ui.Page
import app.dpadmouse.ui.SetupActions
import app.dpadmouse.ui.SettingsScreen
import app.dpadmouse.ui.SetupScreen
import app.dpadmouse.ui.SetupStep
import app.dpadmouse.ui.TabScaffold
import app.dpadmouse.ui.UiState
import app.dpadmouse.ui.WhitelistDialog

/**
 * The single activity: draws [MainViewModel.uiState] and turns input into ViewModel calls. Designed for
 * D-pad use; content stays inside the overscan-safe margins.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    private val masterFocus = FocusRequester()
    private val settingsFocus = FocusRequester()
    private val setupFocus = FocusRequester()
    private val setupFirstFocus = FocusRequester()
    private val logFocus = FocusRequester()
    private val keysFirstFocus = FocusRequester()
    private val logPaneFocus = FocusRequester()
    /** The row that opened the current sub-page; gets focus back when returning. */
    private var returnFocus: FocusRequester? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent { DpadTheme { Root() } }
        if (DebugTools.ENABLED) DebugTools.requestStorageAccess(this)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onStart()
    }

    // ================================================================== root

    @Composable
    private fun Root() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val cfg = LocalConfiguration.current
        val dimens = Dimens.of(cfg)
        val mainScroll = rememberScrollState()
        val setupScroll = rememberScrollState()
        val keysScroll = rememberScrollState()
        val settingsScroll = rememberScrollState()
        val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val page = state.backStack.last()
        val step = state.setup.step
        val exitOnBack = state.firstRun && step == SetupStep.CHOOSE

        BackHandler(enabled = page != Page.MAIN && !(page == Page.SETUP && exitOnBack)) {
            viewModel.back()
        }

        LaunchedEffect(page, step) {
            withFrameNanos { }
            withFrameNanos { }
            if (state.backStack.size > 1) {
                returnFocus = when (page) {
                    Page.SETUP -> setupFocus
                    Page.KEYS, Page.SETTINGS -> null
                    Page.LOG -> logFocus
                    Page.MAIN -> returnFocus
                }
            }
            val target = when (page) {
                Page.MAIN -> returnFocus ?: masterFocus
                Page.SETUP -> setupFirstFocus
                Page.KEYS -> keysFirstFocus
                Page.SETTINGS -> settingsFocus
                Page.LOG -> logPaneFocus
            }
            runCatching { target.requestFocus() }
        }

        LaunchedEffect(state.message) {
            state.message?.let {
                Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                viewModel.onMessageShown()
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
                modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                val transition = {
                    (fadeIn(animationSpec = fade) + scaleIn(initialScale = 0.96f, animationSpec = spatial)) togetherWith
                        fadeOut(animationSpec = fade)
                }
                TabScaffold(
                    page = page,
                    compact = cfg.screenWidthDp < 600,
                    onSelect = viewModel::selectTab,
                    modifier = Modifier.padding(pad)
                ) { content ->
                NavDisplay(
                    backStack = state.backStack,
                    modifier = content,
                    onBack = viewModel::back,
                    transitionSpec = { transition() },
                    popTransitionSpec = { transition() },
                    entryProvider = { key ->
                        NavEntry(key) {
                            when (it) {
                                Page.MAIN -> MainScreen(
                                    state.main, actions, mainScroll, masterFocus, setupFocus, logFocus
                                )
                                Page.SETTINGS -> SettingsScreen(state.main, actions, settingsScroll, settingsFocus)
                                Page.SETUP -> SetupScreen(state.setup, setupActions, setupScroll, setupFirstFocus)
                                Page.KEYS -> KeysScreen(
                                    slots = state.keys,
                                    scroll = keysScroll,
                                    firstFocus = keysFirstFocus,
                                    onLearn = viewModel::showLearn,
                                    onClear = viewModel::clearKey,
                                    onReset = viewModel::resetKeys
                                )
                                Page.LOG -> LogScreen(
                                    lines = state.logLines,
                                    filter = state.logFilter,
                                    paneFocus = logPaneFocus,
                                    onBack = viewModel::back,
                                    onSave = ::saveLog,
                                    onCopy = ::copyLog,
                                    onClear = viewModel::clearLog,
                                    onFilter = viewModel::setLogFilter
                                )
                            }
                        }
                    }
                )
                }
            }

            Dialogs(state)
        }
    }

    @Composable
    private fun Dialogs(state: UiState) {
        val d = state.dialog
        if (d is DialogState.Learn || d is DialogState.WhitelistLearn) {
            DisposableEffect(d) {
                viewModel.setLearning(true)
                onDispose { viewModel.setLearning(false) }
            }
        }
        when (d) {
            null -> Unit
            DialogState.Language -> {
                val langs = Strings.languages
                LanguageDialog(
                    title = Strings.languageRowName,
                    names = langs.map { it.name },
                    selected = langs.indexOfFirst { it.code == state.language }.coerceAtLeast(0),
                    cancelText = Strings.cancelBtn,
                    onPick = { i ->
                        val code = langs[i].code
                        if (code != state.language) {
                            viewModel.setLanguage(code)
                            recreate()
                        } else {
                            viewModel.dismissDialog()
                        }
                    },
                    onDismiss = viewModel::dismissDialog
                )
            }
            DialogState.Mode -> LanguageDialog(
                title = Strings.modeRowName,
                names = listOf(Strings.modeAccessibility, Strings.modeGrab),
                selected = if (state.main.grabOn) 1 else 0,
                cancelText = Strings.cancelBtn,
                onPick = { viewModel.setGrabOnly(it == 1) },
                onDismiss = viewModel::dismissDialog
            )
            is DialogState.Input -> InputDialog(
                title = when (d.field) {
                    InputField.PAIR_CODE -> Strings.pairCodeRow
                    InputField.PAIR_PORT -> Strings.pairPortRow
                    InputField.HOST -> Strings.addressRowName
                    InputField.PORT -> Strings.portRowName
                },
                initial = d.initial,
                numeric = d.field != InputField.HOST,
                okText = Strings.okBtn,
                cancelText = Strings.cancelBtn,
                onOk = { viewModel.submitInput(d.field, it) },
                onDismiss = viewModel::dismissDialog
            )
            is DialogState.Learn -> LearnDialog(
                title = state.keys[d.slot.ordinal].title,
                message = Strings.learnMessage,
                buttonText = Strings.dontUseKeyBtn,
                onButton = { viewModel.unmapKey(d.slot) },
                onDismiss = viewModel::dismissDialog,
                onKey = { learnKey(d.slot, it) }
            )
            DialogState.Whitelist -> WhitelistDialog(
                title = Strings.whitelistRowName,
                entries = state.whitelist,
                addText = Strings.whitelistAddBtn,
                closeText = Strings.closeBtn,
                onRemove = viewModel::removeWhitelist,
                onAdd = viewModel::showWhitelistLearn,
                onClose = viewModel::dismissDialog
            )
            DialogState.WhitelistLearn -> LearnDialog(
                title = Strings.whitelistRowName,
                message = Strings.learnMessage,
                buttonText = Strings.cancelBtn,
                onButton = viewModel::showWhitelist,
                onDismiss = viewModel::showWhitelist,
                onKey = { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) {
                        viewModel.addWhitelist(ev.nativeKeyEvent.scanCode, ev.nativeKeyEvent.keyCode)
                    }
                }
            )
        }
    }

    // ================================================================== actions

    private val actions by lazy {
        MainActions(
            onMaster = { viewModel.onMasterClick() },
            onLanguage = { viewModel.showLanguageDialog() },
            onUpdate = { viewModel.installUpdate() },
            onSetup = { viewModel.openSetup() },
            onCheck = { viewModel.onCheck(it) },
            onSensSet = { viewModel.setSensitivity(it) },
            onSensStep = { viewModel.stepSensitivity(it) },
            onAccelSet = { viewModel.setAcceleration(it) },
            onAccelStep = { viewModel.stepAcceleration(it) },
            onScrollSet = { viewModel.setScrollSpeed(it) },
            onScrollStep = { viewModel.stepScrollSpeed(it) },
            onHold = { viewModel.toggleHoldToToggle() },
            onWhitelist = { viewModel.showWhitelist() },
            onMode = { viewModel.showModeDialog() },
            onAutoUpdate = { viewModel.toggleAutoUpdate() },
            onOpenLog = { viewModel.openLog() },
            onNudgeRight = { viewModel.nudge(120, 0) },
            onNudgeDown = { viewModel.nudge(0, 120) },
            onTestClick = { viewModel.testClick() },
            onDiagnose = { viewModel.diagnose() },
            onGrabTest = { DebugTools.grabTest(this) },
            onStorage = { DebugTools.requestStorageAccess(this) }
        )
    }

    private val setupActions by lazy {
        SetupActions(
            onBack = {
                val state = viewModel.uiState.value
                if (state.firstRun && state.setup.step == SetupStep.CHOOSE) finish() else viewModel.setupBack()
            },
            onSkip = { viewModel.skipStep() },
            onPickMode = { viewModel.pickMode(it) },
            onPickAdb = { viewModel.pickAdb() },
            onPickShizuku = { viewModel.pickShizuku() },
            onRetry = { viewModel.retry() },
            onPairCode = { viewModel.showInput(InputField.PAIR_CODE) },
            onPairPort = { viewModel.showInput(InputField.PAIR_PORT) },
            onPair = { viewModel.pair() },
            onPairReader = {
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .onFailure { viewModel.show(Strings.pairReaderNoSettings) }
            },
            onAuto = { viewModel.toggleAdbAuto() },
            onHost = { viewModel.showInput(InputField.HOST) },
            onPort = { viewModel.showInput(InputField.PORT) },
            onProtocol = { viewModel.toggleAdbTls() },
            onShizukuAction = {
                if (ShizukuLink.state(this) == ShizukuLink.State.NEEDS_PERMISSION) {
                    viewModel.requestShizukuPermission()
                } else {
                    ShizukuLink.openManager(this)
                }
            }
        )
    }

    /** Stores the pressed key. Called for every key except Back while the learn dialog is open. */
    private fun learnKey(slot: KeySlot, ev: ComposeKeyEvent) {
        val n = ev.nativeKeyEvent
        if (ev.type != KeyEventType.KeyDown || n.repeatCount != 0) return
        viewModel.learnKey(slot, n.keyCode, n.scanCode, n.device?.name)
    }

    private fun saveLog() {
        DebugTools.saveLog(this, viewModel.logText()) { msg ->
            viewModel.show(if (msg.startsWith("Error")) msg else Strings.logSavedPrefix + msg)
        }
    }

    private fun copyLog() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("DpadMouse log", viewModel.logText()))
        viewModel.onLogCopied()
    }
}
