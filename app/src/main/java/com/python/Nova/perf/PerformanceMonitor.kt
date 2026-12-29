package com.python.Nova.perf

import android.app.Activity
import android.os.Build
import android.os.StrictMode
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState
import com.python.Nova.BuildConfig
import com.python.Nova.logging.DevLogger
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight runtime performance instrumentation for Nova Browser:
 * - Cold startup timing (Application.onCreate -> Activity.onCreate -> first frame drawn)
 * - Debug-only StrictMode detecting main-thread disk/network/slow-call and resource leaks
 * - JankStats tracking slow/janky frames with current screen state (rate-limited logging)
 */
object PerformanceMonitor {

    private val appStartElapsedMs = AtomicLong(0L)
    private val activityStartElapsedMs = AtomicLong(0L)
    private val firstFrameReported = AtomicBoolean(false)
    private val jankWindowCount = AtomicInteger(0)
    private val lastJankLogMs = AtomicLong(0L)
    private val totalJankyFrames = AtomicLong(0L)
    private val totalFrames = AtomicLong(0L)

    @Volatile private var strictModeInstalled = false
    private var jankStats: JankStats? = null
    private var metricsStateHolder: PerformanceMetricsState.Holder? = null

    private val listenerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "NovaPerfMonitor").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    fun markAppCreate() {
        appStartElapsedMs.compareAndSet(0L, SystemClock.elapsedRealtime())
        if (BuildConfig.DEBUG) {
            installStrictMode()
        }
    }

    fun markActivityCreate() {
        activityStartElapsedMs.compareAndSet(0L, SystemClock.elapsedRealtime())
    }

    fun installStrictMode() {
        if (!BuildConfig.DEBUG || strictModeInstalled) return
        strictModeInstalled = true
        runCatching {
            val threadBuilder = StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                threadBuilder.penaltyListener(listenerExecutor) { violation ->
                    DevLogger.warn(
                        tag = "StrictMode",
                        message = "MainThread violation: ${violation.javaClass.simpleName}: ${violation.message?.take(140).orEmpty()}"
                    )
                }
            }
            StrictMode.setThreadPolicy(threadBuilder.build())

            val vmBuilder = StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .penaltyLog()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                vmBuilder.penaltyListener(listenerExecutor) { violation ->
                    DevLogger.warn(
                        tag = "StrictModeVM",
                        message = "VM violation: ${violation.javaClass.simpleName}: ${violation.message?.take(140).orEmpty()}"
                    )
                }
            }
            StrictMode.setVmPolicy(vmBuilder.build())
        }
    }

    fun registerFirstFrameListener(activity: Activity, onFirstFrame: () -> Unit) {
        val decor = activity.window?.decorView ?: run {
            onFirstFrame()
            return
        }
        val listener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val observer = decor.viewTreeObserver
                if (observer.isAlive) observer.removeOnPreDrawListener(this)
                decor.post {
                    if (firstFrameReported.compareAndSet(false, true)) {
                        val now = SystemClock.elapsedRealtime()
                        val appMs = appStartElapsedMs.get().let { if (it > 0L) now - it else -1L }
                        val actMs = activityStartElapsedMs.get().let { if (it > 0L) now - it else -1L }
                        DevLogger.info(
                            tag = "Startup",
                            message = "FirstFrame totalMs=$appMs activityMs=$actMs"
                        )
                        runCatching { activity.reportFullyDrawn() }
                    }
                    onFirstFrame()
                }
                return true
            }
        }
        decor.viewTreeObserver.addOnPreDrawListener(listener)
    }

    fun attachJankStats(activity: Activity) {
        detachJankStats()
        runCatching {
            val window = activity.window ?: return
            val decor: View = window.decorView
            metricsStateHolder = PerformanceMetricsState.getHolderForHierarchy(decor)
            metricsStateHolder?.state?.putState("Screen", "BROWSER")
            jankStats = JankStats.createAndTrack(window) { frameData ->
                totalFrames.incrementAndGet()
                if (frameData.isJank) {
                    totalJankyFrames.incrementAndGet()
                    val count = jankWindowCount.incrementAndGet()
                    val now = SystemClock.elapsedRealtime()
                    val prev = lastJankLogMs.get()
                    // Rate-limit logs to avoid spamming or adding overhead during scrolling.
                    if (now - prev >= 5_000L && lastJankLogMs.compareAndSet(prev, now)) {
                        val reportedCount = jankWindowCount.getAndSet(0)
                        val durMs = frameData.frameDurationUiNanos / 1_000_000.0
                        val states = frameData.states.joinToString(",") { "${it.key}=${it.value}" }
                        DevLogger.warn(
                            tag = "JankStats",
                            message = "janky=$reportedCount uiMs=${"%.1f".format(durMs)} total=${totalJankyFrames.get()}/${totalFrames.get()} [$states]"
                        )
                    } else if (count > 200) {
                        jankWindowCount.set(200)
                    }
                }
            }
        }
    }

    fun setJankTrackingEnabled(enabled: Boolean) {
        runCatching { jankStats?.isTrackingEnabled = enabled }
    }

    fun setCurrentScreenState(screenName: String) {
        runCatching { metricsStateHolder?.state?.putState("Screen", screenName) }
    }

    fun detachJankStats() {
        runCatching { jankStats?.isTrackingEnabled = false }
        jankStats = null
        metricsStateHolder = null
    }
}
