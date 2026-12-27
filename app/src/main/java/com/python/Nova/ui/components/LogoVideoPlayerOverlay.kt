package com.python.Nova.ui.components

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.python.Nova.R
import kotlinx.coroutines.delay

/**
 * Full-screen portrait video player backed by Android's built-in MediaPlayer + TextureView.
 * - Preserves exact aspect ratio (default 720x1280) on a pure black background without stretching or cropping.
 * - Hides status bar and navigation bar during playback and restores them cleanly on exit.
 * - Handles audio focus, background pause/resume, back button/gesture dismissal, and auto-return on completion.
 * - Always releases MediaPlayer and abandons audio focus on exit/dispose.
 */
@Composable
fun LogoVideoPlayerOverlay(
    activity: ComponentActivity,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    // Default to 720x1280 portrait ratio; updated dynamically when video metadata loads.
    var videoAspectRatio by remember { mutableFloatStateOf(720f / 1280f) }
    var showCloseButton by remember { mutableStateOf(false) }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val controller = remember(activity, audioManager) {
        LogoVideoController(
            context = context.applicationContext,
            audioManager = audioManager,
            onVideoSizeKnown = { w, h ->
                if (w > 0 && h > 0) {
                    videoAspectRatio = w.toFloat() / h.toFloat()
                }
            },
            onFinishedOrError = {
                onDismiss()
            }
        )
    }

    // Intercept Back button and predictive back gesture to stop immediately and return home.
    BackHandler(enabled = true) {
        controller.release()
        onDismiss()
    }

    // Hide status bar & navigation bar while playing; restore exactly as before on exit.
    DisposableEffect(activity, view) {
        val window = activity.window
        val insetsController = WindowCompat.getInsetsController(window, view)
        val previousBehavior = insetsController.systemBarsBehavior
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = previousBehavior
        }
    }

    // Pause when app goes to background and resume when returning to foreground.
    DisposableEffect(activity.lifecycle, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> controller.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> controller.onAppResumed()
                else -> Unit
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            controller.release()
        }
    }

    // Auto-hide the subtle close button if revealed by tapping.
    LaunchedEffect(showCloseButton) {
        if (showCloseButton) {
            delay(3_000L)
            showCloseButton = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showCloseButton = !showCloseButton
            }
            .testTag("logo_video_overlay"),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    keepScreenOn = true
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            controller.attachAndStart(surfaceTexture)
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) = Unit

                        override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                            controller.detachSurface()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            },
            modifier = Modifier
                .aspectRatio(videoAspectRatio, matchHeightConstraintsFirst = false)
                .testTag("logo_video_texture")
        )

        AnimatedVisibility(
            visible = showCloseButton,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                IconButton(
                    onClick = {
                        controller.release()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("logo_video_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close video",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

private class LogoVideoController(
    private val context: Context,
    private val audioManager: AudioManager,
    private val onVideoSizeKnown: (Int, Int) -> Unit,
    private val onFinishedOrError: () -> Unit
) {
    private var mediaPlayer: MediaPlayer? = null
    private var surface: Surface? = null
    private var isPrepared = false
    private var isReleased = false
    private var wasPlayingBeforePause = false
    private var pausedByAudioFocus = false
    private var lastPositionMs = 0
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
        .build()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        val mp = mediaPlayer ?: return@OnAudioFocusChangeListener
        if (isReleased || !isPrepared) return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                runCatching { mp.setVolume(1f, 1f) }
                if (pausedByAudioFocus) {
                    pausedByAudioFocus = false
                    runCatching { mp.start() }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                runCatching { mp.setVolume(0.2f, 0.2f) }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pausedByAudioFocus = runCatching { mp.isPlaying }.getOrDefault(false)
                if (pausedByAudioFocus) {
                    runCatching {
                        lastPositionMs = mp.currentPosition
                        mp.pause()
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                pausedByAudioFocus = false
                runCatching {
                    if (mp.isPlaying) {
                        lastPositionMs = mp.currentPosition
                        mp.pause()
                    }
                }
            }
        }
    }

    private fun requestFocus(): Boolean {
        if (hasAudioFocus) return true
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(audioAttributes)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .setAcceptsDelayedFocusGain(false)
            .build()
        audioFocusRequest = req
        val granted = runCatching {
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }.getOrDefault(false)
        hasAudioFocus = granted
        return granted
    }

    private fun abandonFocus() {
        val req = audioFocusRequest
        if (req != null) {
            runCatching { audioManager.abandonAudioFocusRequest(req) }
            audioFocusRequest = null
        }
        hasAudioFocus = false
    }

    fun attachAndStart(surfaceTexture: SurfaceTexture) {
        if (isReleased) return
        runCatching { surface?.release() }
        val newSurface = Surface(surfaceTexture)
        surface = newSurface

        val existing = mediaPlayer
        if (existing != null && isPrepared) {
            runCatching {
                existing.setSurface(newSurface)
                if (lastPositionMs > 0) existing.seekTo(lastPositionMs)
                if (wasPlayingBeforePause && requestFocus()) {
                    existing.start()
                    wasPlayingBeforePause = false
                }
            }
            return
        }

        val mp = MediaPlayer()
        mediaPlayer = mp
        try {
            val videoUri = Uri.parse("android.resource://${context.packageName}/${R.raw.logo_video}")
            mp.setAudioAttributes(audioAttributes)
            mp.setDataSource(context, videoUri)
            mp.setSurface(newSurface)
            mp.isLooping = false
            mp.setOnVideoSizeChangedListener { _, width, height ->
                if (width > 0 && height > 0) {
                    onVideoSizeKnown(width, height)
                }
            }
            mp.setOnPreparedListener { player ->
                if (isReleased) {
                    runCatching { player.release() }
                    return@setOnPreparedListener
                }
                isPrepared = true
                if (player.videoWidth > 0 && player.videoHeight > 0) {
                    onVideoSizeKnown(player.videoWidth, player.videoHeight)
                }
                if (lastPositionMs > 0) {
                    runCatching { player.seekTo(lastPositionMs) }
                }
                if (requestFocus()) {
                    runCatching { player.setVolume(1f, 1f) }
                } else {
                    // Still allow playback cleanly if another app holds focus temporarily.
                    runCatching { player.setVolume(0f, 0f) }
                }
                runCatching { player.start() }
            }
            mp.setOnCompletionListener {
                if (!isReleased) {
                    release()
                    onFinishedOrError()
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                if (!isReleased) {
                    release()
                    onFinishedOrError()
                }
                true
            }
            mp.prepareAsync()
        } catch (_: Throwable) {
            release()
            onFinishedOrError()
        }
    }

    fun onAppBackgrounded() {
        val mp = mediaPlayer ?: return
        if (isReleased || !isPrepared) return
        runCatching {
            if (mp.isPlaying) {
                wasPlayingBeforePause = true
                lastPositionMs = mp.currentPosition
                mp.pause()
            }
        }
        abandonFocus()
    }

    fun onAppResumed() {
        val mp = mediaPlayer ?: return
        if (isReleased || !isPrepared) return
        if (wasPlayingBeforePause) {
            wasPlayingBeforePause = false
            runCatching {
                if (lastPositionMs > 0 && mp.currentPosition == 0) {
                    mp.seekTo(lastPositionMs)
                }
                if (requestFocus()) {
                    mp.setVolume(1f, 1f)
                }
                mp.start()
            }
        }
    }

    fun detachSurface() {
        runCatching { mediaPlayer?.setSurface(null) }
        runCatching { surface?.release() }
        surface = null
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        isPrepared = false
        wasPlayingBeforePause = false
        pausedByAudioFocus = false
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.setSurface(null) }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        runCatching { surface?.release() }
        surface = null
        abandonFocus()
    }
}
