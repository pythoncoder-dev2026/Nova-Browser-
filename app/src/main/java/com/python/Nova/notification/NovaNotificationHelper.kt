package com.python.Nova.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.python.Nova.MainActivity
import com.python.Nova.R
import com.python.Nova.model.NovaSettings

/**
 * Central helper for Nova Browser notification channels, Android 13+ permission checks,
 * system settings redirect, and respecting the user's granular notification switches.
 */
object NovaNotificationHelper {

    const val CHANNEL_DOWNLOAD_PROGRESS = "nova_fast_downloads"
    const val CHANNEL_DOWNLOAD_COMPLETE = "nova_download_complete"
    const val CHANNEL_ALERTS = "nova_other_alerts"

    fun hasSystemPermission(context: Context): Boolean {
        val osAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!osAllowed) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DOWNLOAD_PROGRESS,
                "Download progress",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing download progress and required foreground service status"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DOWNLOAD_COMPLETE,
                "Download complete",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when a download finishes or fails"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERTS,
                "Browser alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Webpage saves, exports, and other browser alerts"
            }
        )
    }

    fun postDownloadComplete(
        context: Context,
        settings: NovaSettings,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (!settings.notificationsEnabled || !settings.notifyDownloadComplete) return
        if (!hasSystemPermission(context)) return
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOAD_COMPLETE)
            .setSmallIcon(R.drawable.nova_app_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(notificationId, notification)
        }
    }

    fun postOtherAlert(
        context: Context,
        settings: NovaSettings,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (!settings.notificationsEnabled || !settings.notifyOtherAlerts) return
        if (!hasSystemPermission(context)) return
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.nova_app_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(notificationId, notification)
        }
    }
}
