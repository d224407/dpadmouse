@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.dpadmouse.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.dpadmouse.MouseHub
import app.dpadmouse.Prefs
import app.dpadmouse.R
import app.dpadmouse.Strings
import app.dpadmouse.service.PairingService
import app.dpadmouse.shell.AdbBackend
import app.dpadmouse.shell.AdbDiscovery
import app.dpadmouse.shell.PairingInput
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
 * authorization) and does everything else itself; "Pair with code" handles wireless debugging pairing.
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
            Stage.CHOOSE -> Choose(
                onAdb = { run(Prefs.METHOD_ADB) },
                onShizuku = { run(Prefs.METHOD_SHIZUKU) },
                onPair = { stage = Stage.PAIR }
            )
            Stage.WORKING -> Working(status)
            Stage.PAIR -> PairStage(onPaired = { run(Prefs.METHOD_ADB) })
            Stage.FAILED -> Failed(message = error, onRetry = { run(method) })
        }
    }
}

@Composable
private fun Choose(onAdb: () -> Unit, onShizuku: () -> Unit, onPair: () -> Unit) {
    val connected = MouseHub.state == MouseHub.State.CONNECTED
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (connected) {
            PrefGroup {
                row {
                    PrefRow(
                        Strings.statusRowName, it,
                        summary = Strings.statusConnected + (MouseHub.backendLabel?.let { l -> "\n$l" } ?: ""),
                        onClick = { MouseHub.disconnect() }, trailing = { KeyChip(Strings.disconnectBtn) }
                    )
                }
            }
        }
        OptionCard(Strings.methodAdb, Strings.setupAdbDesc, emphasized = true, onClick = onAdb)
        OptionCard(Strings.pairWithCodeTitle, Strings.pairWithCodeDesc, emphasized = false, onClick = onPair)
        OptionCard(
            Strings.methodShizuku,
            if (ShizukuBackend.available()) Strings.setupShizukuDesc else Strings.shizukuNotRunning,
            emphasized = false, onClick = onShizuku
        )
    }
}

@Composable
private fun OptionCard(title: String, desc: String, emphasized: Boolean, onClick: () -> Unit) {
    ExpCard(onClick = onClick, emphasized = emphasized) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(desc, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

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
    val tv = LocalIsTv.current
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.errorContainer) {
            Text(
                Strings.connectErrorToast(message),
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
        ExpButton(Strings.retryBtn, onRetry, Modifier.fillMaxWidth().autoFocus(tv))
    }
}

// ---------------------------------------------------------------------- pairing

private enum class Field { PORT, CODE }

/**
 * Wireless debugging pairing. The pairing port is found over mDNS while this page is shown and the pairing
 * starts by itself once port and 6-digit code are known. Phones can also type the code in a notification;
 * TVs get an on-screen number pad so a remote is enough.
 */
@Composable
private fun PairStage(onPaired: () -> Unit) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(Field.CODE) }

    DisposableEffect(Unit) {
        val d = AdbDiscovery(ctx, AdbDiscovery.PAIRING) { p -> if (p != null) port = p.toString() }
        d.start()
        onDispose { d.stop() }
    }

    fun submit() {
        val p = PairingInput.portOrNull(port) ?: return
        if (busy || code.length != PairingInput.CODE_LENGTH) return
        val c = code
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { AdbBackend.pair(ctx, "127.0.0.1", p, c) }
            busy = false
            r.onSuccess {
                Toast.makeText(ctx, Strings.pairedToast, Toast.LENGTH_SHORT).show()
                onPaired()
            }.onFailure {
                Toast.makeText(ctx, Strings.connectErrorToast(it.message.orEmpty()), Toast.LENGTH_LONG).show()
                code = ""
            }
        }
    }
    LaunchedEffect(code, port) { if (PairingInput.isReady(port, code)) submit() }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            PairingService.start(ctx)
            openDeveloperOptions(ctx)
        } else {
            Toast.makeText(ctx, Strings.notificationDeniedToast, Toast.LENGTH_SHORT).show()
        }
    }

    PrefHeader(Strings.pairingTitle)
    Text(
        Strings.pairingDesc,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
    Spacer(Modifier.size(8.dp))

    if (tv) {
        PrefGroup {
            row {
                PrefRow(
                    Strings.pairingServiceRow, it,
                    summary = if (port.isNotEmpty()) Strings.pairingPortFound(port) else Strings.pairingNotFound
                )
            }
            row {
                PrefRow(
                    Strings.pairingPort, it, summary = port.ifEmpty { "-" },
                    onClick = { field = Field.PORT },
                    trailing = { if (field == Field.PORT) Icon(painterResource(R.drawable.ic_check), null) }
                )
            }
            row {
                PrefRow(
                    Strings.pairingCode, it, summary = code.ifEmpty { "-" },
                    onClick = { field = Field.CODE },
                    trailing = { if (field == Field.CODE) Icon(painterResource(R.drawable.ic_check), null) }
                )
            }
        }
        Spacer(Modifier.size(16.dp))
        NumPad(
            onDigit = { d ->
                if (field == Field.PORT) port = PairingInput.cleanPort(port + d)
                else code = PairingInput.cleanCode(code + d)
            },
            onBackspace = {
                if (field == Field.PORT) port = port.dropLast(1) else code = code.dropLast(1)
            }
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (port.isNotEmpty()) Strings.pairingPortFound(port) else Strings.pairingNotFound,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            OutlinedTextField(
                value = port, onValueChange = { port = PairingInput.cleanPort(it) },
                label = { Text(Strings.pairingPort) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = code, onValueChange = { code = PairingInput.cleanCode(it) },
                label = { Text(Strings.pairingCode) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Spacer(Modifier.size(16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (busy) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { LoadingIndicator() }
        }
        ExpButton(
            Strings.pairBtn, onClick = { submit() }, modifier = Modifier.fillMaxWidth(),
            enabled = !busy && PairingInput.isReady(port, code), icon = R.drawable.ic_link
        )
        ExpButton(
            Strings.openDevSettingsBtn, onClick = { openDeveloperOptions(ctx) },
            modifier = Modifier.fillMaxWidth(), kind = BtnKind.TONAL, icon = R.drawable.ic_settings
        )
        if (!tv) {
            ExpButton(
                Strings.pairFromNotificationBtn,
                onClick = {
                    if (PairingService.canNotify(ctx)) {
                        PairingService.start(ctx)
                        openDeveloperOptions(ctx)
                    } else {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                modifier = Modifier.fillMaxWidth(), kind = BtnKind.OUTLINED
            )
        }
    }
}

private fun openDeveloperOptions(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, Strings.connectErrorToast("Developer options"), Toast.LENGTH_SHORT).show()
    }
}

/** On-screen number pad: lets a TV remote enter the port and pairing code. */
@Composable
private fun NumPad(onDigit: (Char) -> Unit, onBackspace: () -> Unit) {
    val rows = listOf("123", "456", "789")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                r.forEach { d ->
                    ExpButton(
                        d.toString(), onClick = { onDigit(d) },
                        modifier = Modifier.weight(1f).heightIn(min = 64.dp), kind = BtnKind.TONAL
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            ExpButton("0", onClick = { onDigit('0') }, modifier = Modifier.weight(1f).heightIn(min = 64.dp), kind = BtnKind.TONAL)
            ExpButton(
                "", onClick = onBackspace, modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                kind = BtnKind.OUTLINED, icon = R.drawable.ic_backspace
            )
        }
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
