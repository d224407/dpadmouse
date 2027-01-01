@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.dpadmouse.ui

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.dpadmouse.Prefs
import app.dpadmouse.Strings

enum class SetupStep { CHOOSE, ADB, SHIZUKU, MODE }

class SetupState(
    val step: SetupStep,
    val method: String,
    // status line (both methods)
    val status: String,
    val busy: Boolean,
    val connected: Boolean,
    // ADB: pairing
    val showPairing: Boolean,
    val pairCode: String,
    val pairPort: String,
    val pairPortAuto: Boolean,
    val pairing: Boolean,
    // ADB: manual
    val auto: Boolean,
    val host: String,
    val port: String,
    val tls: Boolean,
    // Shizuku
    val shizukuAction: String?,
    // Operating mode
    val grabOn: Boolean
)

class SetupActions(
    val onBack: () -> Unit,
    val onSkip: () -> Unit,
    val onPickMode: (Boolean) -> Unit,
    val onPickAdb: () -> Unit,
    val onPickShizuku: () -> Unit,
    val onRetry: () -> Unit,
    val onPairCode: () -> Unit,
    val onPairPort: () -> Unit,
    val onPair: () -> Unit,
    val onPairReader: () -> Unit,
    val onAuto: () -> Unit,
    val onHost: () -> Unit,
    val onPort: () -> Unit,
    val onProtocol: () -> Unit,
    val onShizukuAction: () -> Unit
)

@Composable
fun SetupScreen(st: SetupState, act: SetupActions, scroll: ScrollState, firstFocus: FocusRequester) {
    val d = LocalDimens.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxHeight().widthIn(max = d.contentMax)) {
            PageHeader(Strings.setupTitle, act.onBack)
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
                when (st.step) {
                    SetupStep.CHOOSE -> Choose(st, act, firstFocus)
                    SetupStep.ADB -> Adb(st, act, firstFocus)
                    SetupStep.SHIZUKU -> Shizuku(st, act, firstFocus)
                    SetupStep.MODE -> Mode(st, act, firstFocus)
                }
            }
        }
    }
}

@Composable
private fun Choose(st: SetupState, act: SetupActions, firstFocus: FocusRequester) {
    SettingsGroup(
        { c ->
            SettingRow(Strings.methodAdb, c, Modifier.testTag("setup_adb"), desc = Strings.methodAdbDesc, active = st.method == Prefs.METHOD_ADB,
                focusRequester = firstFocus, onClick = act.onPickAdb, trailing = { Chevron() })
        },
        { c ->
            SettingRow(Strings.methodShizuku, c, desc = Strings.methodShizukuDesc, active = st.method == Prefs.METHOD_SHIZUKU,
                onClick = act.onPickShizuku, trailing = { Chevron() })
        },
        { c -> SettingRow(Strings.skipBtn, c, Modifier.testTag("setup_skip"), onClick = act.onSkip) }
    )
}

@Composable
private fun Mode(st: SetupState, act: SetupActions, firstFocus: FocusRequester) {
    SettingsGroup(
        { c ->
            SettingRow(Strings.modeAccessibility, c, Modifier.testTag("setup_mode"), desc = Strings.modeAccessibilityDesc, active = !st.grabOn,
                focusRequester = firstFocus, onClick = { act.onPickMode(false) })
        },
        { c ->
            SettingRow(Strings.modeGrab, c, desc = Strings.modeGrabDesc, active = st.grabOn,
                onClick = { act.onPickMode(true) })
        },
        { c -> SettingRow(Strings.skipBtn, c, Modifier.testTag("setup_skip"), onClick = act.onSkip) }
    )
}

@Composable
private fun StatusRow(st: SetupState, act: SetupActions, c: Corners, firstFocus: FocusRequester) {
    SettingRow(
        Strings.statusRowName, c, desc = st.status, focusRequester = firstFocus, onClick = act.onRetry,
        trailing = when {
            st.busy -> ({ LoadingIndicator(Modifier.size(44.dp)) })
            else -> ({ CheckMark(st.connected) })
        }
    )
}

@Composable
private fun Adb(st: SetupState, act: SetupActions, firstFocus: FocusRequester) {
    SettingsGroup({ c -> StatusRow(st, act, c, firstFocus) })

    if (st.showPairing) {
        SectionTitle(Strings.sectionPair)
        val pairRows = mutableListOf<@Composable (Corners) -> Unit>(
            { c ->
                SettingRow(Strings.pairCodeRow, c, desc = Strings.pairCodeDesc, onClick = act.onPairCode,
                    trailing = { ValueChip(st.pairCode.ifEmpty { "------" }) })
            },
            { c ->
                SettingRow(Strings.pairPortRow, c, desc = if (st.pairPortAuto) Strings.pairPortAuto else Strings.pairPortManual,
                    onClick = act.onPairPort, trailing = { ValueChip(st.pairPort.ifEmpty { "-----" }) })
            },
            { c ->
                SettingRow(Strings.pairBtn, c, desc = if (st.pairing) Strings.pairingBusy else null, onClick = act.onPair,
                    trailing = if (st.pairing) ({ LoadingIndicator(Modifier.size(44.dp)) }) else null)
            }
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pairRows += { c ->
                SettingRow(Strings.pairReaderRow, c, desc = Strings.pairReaderDesc, onClick = act.onPairReader)
            }
        }
        SettingsGroupOf(pairRows)
    }

    SectionTitle(Strings.sectionManual)
    val rows = mutableListOf<@Composable (Corners) -> Unit>()
    rows += { c ->
        SettingRow(Strings.autoRowName, c, desc = Strings.autoRowDesc, onClick = act.onAuto, trailing = { SwitchTrailing(st.auto) })
    }
    if (!st.auto) {
        rows += { c ->
            SettingRow(Strings.addressRowName, c, desc = Strings.addressRowDesc, onClick = act.onHost, trailing = { ValueChip(st.host) })
        }
        rows += { c ->
            SettingRow(Strings.portRowName, c, desc = Strings.portRowDesc, onClick = act.onPort, trailing = { ValueChip(st.port) })
        }
        rows += { c ->
            SettingRow(Strings.protocolRowName, c, desc = Strings.protocolRowDesc, onClick = act.onProtocol,
                trailing = { ValueChip(if (st.tls) "TLS" else "TCP") })
        }
    }
    SettingsGroupOf(rows)
}

@Composable
private fun Shizuku(st: SetupState, act: SetupActions, firstFocus: FocusRequester) {
    val rows = mutableListOf<@Composable (Corners) -> Unit>()
    rows += { c -> StatusRow(st, act, c, firstFocus) }
    st.shizukuAction?.let { label ->
        rows += { c -> SettingRow(label, c, onClick = act.onShizukuAction, trailing = { Chevron() }) }
    }
    SettingsGroupOf(rows)
}
