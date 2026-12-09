package app.dpadmouse.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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

private enum class Stage { CHOOSE, WORKING, PAIR, FAILED }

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
    val prefs = MouseHub.prefs
    val scope = rememberCoroutineScope()
    rememberHubTick()
    var stage by remember { mutableStateOf(Stage.CHOOSE) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var method by remember { mutableStateOf(Prefs.METHOD_ADB) }

    fun run(m: String) {
        method = m
        stage = Stage.WORKING
        job = scope.launch {
            val o = if (m == Prefs.METHOD_SHIZUKU) shizukuConnect { status = it } else adbConnect { status = it }
            when (o) {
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
            Stage.CHOOSE -> Choose(onAdb = { run(Prefs.METHOD_ADB) }, onShizuku = { run(Prefs.METHOD_SHIZUKU) })
            Stage.WORKING -> Working(status)
            Stage.PAIR -> PairStage(onPaired = { run(Prefs.METHOD_ADB) })
            Stage.FAILED -> Failed(message = error, onRetry = { run(method) })
        }
    }
}

@Composable
private fun Choose(onAdb: () -> Unit, onShizuku: () -> Unit) {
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
    val shizuku = if (ShizukuBackend.available()) Strings.setupShizukuDesc else Strings.shizukuNotRunning
    val a: @Composable (Modifier) -> Unit = { m ->
        OptionCard(Strings.methodAdb, Strings.setupAdbDesc, emphasized = true, modifier = m, onClick = onAdb)
    }
    val b: @Composable (Modifier) -> Unit = { m ->
        OptionCard(Strings.methodShizuku, shizuku, emphasized = false, modifier = m, onClick = onShizuku)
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
private fun Failed(message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.errorContainer) {
            Text(
                Strings.connectErrorToast(message),
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(Strings.retryBtn) }
    }
}

@Composable
private fun PairStage(onPaired: () -> Unit) {
    PrefHeader(Strings.pairingTitle)
    PairingForm(onPaired)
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
                    val r = withContext(Dispatchers.IO) { AdbBackend.pair(ctx, "127.0.0.1", port.toInt(), code) }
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

// ---------------------------------------------------------------------- connection flows

/** Local adbd: plain TCP or wireless debugging; the system asks the user to allow debugging. */
private suspend fun adbConnect(report: (String) -> Unit): Outcome {
    MouseHub.prefs.method = Prefs.METHOD_ADB
    report(Strings.stepAdb)
    return connectAndWait()
}

/** Shizuku: one permission prompt. */
private suspend fun shizukuConnect(report: (String) -> Unit): Outcome {
    if (!ShizukuBackend.available()) return Outcome.Failed(Strings.shizukuNotRunning)
    if (!ShizukuBackend.granted()) {
        report(Strings.stepShizuku)
        if (!requestShizuku()) return Outcome.Failed(Strings.shizukuDenied)
    }
    MouseHub.prefs.method = Prefs.METHOD_SHIZUKU
    report(Strings.statusConnecting)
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
