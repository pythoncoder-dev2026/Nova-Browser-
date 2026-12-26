package com.python.Nova.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import com.python.Nova.MainActivity
import com.python.Nova.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Foreground media playback notification controller for background HTML5 audio/video
 * inside Nova Browser WebView (where the website allows background playback).
 * Uses platform MediaSession + Notification.MediaStyle with zero extra dependencies.
 */
class MediaPlaybackService : Service() {

    enum class MediaCommand { PLAY_PAUSE, REWIND_10, FORWARD_10, STOP }

    private var mediaSession: MediaSession? = null
    private var currentTitle: String = "Web Audio"
    private var currentHost: String = "Nova Browser"
    private var isPlaying: Boolean = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        mediaSession = MediaSession(this, "NovaMediaSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { emitCommand(MediaCommand.PLAY_PAUSE) }
                override fun onPause() { emitCommand(MediaCommand.PLAY_PAUSE) }
                override fun onRewind() { emitCommand(MediaCommand.REWIND_10) }
                override fun onFastForward() { emitCommand(MediaCommand.FORWARD_10) }
                override fun onStop() {
                    emitCommand(MediaCommand.STOP)
                    stopSelf()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                currentTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Web Audio" }
                currentHost = intent.getStringExtra(EXTRA_HOST).orEmpty().ifBlank { "Nova Browser" }
                isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, true)
                updateSessionState()
                val notif = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(NOTIF_ID, notif)
                }
            }
            ACTION_PLAY_PAUSE -> emitCommand(MediaCommand.PLAY_PAUSE)
            ACTION_REWIND -> emitCommand(MediaCommand.REWIND_10)
            ACTION_FORWARD -> emitCommand(MediaCommand.FORWARD_10)
            ACTION_STOP -> {
                emitCommand(MediaCommand.STOP)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun emitCommand(cmd: MediaCommand) {
        _commands.tryEmit(cmd)
    }

    private fun updateSessionState() {
        val state = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_REWIND or
                    PlaybackState.ACTION_FAST_FORWARD or
                    PlaybackState.ACTION_STOP
            )
            .setState(
                if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                1f
            )
            .build()
        mediaSession?.setPlaybackState(state)
        mediaSession?.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, currentHost)
                .build()
        )
    }

    private fun actionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val i = Intent(this, MediaPlaybackService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            reqCode,
            i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val style = Notification.MediaStyle()
            .setMediaSession(mediaSession?.sessionToken)
            .setShowActionsInCompactView(0, 1, 2)

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.nova_app_logo)
            .setContentTitle(currentTitle)
            .setContentText(currentHost)
            .setContentIntent(openIntent)
            .setOngoing(isPlaying)
            .setStyle(style)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_rew,
                    "-10s",
                    actionPendingIntent(ACTION_REWIND, 1)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (isPlaying) "Pause" else "Play",
                    actionPendingIntent(ACTION_PLAY_PAUSE, 2)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_ff,
                    "+10s",
                    actionPendingIntent(ACTION_FORWARD, 3)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Stop",
                    actionPendingIntent(ACTION_STOP, 4)
                ).build()
            )
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Background Media Controls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for web audio and video playing in Nova Browser"
            }
            nm.createNotificationChannel(ch)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "nova_media_playback"
        private const val NOTIF_ID = 2208

        const val ACTION_UPDATE = "com.python.Nova.media.UPDATE"
        const val ACTION_PLAY_PAUSE = "com.python.Nova.media.PLAY_PAUSE"
        const val ACTION_REWIND = "com.python.Nova.media.REWIND"
        const val ACTION_FORWARD = "com.python.Nova.media.FORWARD"
        const val ACTION_STOP = "com.python.Nova.media.STOP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_HOST = "extra_host"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        private val _commands = MutableSharedFlow<MediaCommand>(extraBufferCapacity = 8)
        val commands: SharedFlow<MediaCommand> = _commands.asSharedFlow()

        fun update(context: Context, title: String, host: String, isPlaying: Boolean) {
            val i = Intent(context, MediaPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_HOST, host)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(i)
                } else {
                    context.startService(i)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MediaPlaybackService::class.java))
            }
        }
    }
}
