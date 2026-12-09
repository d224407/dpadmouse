package app.dpadmouse.ui

import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.LocalContext
import app.dpadmouse.MouseHub
import app.dpadmouse.Strings

/** Keys that are never blocked: the built-in ones plus the user's own list (select a key to remove it). */
@Composable
fun ProtectedScreen() {
    val prefs = MouseHub.prefs
    val ctx = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    @Suppress("UNUSED_EXPRESSION") rev
    val custom = prefs.whitelist().entries.sortedBy { it.key }

    PrefScreen(Strings.whitelistRowName) {
        PrefGroup {
            row { PrefRow(Strings.protectedBuiltin, it) }
            custom.forEach { (scan, key) ->
                row { shape ->
                    PrefRow(
                        keyLabel(key), shape, summary = "scan $scan",
                        onClick = { prefs.removeWhitelist(scan); MouseHub.refreshGrabKeys(); rev++ },
                        trailing = { KeyChip(Strings.removeBtn) }
                    )
                }
            }
        }
        PrefHeader("")
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text(Strings.whitelistAddBtn) }
    }

    if (adding) {
        LearnKeyDialog(
            title = Strings.whitelistAddBtn,
            allowClear = false,
            onClear = {},
            onDismiss = { adding = false },
            onKey = { code, scan, _ ->
                if (code == KeyEvent.KEYCODE_UNKNOWN || scan <= 0) {
                    Toast.makeText(ctx, Strings.keyUnreadableToast, Toast.LENGTH_SHORT).show()
                } else {
                    prefs.addWhitelist(scan, code)
                    MouseHub.refreshGrabKeys()
                    adding = false
                    rev++
                }
            }
        )
    }
}
