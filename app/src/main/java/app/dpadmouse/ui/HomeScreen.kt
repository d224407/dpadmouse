@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.dpadmouse.ui

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.dpadmouse.BuildConfig
import app.dpadmouse.MouseHub
import app.dpadmouse.R
import app.dpadmouse.Strings
import app.dpadmouse.Updater

@Composable
fun HomeScreen(nav: Nav, onLanguage: (String) -> Unit) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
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
                        },
                        trailing = { KeyChip(Strings.updateNowBtn) }
                    )
                }
            }
            row { PrefRow(Strings.versionRowName, it, summary = BuildConfig.VERSION_NAME) }
        }
    }

    if (languageDialog) {
        AlertDialog(
            onDismissRequest = { languageDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text(Strings.languageRowName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Strings.languages.forEach { l ->
                        val selected = l.code == Strings.lang
                        ExpButton(
                            l.name,
                            onClick = { languageDialog = false; onLanguage(l.code) },
                            modifier = Modifier.fillMaxWidth().autoFocus(tv && selected),
                            kind = if (selected) BtnKind.TONAL else BtnKind.TEXT
                        )
                    }
                }
            },
            confirmButton = { ExpButton(Strings.cancelBtn, onClick = { languageDialog = false }, kind = BtnKind.TEXT) }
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
    val on = MouseHub.mouseModeOn
    val desc = when {
        MouseHub.state == MouseHub.State.CONNECTING -> Strings.masterDescConnecting
        on -> Strings.masterDescOn
        MouseHub.state == MouseHub.State.CONNECTED -> Strings.masterDescConnectedOff
        else -> Strings.masterDescDefault
    }
    ExpCard(
        onClick = { MouseHub.toggleFromService() },
        modifier = Modifier.padding(top = 8.dp),
        emphasized = on
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            HeroBadge(on)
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
            ExpSwitch(on)
        }
    }
}

/** Icon in a shape that morphs from a rounded square (off) to a circle (on). */
@Composable
private fun HeroBadge(on: Boolean) {
    val cs = MaterialTheme.colorScheme
    val corner by animateDpAsState(
        targetValue = if (on) 32.dp else 18.dp,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "badge"
    )
    val bg by animateColorAsState(
        targetValue = if (on) cs.primary else cs.surfaceContainerHighest,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "badgeColor"
    )
    Box(
        Modifier.size(64.dp).clip(RoundedCornerShape(corner.value.coerceAtLeast(0f).dp)).background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_mouse), contentDescription = null,
            tint = if (on) cs.onPrimary else cs.onSurfaceVariant, modifier = Modifier.size(32.dp)
        )
    }
}
