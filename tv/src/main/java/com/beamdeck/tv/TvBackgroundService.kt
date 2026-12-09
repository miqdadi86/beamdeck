package com.beamdeck.tv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.beamdeck.tv.net.HubClient
import com.beamdeck.tv.net.HubDiscovery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Keeps the TV receiver and remote link alive without the TV UI being open. */
class TvBackgroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var discovery: HubDiscovery
    private val client: HubClient get() = (application as TvApp).client

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForegroundCompat()

        discovery = HubDiscovery(this)
        discovery.start()

        // Reconnect using the saved token/host after a reboot or network change.
        scope.launch {
            discovery.hubs.collectLatest { hubs ->
                if (client.status.value is HubClient.Status.Idle ||
                    client.status.value is HubClient.Status.Failed
                ) {
                    val saved = client.lastHost
                    val found = hubs.firstOrNull { it.host == saved } ?: hubs.firstOrNull()
                    if (found != null) client.connect(found.host, found.port)
                }
            }
        }

        scope.launch {
            while (isActive) {
                val status = client.status.value
                if (status is HubClient.Status.Idle || status is HubClient.Status.Failed) {
                    val host = client.lastHost
                    if (host != null) client.connect(host, client.lastPort)
                }
                delay(RECONNECT_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        // A number of Android 5 TV launchers stop the app task and its service
        // together unless it is explicitly scheduled again.
        start(applicationContext, 1500L)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        discovery.stop()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.background_receiver_running))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // Some TV launchers block notifications; the receiver can still work.
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.background_receiver_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) },
        )
    }

    companion object {
        private const val CHANNEL_ID = "beamdeck_tv_receiver"
        private const val NOTIFICATION_ID = 5201
        private const val RECONNECT_INTERVAL_MS = 5_000L

        fun start(context: Context, delayMs: Long = 0L) {
            val intent = Intent(context, TvBackgroundService::class.java)
            if (delayMs <= 0L) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    runCatching { ContextCompat.startForegroundService(context, intent) }
                }, delayMs)
            }
        }
    }
}
