package app.dpadmouse.ui

import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.dpadmouse.MouseHub
import app.dpadmouse.Prefs
import app.dpadmouse.Strings
import app.dpadmouse.shell.AdbBackend
import app.dpadmouse.shell.AdbDiscovery
import app.dpadmouse.shell.AdbMode
import app.dpadmouse.shell.ShizukuBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

private enum class Stage { CHOOSE, WORKING, PAIR, MANUAL, FAILED }

private sealed interface Outcome {
    data object Done : Outcome
    data object NeedsPairing : Outcome
    class Failed(val message: String) : Outcome
}

private const val SHIZUKU_REQUEST = 4711

/**
 * First-run setup and the connection page. "Automatic" only asks for permission (Shizuku, or the local ADB
 * authorization) and does everything else itself; "Manual" lets the user enter every detail.
 */
@Composable
fun SetupScreen(nav: Nav) {
    val ctx = LocalContext.current
    val prefs = MouseHub.prefs
    val scope = rememberCoroutineScope()
    rememberHubTick()
    var stage by remember { mutableStateOf(Stage.CHOOSE) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }

    fun run(block: suspend () -> Outcome) {
        stage = Stage.WORKING
        job = scope.launch {
            when (val o = block()) {
                Outcome.Done -> { prefs.setupDone = true; nav.home() }
                Outcome.NeedsPairing -> stage = Stage.PAIR
                is Outcome.Failed -> { error = o.message; stage = Stage.FAILED }
            }
        }
    }

    BackHandler(enabled = stage != Stage.CHOOSE) {
        job?.cancel()
        stage = Stage.CHOOSE
    }

    PrefScreen(Strings.setupTitle) {
        when (stage) {
            Stage.CHOOSE -> Choose(
                onAuto = { run { autoConnect(ctx) { status = it } } },
                onManual = { stage = Stage.MANUAL }
            )
            Stage.WORKING -> Working(status)
            Stage.PAIR -> PairStage(onPaired = { run { connectAndWait() } })
            Stage.MANUAL -> Manual(
                onConnect = { run { manualConnect { status = it } } },
                onPairedConnect = { run { connectAndWait() } }
            )
            Stage.FAILED -> Failed(
                message = error,
                onRetry = { run { autoConnect(ctx) { status = it } } },
                onManual = { stage = Stage.MANUAL }
            )
        }
    }
}

@Composable
private fun Choose(onAuto: () -> Unit, onManual: () -> Unit) {
    val connected = MouseHub.state == MouseHub.State.CONNECTED
    if (connected) {
        PrefGroup {
            row {
                PrefRow(
                    Strings.statusRowName, it, summary = Strings.statusConnected + (MouseHub.backendLabel?.let { l -> "\n$l" } ?: ""),
                    onClick = { MouseHub.disconnect() }, trailing = { KeyChip(Strings.disconnectBtn) }
                )
            }
        }
    }
    val wide = LocalConfiguration.current.screenWidthDp >= 700
    val a: @Composable (Modifier) -> Unit = { m ->
        OptionCard(Strings.setupAutoTitle, Strings.setupAutoDesc, emphasized = true, modifier = m, onClick = onAuto)
    }
    val b: @Composable (Modifier) -> Unit = { m ->
        OptionCard(Strings.setupManualTitle, Strings.setupManualDesc, emphasized = false, modifier = m, onClick = onManual)
    }
    if (wide) {
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            a(Modifier.weight(1f)); b(Modifier.weight(1f))
        }
    } else {
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            a(Modifier.fillMaxWidth()); b(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OptionCard(title: String, desc: String, emphasized: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = if (emphasized) cs.primaryContainer else cs.surfaceContainerHigh,
        contentColor = if (emphasized) cs.onPrimaryContainer else cs.onSurface,
        border = if (focused) BorderStroke(3.dp, cs.primary) else null,
        interactionSource = src
    ) {
        Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(desc, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Working(status: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        LoadingIndicator()
        Text(status, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Failed(message: String, onRetry: () -> Unit, onManual: () -> Unit) {
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.errorContainer) {
            Text(
                Strings.connectErrorToast(message),
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(Strings.retryBtn) }
        OutlinedButton(onClick = onManual, modifier = Modifier.fillMaxWidth()) { Text(Strings.setupManualTitle) }
    }
}

@Composable
private fun PairStage(onPaired: () -> Unit) {
    PrefHeader(Strings.pairingTitle)
    PairingForm(onPaired)
}

@Composable
private fun Manual(onConnect: () -> Unit, onPairedConnect: () -> Unit) {
    val prefs = MouseHub.prefs
    var rev by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<String?>(null) }
    var typeDialog by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    @Suppress("UNUSED_EXPRESSION") rev
    val shizuku = prefs.method == Prefs.METHOD_SHIZUKU

    PrefHeader(Strings.methodRowName)
    PrefGroup {
        row { PrefRow(Strings.methodAdb, it, onClick = { prefs.method = Prefs.METHOD_ADB; rev++ }, trailing = { RadioButton(!shizuku, null) }) }
        row {
            PrefRow(
                Strings.methodShizuku, it,
                summary = if (ShizukuBackend.available()) null else Strings.shizukuNotRunning,
                onClick = { prefs.method = Prefs.METHOD_SHIZUKU; rev++ },
                trailing = { RadioButton(shizuku, null) }
            )
        }
    }

    if (!shizuku) {
        PrefHeader(Strings.sectionLocalAdb)
        PrefGroup {
            row {
                PrefRow(
                    Strings.modeRowName, it, summary = modeLabel(prefs.adbMode),
                    onClick = { typeDialog = true }
                )
            }
            row { PrefRow(Strings.addressRowName, it, summary = prefs.host, onClick = { edit = "host" }) }
            row {
                PrefRow(Strings.portRowName, it, summary = prefs.port.toString() + "\n" + Strings.portRowDesc, onClick = { edit = "port" })
            }
        }
        PrefHeader(Strings.pairingTitle)
        PairingForm(onPairedConnect)
    }
    PrefHeader("")
    Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) { Text(Strings.connectBtn) }

    edit?.let { field ->
        TextEditDialog(
            title = if (field == "host") Strings.addressRowName else Strings.portRowName,
            initial = if (field == "host") prefs.host else prefs.port.toString(),
            numeric = field == "port",
            onDismiss = { edit = null },
            onOk = { value ->
                if (field == "host") {
                    if (value.isNotBlank()) prefs.host = value.trim()
                    edit = null
                } else {
                    val p = value.toIntOrNull()
                    if (p == null || p !in 1..65535) {
                        Toast.makeText(ctx, Strings.invalidPortToast, Toast.LENGTH_SHORT).show()
                    } else {
                        prefs.port = p
                        edit = null
                    }
                }
                rev++
            }
        )
    }
    if (typeDialog) {
        AlertDialog(
            onDismissRequest = { typeDialog = false },
            title = { Text(Strings.modeRowName) },
            text = {
                Column {
                    AdbMode.entries.forEach { m ->
                        TextButton(onClick = { prefs.adbMode = m; typeDialog = false; rev++ }) { Text(modeLabel(m)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { typeDialog = false }) { Text(Strings.cancelBtn) } }
        )
    }
}

private fun modeLabel(m: AdbMode) = when (m) {
    AdbMode.AUTO -> Strings.modeAuto
    AdbMode.TCP -> Strings.modeTcp
    AdbMode.TLS -> Strings.modeTls
}

/** Wireless debugging pairing: the pairing port is found automatically while this form is shown. */
@Composable
private fun PairingForm(onPaired: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val d = AdbDiscovery(ctx, AdbDiscovery.PAIRING) { p -> if (p != null) port = p.toString() }
        d.start()
        onDispose { d.stop() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(Strings.pairingDesc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = port, onValueChange = { port = it.filter(Char::isDigit) },
            label = { Text(Strings.pairingPort) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = code, onValueChange = { code = it.filter(Char::isDigit).take(6) },
            label = { Text(Strings.pairingCode) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = !busy && port.isNotEmpty() && code.length == 6,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { AdbBackend.pair(ctx, MouseHub.prefs.host, port.toInt(), code) }
                    busy = false
                    r.onSuccess {
                        Toast.makeText(ctx, Strings.pairedToast, Toast.LENGTH_SHORT).show()
                        onPaired()
                    }.onFailure {
                        Toast.makeText(ctx, Strings.connectErrorToast(it.message.orEmpty()), Toast.LENGTH_LONG).show()
                    }
                }
            }
        ) { Text(Strings.pairBtn) }
    }
}

@Composable
private fun TextEditDialog(title: String, initial: String, numeric: Boolean, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value, onValueChange = { value = it }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Uri)
            )
        },
        confirmButton = { TextButton(onClick = { onOk(value) }) { Text(Strings.okBtn) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.cancelBtn) } }
    )
}

// ---------------------------------------------------------------------- connection flows

/** Shizuku when it is running (one permission prompt), otherwise the local adbd (plain TCP, then wireless debugging). */
private suspend fun autoConnect(ctx: Context, report: (String) -> Unit): Outcome {
    val prefs = MouseHub.prefs
    if (ShizukuBackend.available()) {
        var ok = ShizukuBackend.granted()
        if (!ok) {
            report(Strings.stepShizuku)
            ok = requestShizuku()
        }
        if (ok) {
            prefs.method = Prefs.METHOD_SHIZUKU
            report(Strings.statusConnecting)
            return connectAndWait()
        }
    }
    prefs.method = Prefs.METHOD_ADB
    prefs.adbMode = AdbMode.AUTO
    prefs.host = "127.0.0.1"
    prefs.port = 5555
    report(Strings.stepAdb)
    return connectAndWait()
}

private suspend fun manualConnect(report: (String) -> Unit): Outcome {
    val prefs = MouseHub.prefs
    if (prefs.method == Prefs.METHOD_SHIZUKU) {
        if (!ShizukuBackend.available()) return Outcome.Failed(Strings.shizukuNotRunning)
        if (!ShizukuBackend.granted()) {
            report(Strings.stepShizuku)
            if (!requestShizuku()) return Outcome.Failed(Strings.shizukuDenied)
        }
    } else {
        report(Strings.stepAdb)
    }
    return connectAndWait()
}

private suspend fun connectAndWait(): Outcome {
    MouseHub.connect()
    delay(300)
    withTimeoutOrNull(120_000) { while (MouseHub.state == MouseHub.State.CONNECTING) delay(250) }
    return when {
        MouseHub.state == MouseHub.State.CONNECTED -> Outcome.Done
        MouseHub.needsPairing -> Outcome.NeedsPairing
        else -> Outcome.Failed(MouseHub.lastError.orEmpty())
    }
}

private suspend fun requestShizuku(): Boolean {
    if (Shizuku.shouldShowRequestPermissionRationale()) return false // denied with "don't ask again"
    return suspendCancellableCoroutine { cont ->
        val l = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != SHIZUKU_REQUEST) return
                Shizuku.removeRequestPermissionResultListener(this)
                if (cont.isActive) cont.resume(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        Shizuku.addRequestPermissionResultListener(l)
        cont.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(l) }
        Shizuku.requestPermission(SHIZUKU_REQUEST)
    }
}
