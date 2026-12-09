package app.dpadmouse.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dpadmouse.DLog
import app.dpadmouse.DebugTools
import app.dpadmouse.MouseHub
import app.dpadmouse.R
import app.dpadmouse.Strings

@Composable
fun DiagnosticsScreen(nav: Nav) {
    val ctx = LocalContext.current
    rememberHubTick()
    val prefs = MouseHub.prefs
    var rev by remember { mutableIntStateOf(0) }
    var report by remember { mutableStateOf<String?>(null) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    @Suppress("UNUSED_EXPRESSION") rev

    PrefScreen(Strings.sectionDiagnostic) {
        PrefGroup {
            row {
                PrefRow(
                    Strings.keyCaptureRowName, it,
                    summary = when {
                        !MouseHub.keysReady -> Strings.keyCaptureInactive
                        prefs.grabOnly -> Strings.keyCaptureViaGrab
                        else -> Strings.keyCaptureViaA11y
                    }
                )
            }
            row {
                PrefRow(
                    Strings.remoteRowName, it,
                    summary = prefs.grabDevices().firstOrNull() ?: Strings.remoteNone
                )
            }
            row {
                PrefRow(
                    Strings.a11yServiceRowName, it,
                    summary = when {
                        prefs.grabOnly -> Strings.a11yNotUsed
                        MouseHub.serviceActive() -> Strings.a11yRunning
                        else -> Strings.a11yNotEnabled
                    },
                    enabled = !prefs.grabOnly,
                    onClick = {
                        toast(Strings.a11yEnablingToast)
                        MouseHub.enableAccessibilityService { r ->
                            r.onFailure { e -> toast(Strings.a11yFailedToast(e.message.orEmpty())) }
                            rev++
                        }
                    }
                )
            }
            row {
                PrefRow(
                    Strings.backgroundRowName, it,
                    summary = if (MouseHub.backgroundAllowed()) Strings.backgroundAllowed else Strings.backgroundRestricted,
                    enabled = !MouseHub.backgroundAllowed(),
                    onClick = {
                        toast(Strings.backgroundAllowing)
                        MouseHub.allowBackgroundNow { r ->
                            r.onFailure { e -> toast(Strings.connectErrorToast(e.message.orEmpty())) }
                            rev++
                        }
                    }
                )
            }
            row {
                PrefRow(
                    Strings.keepAliveRowName, it,
                    summary = if (MouseHub.mouseModeOn) Strings.keepAliveRunning else Strings.keepAliveStopped
                )
            }
            row {
                PrefRow(
                    Strings.secureRowName, it,
                    summary = if (MouseHub.secureSettingsGranted()) Strings.secureGranted else Strings.secureNotGranted,
                    enabled = !MouseHub.secureSettingsGranted(),
                    onClick = { MouseHub.connect() }
                )
            }
            row { PrefRow(Strings.deviceRowName, it, summary = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}") }
        }

        if (DebugTools.ENABLED) {
            PrefHeader(Strings.sectionDebug)
            PrefGroup {
                row {
                    PrefRow(
                        Strings.diagnoseRowName, it, summary = Strings.diagnoseRowDesc,
                        onClick = {
                            MouseHub.execOnce("id; getprop ro.build.version.release; ls -l \$(which hid)") { r ->
                                report = Strings.diagnosePrefix + r.getOrElse { e -> Strings.diagnoseErrorPrefix + e.message }
                            }
                        }
                    )
                }
                row {
                    PrefRow(
                        Strings.openLogRowName, it, summary = Strings.openLogRowDesc,
                        onClick = { nav.push(Route.LOG) }, trailing = { Chevron() }
                    )
                }
            }
        }
    }

    report?.let { text ->
        AlertDialog(
            onDismissRequest = { report = null },
            text = { Text(text) },
            confirmButton = { ExpButton(Strings.closeBtn, onClick = { report = null }, kind = BtnKind.TEXT) }
        )
    }
}

/** Debug build only: the in-app log, with copy, save and clear. */
@Composable
fun LogScreen() {
    val ctx = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") rev
    val lines = DLog.snapshot().takeLast(300)

    PrefScreen(Strings.logTitle) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpButton("", onClick = { rev++ }, kind = BtnKind.OUTLINED, icon = R.drawable.ic_refresh)
            ExpButton(Strings.logCopyBtn, kind = BtnKind.OUTLINED, onClick = {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("log", DLog.dumpAll()))
                Toast.makeText(ctx, Strings.logCopiedToast, Toast.LENGTH_SHORT).show()
            })
            ExpButton(Strings.logSaveBtn, kind = BtnKind.OUTLINED, onClick = {
                DebugTools.saveLog(ctx, DLog.dumpAll()) { msg ->
                    Toast.makeText(ctx, Strings.logSavedPrefix + msg, Toast.LENGTH_LONG).show()
                }
            })
            ExpButton(Strings.logClearBtn, onClick = { DLog.clear(); rev++ }, kind = BtnKind.OUTLINED)
        }
        Column {
            lines.forEach { Text(it.text, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        }
    }
}
