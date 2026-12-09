package app.dpadmouse.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.dpadmouse.BuildConfig
import app.dpadmouse.MouseHub
import app.dpadmouse.Strings
import app.dpadmouse.Updater

@Composable
fun HomeScreen(nav: Nav, onLanguage: (String) -> Unit) {
    val ctx = LocalContext.current
    rememberHubTick()
    val prefs = MouseHub.prefs
    var rev by remember { mutableIntStateOf(0) }
    var sens by remember { mutableIntStateOf(prefs.sensitivity) }
    var languageDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Updater.check(prefs) { rev++ } }
    @Suppress("UNUSED_EXPRESSION") rev

    PrefScreen(Strings.appTitle) {
        MouseHero()

        PrefHeader(Strings.sectionControl)
        PrefGroup {
            row { PrefSlider(Strings.sensitivityRowName, it, sens) { v -> sens = v; prefs.sensitivity = v } }
            row { PrefRow(Strings.mapKeysRowName, it, onClick = { nav.push(Route.KEYS) }, trailing = { Chevron() }) }
            row {
                PrefRow(
                    Strings.whitelistRowName, it,
                    summary = Strings.whitelistDesc(prefs.whitelist().size),
                    onClick = { nav.push(Route.PROTECTED) }, trailing = { Chevron() }
                )
            }
            row {
                PrefSwitch(Strings.grabOnlyRowName, it, prefs.grabOnly) { on ->
                    MouseHub.setGrabOnly(on)
                    rev++
                }
            }
        }

        PrefHeader(Strings.sectionConnection)
        PrefGroup {
            row {
                PrefRow(
                    Strings.connectionRowName, it, summary = connectionSummary(),
                    onClick = { nav.push(Route.SETUP) }, trailing = { Chevron() }
                )
            }
            row {
                PrefRow(Strings.sectionDiagnostic, it, onClick = { nav.push(Route.DIAG) }, trailing = { Chevron() })
            }
        }

        PrefHeader(Strings.sectionAbout)
        PrefGroup {
            row {
                PrefRow(
                    Strings.languageRowName, it,
                    summary = Strings.languages.first { l -> l.code == Strings.lang }.name,
                    onClick = { languageDialog = true }
                )
            }
            Updater.pending(prefs)?.let { rel ->
                row {
                    PrefRow(
                        Strings.updateTitle, it, summary = Strings.updateMessage(rel.version),
                        onClick = {
                            Toast.makeText(ctx, Strings.updateDownloading, Toast.LENGTH_SHORT).show()
                            Updater.install(ctx, rel) { msg ->
                                Toast.makeText(ctx, Strings.updateFailed(msg), Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
            }
            row { PrefRow(Strings.versionRowName, it, summary = BuildConfig.VERSION_NAME) }
        }
    }

    if (languageDialog) {
        AlertDialog(
            onDismissRequest = { languageDialog = false },
            title = { Text(Strings.languageRowName) },
            text = {
                Column {
                    Strings.languages.forEach { l ->
                        TextButton(onClick = { languageDialog = false; onLanguage(l.code) }) { Text(l.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { languageDialog = false }) { Text(Strings.cancelBtn) } }
        )
    }
}

private fun connectionSummary(): String {
    val status = when (MouseHub.state) {
        MouseHub.State.CONNECTED -> Strings.statusConnected
        MouseHub.State.CONNECTING -> Strings.statusConnecting
        MouseHub.State.DISCONNECTED -> Strings.statusDisconnected
    }
    val via = MouseHub.backendLabel?.let { "\n$it" }.orEmpty()
    val err = MouseHub.lastError?.takeIf { MouseHub.state == MouseHub.State.DISCONNECTED }
        ?.let { Strings.errorSuffix(it) }.orEmpty()
    return status + via + err
}

/** The main switch: big card that turns mouse mode on or off (connecting first when needed). */
@Composable
private fun MouseHero() {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val on = MouseHub.mouseModeOn
    val desc = when {
        MouseHub.state == MouseHub.State.CONNECTING -> Strings.masterDescConnecting
        on -> Strings.masterDescOn
        MouseHub.state == MouseHub.State.CONNECTED -> Strings.masterDescConnectedOff
        else -> Strings.masterDescDefault
    }
    Surface(
        onClick = { MouseHub.toggleFromService() },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(32.dp),
        color = if (on) cs.primaryContainer else cs.surfaceContainerHigh,
        contentColor = if (on) cs.onPrimaryContainer else cs.onSurface,
        border = if (focused) BorderStroke(3.dp, cs.primary) else null,
        interactionSource = src
    ) {
        Row(
            Modifier.padding(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(Strings.mouseModeRow, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                Text(desc, style = MaterialTheme.typography.bodyLarge)
                Text(
                    Strings.toggleDesc(keyLabel(MouseHub.prefs.toggleKey)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (on) cs.onPrimaryContainer else cs.onSurfaceVariant
                )
            }
            Switch(checked = on, onCheckedChange = null)
        }
    }
}
