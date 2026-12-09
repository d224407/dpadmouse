package app.dpadmouse.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import app.dpadmouse.MouseHub
import app.dpadmouse.Prefs
import app.dpadmouse.R
import app.dpadmouse.Strings
import app.dpadmouse.shell.AdbBackend
import app.dpadmouse.shell.AdbDiscovery
import app.dpadmouse.shell.PairingInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Wireless debugging pairing from a notification. The system pairing dialog closes when it loses the
 * screen, so the code is typed into a notification reply while the dialog stays open (split screen or
 * the notification shade). The pairing port is found over mDNS and shown in the notification.
 */
class PairingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var discovery: AdbDiscovery? = null
    private var timeout: Job? = null
    @Volatile private var port = 0
    @Volatile private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stop()
            ACTION_REPLY -> onReply(intent)
            else -> begin()
        }
        return START_NOT_STICKY
    }

    private fun begin() {
        if (discovery != null) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, Strings.pairingTitle, NotificationManager.IMPORTANCE_DEFAULT)
        )
        val n = build(Strings.pairingWaiting, withInput = true)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, n)
        }
        discovery = AdbDiscovery(this, AdbDiscovery.PAIRING) { p ->
            if (p != null && p != port && !busy) {
                port = p
                update(build(Strings.pairingFound(p), withInput = true))
            }
        }.also { it.start() }
        timeout = scope.launch {
            delay(TIMEOUT_MS)
            stop()
        }
    }

    private fun onReply(intent: Intent) {
        val code = PairingInput.cleanCode(
            RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.toString().orEmpty()
        )
        val p = port
        if (code.length != PairingInput.CODE_LENGTH || p <= 0) {
            update(build(if (p <= 0) Strings.pairingWaiting else Strings.pairingBadCode, withInput = true))
            return
        }
        busy = true
        update(build(Strings.statusConnecting, withInput = false))
        scope.launch {
            val r = AdbBackend.pair(applicationContext, "127.0.0.1", p, code)
            busy = false
            r.onSuccess {
                MouseHub.prefs.method = Prefs.METHOD_ADB
                MouseHub.prefs.setupDone = true
                MouseHub.connect()
                finish(Strings.pairedToast)
            }.onFailure {
                update(build(Strings.connectErrorToast(it.message.orEmpty()), withInput = true))
            }
        }
    }

    /** Replaces the foreground notification by a plain result one and stops. */
    private fun finish(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(ID_RESULT, build(text, withInput = false, ongoing = false))
        stop()
    }

    private fun stop() {
        timeout?.cancel()
        discovery?.stop()
        discovery = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        discovery?.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun update(n: Notification) {
        getSystemService(NotificationManager::class.java).notify(ID, n)
    }

    private fun build(text: String, withInput: Boolean, ongoing: Boolean = true): Notification {
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_link)
            .setContentTitle(Strings.pairingTitle)
            .setContentText(text)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
        if (withInput) {
            val reply = PendingIntent.getService(
                this, 0, Intent(this, PairingService::class.java).setAction(ACTION_REPLY),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            val input = RemoteInput.Builder(KEY_CODE).setLabel(Strings.pairingCode).build()
            b.addAction(
                Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_link), Strings.pairingCode, reply)
                    .addRemoteInput(input)
                    .build()
            )
        }
        if (ongoing) {
            val stopIntent = PendingIntent.getService(
                this, 1, Intent(this, PairingService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            b.addAction(
                Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_check), Strings.cancelBtn, stopIntent).build()
            )
        }
        return b.build()
    }

    companion object {
        private const val CHANNEL = "pairing"
        private const val ID = 2
        private const val ID_RESULT = 3
        private const val KEY_CODE = "pairing_code"
        private const val ACTION_REPLY = "app.dpadmouse.PAIR_REPLY"
        private const val ACTION_STOP = "app.dpadmouse.PAIR_STOP"
        private const val TIMEOUT_MS = 5 * 60_000L

        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, PairingService::class.java))
        }
    }
}
