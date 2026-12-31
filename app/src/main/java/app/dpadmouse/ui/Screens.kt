@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.dpadmouse.ui

import android.view.KeyEvent as AKeyEvent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dpadmouse.DebugTools
import app.dpadmouse.R
import app.dpadmouse.Strings
import app.dpadmouse.data.KeySlot
import kotlinx.coroutines.launch

// ====================================================================== main page

class CheckUi(val ok: Boolean, val title: String, val desc: String)

class MainState(
    val on: Boolean,
    val masterDesc: String,
    val subtitle: String,
    val checksTitle: String,
    val checks: List<CheckUi>,
    val connectionDesc: String,
    val sensitivity: Int,
    val acceleration: Int,
    val scrollSpeed: Int,
    val whitelistDesc: String,
    val grabOn: Boolean,
    val grabDesc: String,
    val autoUpdate: Boolean,
    val holdToToggle: Boolean,
    val updateDesc: String?,
    val storageDesc: String?
)

class MainActions(
    val onMaster: () -> Unit,
    val onLanguage: () -> Unit,
    val onUpdate: () -> Unit,
    val onSetup: () -> Unit,
    val onCheck: (Int) -> Unit,
    val onSensSet: (Int) -> Unit,
    val onSensStep: (Int) -> Unit,
    val onAccelSet: (Int) -> Unit,
    val onAccelStep: (Int) -> Unit,
    val onScrollSet: (Int) -> Unit,
    val onScrollStep: (Int) -> Unit,
    val onHold: () -> Unit,
    val onWhitelist: () -> Unit,
    val onMode: () -> Unit,
    val onAutoUpdate: () -> Unit,
    val onOpenLog: () -> Unit,
    val onNudgeRight: () -> Unit,
    val onNudgeDown: () -> Unit,
    val onTestClick: () -> Unit,
    val onDiagnose: () -> Unit,
    val onGrabTest: () -> Unit,
    val onStorage: () -> Unit
)

@Composable
fun SwitchTrailing(checked: Boolean) {
    // The row handles input; the switch only shows state.
    Switch(
        checked = checked,
        onCheckedChange = null,
        thumbContent = if (checked) {
            { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
        } else null
    )
}

@Composable
fun Chevron() {
    Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun HeaderBlock(st: MainState, act: MainActions) {
    val cs = MaterialTheme.colorScheme
    val d = LocalDimens.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(Strings.appTitle, color = cs.onSurface, fontSize = d.title, fontWeight = FontWeight.Bold)
            Text(st.subtitle, color = cs.onSurfaceVariant, fontSize = d.subtitle, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Left/Right on the focused row adjust the value; holding the key speeds it up. */
@Composable
private fun SliderRow(title: String, c: Corners, value: Int, min: Int, onSet: (Int) -> Unit, onStep: (Int) -> Unit) {
    SettingRow(
        title, c, desc = Strings.sliderDesc(value),
        onKey = { ev ->
            val k = ev.nativeKeyEvent.keyCode
            if (k == AKeyEvent.KEYCODE_DPAD_LEFT || k == AKeyEvent.KEYCODE_DPAD_RIGHT) {
                if (ev.type == KeyEventType.KeyDown) {
                    val rc = ev.nativeKeyEvent.repeatCount
                    val step = when {
                        rc < 8 -> 1
                        rc < 25 -> 3
                        else -> 6
                    }
                    onStep(if (k == AKeyEvent.KEYCODE_DPAD_RIGHT) step else -step)
                }
                true
            } else false
        },
        below = { ExpressiveSlider(value, min, 100, onSet) }
    )
}

/** One column on every screen: mouse, key capture, then the ready check and connection. */
@Composable
fun MainScreen(
    st: MainState,
    act: MainActions,
    scroll: ScrollState,
    masterFocus: FocusRequester,
    setupFocus: FocusRequester,
    logFocus: FocusRequester
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxHeight().widthIn(max = LocalDimens.current.contentMax).verticalScroll(scroll).padding(horizontal = 8.dp)) {
            HeaderBlock(st, act)
            if (st.updateDesc != null) {
                Column(Modifier.padding(top = 20.dp)) {
                    SettingsGroup({ c ->
                        SettingRow(Strings.updateTitle, c, desc = st.updateDesc, onClick = act.onUpdate,
                            trailing = { ValueChip(Strings.updateBtn) })
                    })
                }
            }

            Column(Modifier.padding(top = 20.dp)) {
                SettingsGroup({ c ->
                    SettingRow(Strings.mouseModeRow, c, desc = st.masterDesc, active = st.on, focusRequester = masterFocus,
                        onClick = act.onMaster, trailing = { SwitchTrailing(st.on) })
                })
            }

            SectionTitle(st.checksTitle)
            val rows = st.checks.mapIndexed<CheckUi, @Composable (Corners) -> Unit> { i, ch ->
                { c ->
                    SettingRow(ch.title, c, desc = ch.desc, onClick = if (ch.ok) null else ({ act.onCheck(i) }),
                        trailing = { CheckMark(ch.ok) })
                }
            } + { c ->
                SettingRow(Strings.connectionRowName, c, desc = st.connectionDesc, focusRequester = setupFocus, onClick = act.onSetup,
                    trailing = { Chevron() })
            }
            SettingsGroupOf(rows)

            SectionTitle(Strings.sectionCursor)
            SettingsGroup(
                { c -> SliderRow(Strings.sensitivityRowName, c, st.sensitivity, 1, act.onSensSet, act.onSensStep) },
                { c -> SliderRow(Strings.accelerationRowName, c, st.acceleration, 0, act.onAccelSet, act.onAccelStep) },
                { c -> SliderRow(Strings.scrollSpeedRowName, c, st.scrollSpeed, 1, act.onScrollSet, act.onScrollStep) }
            )

            if (DebugTools.ENABLED) {
                SectionTitle(Strings.sectionDebug)
                SettingsGroup(
                    { c -> SettingRow(Strings.openLogRowName, c, desc = Strings.openLogRowDesc, focusRequester = logFocus, onClick = act.onOpenLog) },
                    { c -> SettingRow(Strings.grabTestRowName, c, desc = Strings.grabTestRowDesc, onClick = act.onGrabTest) },
                    { c -> SettingRow(Strings.nudgeRightRowName, c, desc = Strings.nudgeRightRowDesc, onClick = act.onNudgeRight) },
                    { c -> SettingRow(Strings.nudgeDownRowName, c, desc = Strings.nudgeDownRowDesc, onClick = act.onNudgeDown) },
                    { c -> SettingRow(Strings.testClickRowName, c, desc = Strings.testClickRowDesc, onClick = act.onTestClick) },
                    { c -> SettingRow(Strings.storageRowName(DebugTools.DIR), c, desc = st.storageDesc, onClick = act.onStorage) }
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ====================================================================== settings tab

@Composable
fun SettingsScreen(st: MainState, act: MainActions, scroll: ScrollState, firstFocus: FocusRequester) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxHeight().widthIn(max = LocalDimens.current.contentMax).verticalScroll(scroll).padding(horizontal = 8.dp)) {
            SectionTitle(Strings.sectionAdvanced)
            SettingsGroup(
                { c ->
                    SettingRow(Strings.modeRowName, c, desc = st.grabDesc, focusRequester = firstFocus, onClick = act.onMode,
                        trailing = { ValueChip(if (st.grabOn) Strings.modeGrab else Strings.modeAccessibility) })
                },
                { c ->
                    SettingRow(Strings.holdRowName, c, desc = Strings.holdRowDesc, onClick = act.onHold,
                        trailing = { SwitchTrailing(st.holdToToggle) })
                },
                { c -> SettingRow(Strings.whitelistRowName, c, desc = st.whitelistDesc, enabled = st.grabOn, onClick = act.onWhitelist) }
            )
            SectionTitle(Strings.sectionApp)
            SettingsGroup(
                { c -> SettingRow(Strings.languageButtonLabel, c, onClick = act.onLanguage, trailing = { Chevron() }) },
                { c ->
                    SettingRow(Strings.autoUpdateRowName, c, desc = Strings.autoUpdateRowDesc, onClick = act.onAutoUpdate,
                        trailing = { SwitchTrailing(st.autoUpdate) })
                },
                { c -> SettingRow(Strings.diagnoseRowName, c, desc = Strings.diagnoseRowDesc, onClick = act.onDiagnose) }
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ====================================================================== "Map keys" page

class KeySlotUi(val title: String, val desc: String, val keyName: String)

@Composable
fun KeysScreen(
    slots: List<KeySlotUi>,
    scroll: ScrollState,
    firstFocus: FocusRequester,
    onLearn: (Int) -> Unit,
    onClear: (Int) -> Unit,
    onReset: () -> Unit
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.fillMaxHeight().widthIn(max = LocalDimens.current.contentMax)) {
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 8.dp, end = 8.dp, bottom = 32.dp)) {
            val rows = slots.mapIndexed<KeySlotUi, @Composable (Corners) -> Unit> { i, slot ->
                { c ->
                    // Hold OK on a row to clear its key (the learn dialog captures every other key).
                    SettingRow(slot.title, c, desc = slot.desc, focusRequester = if (i == 0) firstFocus else null,
                        onClick = { onLearn(i) }, onLongClick = { onClear(i) },
                        trailing = { ValueChip(slot.keyName) })
                }
            }
            // KeySlot order: mouse actions first, system actions from BACK on.
            val mouseCount = KeySlot.BACK.ordinal
            SectionTitle(Strings.sectionMouseKeys)
            SettingsGroupOf(rows.take(mouseCount))
            SectionTitle(Strings.sectionSystemKeys)
            SettingsGroupOf(rows.drop(mouseCount))
            Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                ExpressiveButton(Strings.resetDefaultsBtn, onReset, Modifier.weight(1f))
            }
        }
    }
    }
}

// ====================================================================== log page (debug)

class LogLine(val level: Char, val text: String)

@Composable
fun LogScreen(
    lines: List<LogLine>,
    filter: Char?,
    paneFocus: FocusRequester,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    onFilter: (Char?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var paneFocused by remember { mutableStateOf(false) }
    val warn = androidx.compose.ui.res.colorResource(R.color.log_warn)
    val error = androidx.compose.ui.res.colorResource(R.color.log_error)

    val text: AnnotatedString = remember(lines, warn, error) {
        buildAnnotatedString {
            for (l in lines) {
                val color = when (l.level) {
                    'E' -> error
                    'W' -> warn
                    else -> null
                }
                if (color != null) withStyle(SpanStyle(color = color)) { append(l.text) } else append(l.text)
                append('\n')
            }
        }
    }
    // Keep the newest line visible.
    LaunchedEffect(lines.size, filter) {
        withFrameNanos { }
        scroll.scrollTo(scroll.maxValue)
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(Strings.logTitle, onBack) {
            IconBtn(R.drawable.ic_save, Strings.saveLabel, onSave)
            IconBtn(R.drawable.ic_copy, Strings.copyLabel, onCopy)
            IconBtn(R.drawable.ic_delete, Strings.clearLabel, onClear)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            listOf<Pair<Char?, String>>(null to "ALL", 'D' to "DEBUG", 'I' to "INFO", 'W' to "WARN", 'E' to "ERROR")
                .forEach { (level, label) -> FilterPill(label, filter == level, level == 'E') { onFilter(level) } }
        }
        val shape = RoundedCornerShape(20.dp)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .background(cs.surfaceContainerHigh, shape)
                .then(if (paneFocused) Modifier.border(3.dp, cs.onSurface, shape) else Modifier)
                // Up/Down scroll the pane; at the ends focus moves on.
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val down = ev.key == Key.DirectionDown
                    val up = ev.key == Key.DirectionUp
                    if ((down && scroll.canScrollForward) || (up && scroll.canScrollBackward)) {
                        scope.launch { scroll.scrollBy(if (down) 90f else -90f) }
                        true
                    } else false
                }
                .focusRequester(paneFocus)
                .onFocusChanged { paneFocused = it.isFocused }
                .focusable()
        ) {
            Text(
                text,
                color = cs.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 16.dp)
            )
        }
    }
}
