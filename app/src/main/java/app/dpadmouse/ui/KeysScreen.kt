package app.dpadmouse.ui

import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.dpadmouse.MouseHub
import app.dpadmouse.Prefs
import app.dpadmouse.Strings
import app.dpadmouse.service.ScanMap

/** Readable name of an Android key code, "Not used" for none. */
fun keyLabel(code: Int): String =
    if (code == KeyEvent.KEYCODE_UNKNOWN) Strings.notUsedKeyName
    else KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").lowercase().replace('_', ' ')
        .replaceFirstChar { it.uppercase() }

private val ARROWS = setOf(
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
)

private class Slot(
    val title: String,
    val get: (Prefs) -> Int,
    val set: (Prefs, Int) -> Unit
)

private fun slots() = listOf(
    Slot(Strings.slotToggleTitle, { it.toggleKey }, { p, k -> p.toggleKey = k }),
    Slot(Strings.slotLeftClickTitle, { it.clickKey }, { p, k -> p.clickKey = k }),
    Slot(Strings.slotRightClickTitle, { it.rightClickKey }, { p, k -> p.rightClickKey = k }),
    Slot(Strings.slotMiddleClickTitle, { it.middleClickKey }, { p, k -> p.middleClickKey = k }),
    Slot(Strings.slotScrollUpTitle, { it.scrollUpKey }, { p, k -> p.scrollUpKey = k }),
    Slot(Strings.slotScrollDownTitle, { it.scrollDownKey }, { p, k -> p.scrollDownKey = k }),
    Slot(Strings.slotScrollLeftTitle, { it.scrollLeftKey }, { p, k -> p.scrollLeftKey = k }),
    Slot(Strings.slotScrollRightTitle, { it.scrollRightKey }, { p, k -> p.scrollRightKey = k })
)

@Composable
fun KeysScreen() {
    val prefs = MouseHub.prefs
    val ctx = LocalContext.current
    val all = remember { slots() }
    var rev by remember { mutableIntStateOf(0) }
    var learning by remember { mutableStateOf<Slot?>(null) }

    PrefScreen(Strings.mapKeysTitle) {
        PrefGroup {
            all.forEach { slot ->
                row { shape ->
                    @Suppress("UNUSED_EXPRESSION") rev
                    PrefRow(
                        slot.title, shape,
                        onClick = { learning = slot },
                        onLongClick = {
                            slot.set(prefs, KeyEvent.KEYCODE_UNKNOWN)
                            MouseHub.refreshGrabKeys()
                            Toast.makeText(ctx, Strings.keyClearedToast(slot.title), Toast.LENGTH_SHORT).show()
                            rev++
                        },
                        trailing = { KeyChip(keyLabel(slot.get(prefs))) }
                    )
                }
            }
        }
        PrefHeader("")
        OutlinedButton(
            onClick = { prefs.resetKeys(); MouseHub.refreshGrabKeys(); rev++ },
            modifier = Modifier.fillMaxWidth()
        ) { Text(Strings.resetDefaultsBtn) }
    }

    learning?.let { slot ->
        LearnKeyDialog(
            title = slot.title,
            allowClear = true,
            onClear = {
                slot.set(prefs, KeyEvent.KEYCODE_UNKNOWN)
                MouseHub.refreshGrabKeys()
                learning = null
                rev++
            },
            onDismiss = { learning = null },
            onKey = { code, scan, device ->
                when {
                    code in ARROWS -> Unit
                    ScanMap.isProtected(prefs, scan, code) ->
                        Toast.makeText(ctx, Strings.keyProtectedToast(keyLabel(code)), Toast.LENGTH_SHORT).show()
                    else -> {
                        slot.set(prefs, code)
                        if (scan > 0) prefs.learnScan(scan, code)
                        device?.let { prefs.addGrabDevice(it) }
                        MouseHub.refreshGrabKeys()
                        learning = null
                        rev++
                    }
                }
            }
        )
    }
}

@Composable
fun KeyChip(text: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

/**
 * Waits for a key on the controller. While open, the accessibility service and the grab helper release
 * every key, so the pressed key (even the mouse on/off key) reaches this dialog. Back cancels.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LearnKeyDialog(
    title: String,
    allowClear: Boolean,
    onKey: (code: Int, scan: Int, device: String?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    DisposableEffect(Unit) {
        MouseHub.learningKeys = true
        onDispose { MouseHub.learningKeys = false }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(dismissOnClickOutside = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.focusRequester(focus).focusable().onPreviewKeyEvent { ev ->
                val k = ev.nativeKeyEvent
                when {
                    k.keyCode == KeyEvent.KEYCODE_BACK -> false
                    k.action == KeyEvent.ACTION_DOWN && k.repeatCount == 0 -> {
                        onKey(k.keyCode, k.scanCode, k.device?.name)
                        true
                    }
                    else -> true
                }
            }
        ) {
            Column(
                Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                LoadingIndicator()
                Text(
                    Strings.learnMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (allowClear) TextButton(onClick = onClear) { Text(Strings.dontUseKeyBtn) }
                    Button(onClick = onDismiss) { Text(Strings.cancelBtn) }
                }
            }
        }
    }
}
