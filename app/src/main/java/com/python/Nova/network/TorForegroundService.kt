package com.python.Nova.network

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
import com.python.Nova.MainActivity
import com.python.Nova.NovaApplication
import com.python.Nova.R

/**
 * Foreground service keeping the built-in Tor daemon alive while Tor mode is enabled.
 * Displays a persistent status notification required by Android for foreground services.
 */
class TorForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_DISCONNECT_TOR -> {
                (applicationContext as? NovaApplication)?.let { app ->
                    app.torManager.stopTor()
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val text = intent?.getStringExtra(EXTRA_STATUS_TEXT) ?: "Tor active"
                val notification = buildNotification(text)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Built-in Tor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Status notification while built-in Tor routing is active."
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TorForegroundService::class.java).apply {
                action = ACTION_DISCONNECT_TOR
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.nova_app_logo)
            .setContentTitle("Nova Tor")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Stop Tor", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "nova_tor_service"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_START_UPDATE = "com.python.Nova.TOR_START_UPDATE"
        private const val ACTION_STOP = "com.python.Nova.TOR_STOP"
        private const val ACTION_DISCONNECT_TOR = "com.python.Nova.TOR_DISCONNECT"
        private const val EXTRA_STATUS_TEXT = "status_text"

        fun startOrUpdate(context: Context, statusText: String) {
            val intent = Intent(context, TorForegroundService::class.java).apply {
                action = ACTION_START_UPDATE
                putExtra(EXTRA_STATUS_TEXT, statusText)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, TorForegroundService::class.java))
            }
        }
    }
}
