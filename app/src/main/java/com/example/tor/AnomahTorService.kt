package com.example.tor

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.AnomahApplication
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AnomahTorService : Service() {

    companion object {
        private const val TAG = "AnomahTorService"
        const val CHANNEL_ID = "tor_status_channel"
        const val NOTIFICATION_ID = 1091
        const val ACTION_START = "com.example.tor.ACTION_START"
        const val ACTION_STOP = "com.example.tor.ACTION_STOP"
        const val ACTION_NEW_IDENTITY = "com.example.tor.ACTION_NEW_IDENTITY"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? AnomahApplication ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> {
                collectorJob?.cancel()
                collectorJob = null
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_NEW_IDENTITY -> {
                serviceScope.launch {
                    app.torManager.requestNewIdentity()
                    app.geckoEngineManager.clearAllBrowsingData()
                }
            }
        }

        val initial = app.torManager.torState.value
        val notification = buildNotification(initial)
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to promote AnomahTorService to foreground", e)
            stopSelf()
            return START_NOT_STICKY
        }

        if (collectorJob == null) {
            collectorJob = serviceScope.launch {
                app.torManager.torState.collectLatest { state ->
                    try {
                        val manager = getSystemService(NotificationManager::class.java)
                        manager?.notify(NOTIFICATION_ID, buildNotification(state))
                    } catch (e: Exception) {
                        Log.w(TAG, "Notification update skipped", e)
                    }
                }
            }
        }

        return START_STICKY
    }

    private fun buildNotification(state: TorState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val newIdentityIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AnomahTorService::class.java).apply { action = ACTION_NEW_IDENTITY },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AnomahTorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (state.connectionState) {
            TorConnectionState.DISCONNECTED -> "Anomah Tor • Disconnected"
            TorConnectionState.BOOTSTRAPPING -> "Connecting to Tor… ${state.bootstrapProgress}%"
            TorConnectionState.CONNECTED -> "Anomah Tor • Connected"
            TorConnectionState.ERROR -> "Anomah Tor • Connection Error"
        }

        val text = when (state.connectionState) {
            TorConnectionState.CONNECTED ->
                "SOCKS5 ${state.socksHost}:${state.socksPort} • ${state.circuitPath.size.coerceAtLeast(3)}-hop circuit active"
            TorConnectionState.ERROR -> state.errorMessage ?: "Tap to retry Tor circuit"
            else -> state.bootstrapSummary
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tor_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(state.connectionState != TorConnectionState.DISCONNECTED)
            .addAction(0, "New Identity", newIdentityIntent)
            .addAction(0, "Disconnect", disconnectIntent)

        if (state.connectionState == TorConnectionState.BOOTSTRAPPING) {
            builder.setProgress(100, state.bootstrapProgress, state.bootstrapProgress == 0)
        }

        return builder.build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
