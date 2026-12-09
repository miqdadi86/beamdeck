package com.beamdeck.phone.service

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.beamdeck.phone.BeamApp
import com.beamdeck.phone.Hub
import com.beamdeck.phone.MainActivity
import com.beamdeck.phone.R
import com.beamdeck.phone.mirror.MirrorSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps the hub alive while the phone is locked or the app is in background,
 * and hosts the MediaProjection foreground-service type needed for mirroring.
 */
class HubService : Service() {

    private val hub by lazy { Hub.get(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundSafely(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        hub.refreshNetwork()
        hub.start()
        scope.launch {
            combine(hub.running, hub.localIp, hub.receivers, hub.mirroring) { _, _, _, _ -> Unit }
                .collect { notifyState() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                hub.stop()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_RESTART -> {
                hub.stop()
                hub.start()
            }

            ACTION_REFRESH -> hub.refreshNetwork()
            ACTION_STOP_MIRROR -> hub.stopMirror()
            ACTION_START_MIRROR -> handleStartMirror(intent)
        }
        notifyState()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun handleStartMirror(intent: Intent) {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_DATA)
        }
        if (resultCode != Activity.RESULT_OK || data == null) {
            hub.emit("لم يتم منح إذن بث الشاشة", error = true)
            return
        }
        startForegroundSafely(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )
        val settings = MirrorSettings.PRESETS.getOrElse(hub.mirrorPreset.value) { MirrorSettings() }
        hub.startMirror(resultCode, data, settings)
    }

    private fun notifyState() {
        val type = if (hub.mirroring.value) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
        startForegroundSafely(type)
    }

    private fun startForegroundSafely(type: Int) {
        val safeType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            type
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), safeType)
        } catch (_: Exception) {
            // On very old devices or when notifications are blocked, keep the
            // service running anyway: the server is still reachable.
        }
    }

    private fun buildNotification(): Notification {
        val host = hub.localIp.value
        val subtitle = if (host != null) {
            getString(R.string.notification_running_at, host, hub.port.value)
        } else {
            getString(R.string.notification_no_network)
        }
        val title = if (hub.mirroring.value) {
            getString(R.string.notification_mirroring)
        } else {
            getString(R.string.notification_title)
        }

        val content = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, HubService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, BeamApp.HUB_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(content)
            .addAction(0, getString(R.string.action_stop), stop)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4711
        private const val ACTION_STOP = "com.beamdeck.phone.STOP"
        private const val ACTION_RESTART = "com.beamdeck.phone.RESTART"
        private const val ACTION_REFRESH = "com.beamdeck.phone.REFRESH"
        private const val ACTION_START_MIRROR = "com.beamdeck.phone.START_MIRROR"
        private const val ACTION_STOP_MIRROR = "com.beamdeck.phone.STOP_MIRROR"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "result_data"

        fun start(context: Context) {
            val intent = Intent(context, HubService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, HubService::class.java).setAction(ACTION_STOP))
        }

        fun refresh(context: Context) {
            context.startService(Intent(context, HubService::class.java).setAction(ACTION_REFRESH))
        }

        fun startMirror(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, HubService::class.java)
                .setAction(ACTION_START_MIRROR)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopMirror(context: Context) {
            context.startService(Intent(context, HubService::class.java).setAction(ACTION_STOP_MIRROR))
        }
    }
}
