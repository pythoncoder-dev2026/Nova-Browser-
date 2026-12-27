package com.python.Nova.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.python.Nova.MainActivity
import com.python.Nova.NovaApplication
import com.python.Nova.R
import com.python.Nova.logging.DevLogger
import com.python.Nova.model.NovaSettings
import com.python.Nova.network.LocalProxyServer
import com.python.Nova.notification.NovaNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Fast multi-part download manager foreground service:
 * - Probes server for HTTP Range support & Content-Length
 * - Splits downloads > 1MB into up to 4 parallel parts; falls back to single stream automatically
 * - Supports pause/resume, cancel, queue processing, and Wi-Fi-only guard
 * - Explicitly blocks YouTube & DRM media downloads
 */
class FastDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val pauseFlags = ConcurrentHashMap<Long, Boolean>()
    private val cancelFlags = ConcurrentHashMap<Long, Boolean>()
    @Volatile private var cachedSettings: NovaSettings = NovaSettings()

    private val client = OkHttpClient.Builder()
        .proxySelector(LocalProxyServer.okHttpProxySelector)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        scope.launch {
            runCatching {
                (application as NovaApplication).repository.settings.collect { s ->
                    cachedSettings = s
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground("Download running", 0, true)
        when (intent?.action) {
            ACTION_START_QUEUE, ACTION_RESUME -> {
                val targetId = intent.getLongExtra(EXTRA_DOWNLOAD_ID, -1L)
                if (targetId > 0) {
                    pauseFlags[targetId] = false
                    cancelFlags[targetId] = false
                    scope.launch {
                        val repo = (application as NovaApplication).repository
                        repo.setDownloadPaused(targetId, false, "Queued")
                        processQueue()
                    }
                } else {
                    scope.launch { processQueue() }
                }
            }
            ACTION_PAUSE -> {
                val targetId = intent.getLongExtra(EXTRA_DOWNLOAD_ID, -1L)
                if (targetId > 0) {
                    pauseFlags[targetId] = true
                    activeJobs[targetId]?.cancel()
                    scope.launch {
                        val repo = (application as NovaApplication).repository
                        repo.setDownloadPaused(targetId, true, "Paused")
                        _speedMap.value = _speedMap.value - targetId
                        maybeStopIfIdle()
                    }
                }
            }
            ACTION_CANCEL -> {
                val targetId = intent.getLongExtra(EXTRA_DOWNLOAD_ID, -1L)
                if (targetId > 0) {
                    cancelFlags[targetId] = true
                    activeJobs[targetId]?.cancel()
                    scope.launch {
                        val repo = (application as NovaApplication).repository
                        repo.getDownloadById(targetId)?.let { d ->
                            cleanupTempFiles(d.localPath)
                            repo.updateDownload(d.copy(status = "Cancelled", isPaused = false))
                        }
                        _speedMap.value = _speedMap.value - targetId
                        maybeStopIfIdle()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun processQueue(): Unit = queueMutex.withLock {
        val repo = (application as NovaApplication).repository
        val pending = repo.getPendingDownloads()
        val settings = repo.settings.first()
        val wifiConnected = isWifiConnected(this)

        for (item in pending) {
            if (activeJobs.containsKey(item.id)) continue
            if (item.isPaused || cancelFlags[item.id] == true) continue

            val blockedReason = getBlockedMediaReason(item.url, item.mimeType)
            if (blockedReason != null) {
                repo.updateDownloadProgress(item.id, 0L, item.bytesTotal, "Blocked", false, 1, blockedReason)
                continue
            }

            if ((item.wifiOnly || settings.downloadsWifiOnly) && !wifiConnected) {
                repo.updateDownloadProgress(
                    item.id,
                    item.downloadedBytes,
                    item.bytesTotal,
                    "Waiting for Wi-Fi",
                    item.supportsRange,
                    item.partCount,
                    "Wi-Fi only mode is enabled"
                )
                continue
            }

            val job = scope.launch {
                runDownload(item.id, settings.maxParallelDownloads.coerceIn(1, 4))
                activeJobs.remove(item.id)
                _speedMap.value = _speedMap.value - item.id
                processQueue()
                maybeStopIfIdle()
            }
            activeJobs[item.id] = job
            break // Keep downloads focused and polite; multi-part accelerates each file in parallel
        }
        maybeStopIfIdle()
    }

    private suspend fun runDownload(downloadId: Long, maxParts: Int) {
        val repo = (application as NovaApplication).repository
        val item = repo.getDownloadById(downloadId) ?: return
        val currentSettings = runCatching { repo.settings.first() }.getOrDefault(cachedSettings)
        cachedSettings = currentSettings
        val targetFile = if (item.localPath.isNotBlank()) {
            File(item.localPath)
        } else {
            File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir, item.fileName)
        }
        targetFile.parentFile?.mkdirs()

        // Probe server with HEAD (fallback GET bytes=0-0)
        var totalBytes = item.bytesTotal
        var supportsRange = false
        runCatching {
            val headReq = Request.Builder().url(item.url).head().build()
            client.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (len > 0) totalBytes = len
                    supportsRange = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                }
            }
        }
        if (!supportsRange || totalBytes <= 0L) {
            runCatching {
                val probeReq = Request.Builder().url(item.url).addHeader("Range", "bytes=0-0").build()
                client.newCall(probeReq).execute().use { resp ->
                    if (resp.code == 206) {
                        supportsRange = true
                        val cr = resp.header("Content-Range") // bytes 0-0/12345
                        val parsedTotal = cr?.substringAfter('/')?.toLongOrNull()
                        if (parsedTotal != null && parsedTotal > 0) totalBytes = parsedTotal
                    } else if (totalBytes <= 0L) {
                        val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                        if (len > 0) totalBytes = len
                    }
                }
            }
        }

        val partCount = if (supportsRange && totalBytes >= MIN_MULTIPART_BYTES && maxParts > 1) {
            maxParts.coerceIn(2, 4)
        } else {
            1
        }

        repo.updateDownloadProgress(downloadId, item.downloadedBytes, totalBytes, "Downloading", supportsRange, partCount)

        val result = runCatching {
            if (partCount > 1) {
                downloadMultiPart(downloadId, item.url, targetFile, totalBytes, partCount, item.fileName)
            } else {
                downloadSingleStream(downloadId, item.url, targetFile, totalBytes, supportsRange, item.fileName)
            }
        }

        if (pauseFlags[downloadId] == true) {
            val curSize = getCurrentTempBytes(targetFile, partCount)
            repo.updateDownloadProgress(downloadId, curSize, totalBytes, "Paused", supportsRange, partCount)
            return
        }
        if (cancelFlags[downloadId] == true) {
            cleanupTempFiles(targetFile.absolutePath)
            repo.updateDownloadProgress(downloadId, 0L, totalBytes, "Cancelled", supportsRange, partCount)
            return
        }

        result.onSuccess { finalBytes ->
            val savedResult = runCatching {
                DownloadStorageHelper.saveFileToConfiguredFolder(
                    context = this@FastDownloadService,
                    source = targetFile,
                    displayName = item.fileName,
                    mimeType = item.mimeType,
                    customTreeUri = currentSettings.downloadFolderUri
                )
            }.getOrNull()

            if (savedResult != null) {
                DownloadStorageHelper.rememberSavedUri(
                    this@FastDownloadService,
                    targetFile.absolutePath,
                    savedResult.uri
                )
            }
            val destLabel = DownloadStorageHelper.describeSaveDestination(
                customTreeUri = currentSettings.downloadFolderUri,
                customLabel = currentSettings.downloadFolderLabel,
                usedFallback = savedResult?.usedFallback == true
            )
            val fallbackWarning = savedResult?.warningMessage.orEmpty()
            if (fallbackWarning.isNotBlank()) {
                _warnings.tryEmit(fallbackWarning)
            }

            repo.updateDownload(
                item.copy(
                    localPath = targetFile.absolutePath,
                    bytesTotal = maxOf(finalBytes, totalBytes),
                    downloadedBytes = finalBytes,
                    supportsRange = supportsRange,
                    partCount = partCount,
                    isPaused = false,
                    status = "Completed",
                    errorMessage = fallbackWarning
                )
            )
            val notifId = NOTIF_COMPLETE_BASE_ID + (downloadId % 1000L).toInt()
            NovaNotificationHelper.postDownloadComplete(
                context = this@FastDownloadService,
                settings = cachedSettings,
                notificationId = notifId,
                title = "Download complete",
                body = "${savedResult?.savedDisplayName ?: item.fileName} • $destLabel"
            )
            if (cachedSettings.notificationsEnabled && cachedSettings.notifyDownloadProgress) {
                updateNotification("Completed: ${item.fileName}", 100, false)
            }
        }.onFailure { err ->
            val msg = err.message ?: "Network error"
            DevLogger.error(
                tag = "Download",
                message = "Download failed: $msg (mime=${item.mimeType})",
                urlForDomainOnly = item.url,
                throwable = err
            )
            val curSize = getCurrentTempBytes(targetFile, partCount)
            repo.updateDownloadProgress(
                downloadId,
                curSize,
                totalBytes,
                "Failed",
                supportsRange,
                partCount,
                msg
            )
            val notifId = NOTIF_COMPLETE_BASE_ID + (downloadId % 1000L).toInt()
            NovaNotificationHelper.postDownloadComplete(
                context = this@FastDownloadService,
                settings = cachedSettings,
                notificationId = notifId,
                title = "Download failed",
                body = "${item.fileName}: $msg"
            )
        }
    }

    private suspend fun downloadMultiPart(
        downloadId: Long,
        url: String,
        targetFile: File,
        totalBytes: Long,
        partCount: Int,
        fileName: String
    ): Long {
        val repo = (application as NovaApplication).repository
        val chunkSize = totalBytes / partCount
        val downloaded = AtomicLong(0L)
        val partFiles = (0 until partCount).map { idx -> File("${targetFile.absolutePath}.part$idx") }

        // Seed existing partial lengths for resume
        partFiles.forEach { pf ->
            if (pf.exists()) downloaded.addAndGet(pf.length())
        }

        var lastReportTime = System.currentTimeMillis()
        var lastReportedBytes = downloaded.get()

        kotlinx.coroutines.coroutineScope {
            val jobs = (0 until partCount).map { idx ->
                async(Dispatchers.IO) {
                    val start = idx * chunkSize
                    val end = if (idx == partCount - 1) totalBytes - 1 else (start + chunkSize - 1)
                    val partFile = partFiles[idx]
                    val existingLen = if (partFile.exists()) partFile.length() else 0L
                    val reqStart = start + existingLen
                    if (reqStart > end) return@async

                    val req = Request.Builder()
                        .url(url)
                        .addHeader("Range", "bytes=$reqStart-$end")
                        .build()

                    client.newCall(req).execute().use { resp ->
                        if (resp.code != 206 && !(resp.isSuccessful && existingLen == 0L)) {
                            error("Server returned HTTP ${resp.code} for range part $idx")
                        }
                        val body = resp.body ?: error("Empty response body")
                        RandomAccessFile(partFile, "rw").use { raf ->
                            raf.seek(existingLen)
                            body.byteStream().use { input ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    if (pauseFlags[downloadId] == true || cancelFlags[downloadId] == true) {
                                        return@async
                                    }
                                    val read = input.read(buf)
                                    if (read == -1) break
                                    raf.write(buf, 0, read)
                                    val cur = downloaded.addAndGet(read.toLong())
                                    val now = System.currentTimeMillis()
                                    if (now - lastReportTime >= 500L) {
                                        val elapsedSec = ((now - lastReportTime).coerceAtLeast(1L)) / 1000.0
                                        val speed = ((cur - lastReportedBytes) / elapsedSec).toLong().coerceAtLeast(0L)
                                        lastReportTime = now
                                        lastReportedBytes = cur
                                        _speedMap.value = _speedMap.value + (downloadId to speed)
                                        val pct = if (totalBytes > 0) ((cur * 100) / totalBytes).toInt().coerceIn(0, 100) else 0
                                        updateNotification("$fileName ($pct% • $partCount parts)", pct, false)
                                        repo.updateDownloadProgress(downloadId, cur, totalBytes, "Downloading", true, partCount)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            jobs.awaitAll()
        }

        if (pauseFlags[downloadId] == true || cancelFlags[downloadId] == true) {
            return downloaded.get()
        }

        // Merge parts in order
        FileOutputStream(targetFile).use { out ->
            val buf = ByteArray(32 * 1024)
            partFiles.forEach { pf ->
                FileInputStream(pf).use { input ->
                    while (true) {
                        val r = input.read(buf)
                        if (r == -1) break
                        out.write(buf, 0, r)
                    }
                }
                pf.delete()
            }
        }
        return targetFile.length()
    }

    private suspend fun downloadSingleStream(
        downloadId: Long,
        url: String,
        targetFile: File,
        totalBytes: Long,
        supportsRange: Boolean,
        fileName: String
    ): Long {
        val repo = (application as NovaApplication).repository
        val tempFile = File("${targetFile.absolutePath}.part")
        val existingLen = if (supportsRange && tempFile.exists()) tempFile.length() else 0L
        val reqBuilder = Request.Builder().url(url)
        if (existingLen > 0L) reqBuilder.addHeader("Range", "bytes=$existingLen-")

        var curBytes = existingLen
        var lastReportTime = System.currentTimeMillis()
        var lastReportedBytes = existingLen

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body ?: error("Empty response body")
            val finalTotal = if (totalBytes > 0) totalBytes else (body.contentLength() + existingLen).coerceAtLeast(0L)
            val append = resp.code == 206 && existingLen > 0L
            if (!append) curBytes = 0L

            FileOutputStream(tempFile, append).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        if (pauseFlags[downloadId] == true || cancelFlags[downloadId] == true) {
                            return curBytes
                        }
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        curBytes += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportTime >= 500L) {
                            val elapsedSec = ((now - lastReportTime).coerceAtLeast(1L)) / 1000.0
                            val speed = ((curBytes - lastReportedBytes) / elapsedSec).toLong().coerceAtLeast(0L)
                            lastReportTime = now
                            lastReportedBytes = curBytes
                            _speedMap.value = _speedMap.value + (downloadId to speed)
                            val pct = if (finalTotal > 0) ((curBytes * 100) / finalTotal).toInt().coerceIn(0, 100) else 0
                            updateNotification("$fileName ($pct%)", pct, finalTotal <= 0L)
                            repo.updateDownloadProgress(downloadId, curBytes, finalTotal, "Downloading", supportsRange, 1)
                        }
                    }
                }
            }
        }

        if (pauseFlags[downloadId] == true || cancelFlags[downloadId] == true) {
            return curBytes
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        return targetFile.length()
    }

    private fun getCurrentTempBytes(targetFile: File, partCount: Int): Long {
        if (partCount <= 1) {
            val f = File("${targetFile.absolutePath}.part")
            return if (f.exists()) f.length() else 0L
        }
        return (0 until partCount).sumOf { idx ->
            val pf = File("${targetFile.absolutePath}.part$idx")
            if (pf.exists()) pf.length() else 0L
        }
    }

    private fun cleanupTempFiles(localPath: String) {
        if (localPath.isBlank()) return
        runCatching {
            File("$localPath.part").delete()
            for (i in 0..5) File("$localPath.part$i").delete()
        }
    }

    private fun maybeStopIfIdle() {
        if (activeJobs.isEmpty()) {
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    private fun createChannel() {
        NovaNotificationHelper.ensureChannels(this)
    }

    private fun buildNotification(text: String, progress: Int, indeterminate: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val showProgress = cachedSettings.notificationsEnabled && cachedSettings.notifyDownloadProgress
        val builder = NotificationCompat.Builder(this, NovaNotificationHelper.CHANNEL_DOWNLOAD_PROGRESS)
            .setSmallIcon(R.drawable.nova_app_logo)
            .setContentTitle(if (showProgress) "Nova Fast Downloader" else "Nova Browser")
            .setContentText(if (showProgress) text else "Download service active")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .setSilent(true)
        if (showProgress) {
            builder.setProgress(100, progress, indeterminate)
        }
        return builder.build()
    }

    private fun ensureForeground(text: String, progress: Int, indeterminate: Boolean) {
        val notif = buildNotification(text, progress, indeterminate)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotification(text: String, progress: Int, indeterminate: Boolean) {
        if (!cachedSettings.notificationsEnabled || !cachedSettings.notifyDownloadProgress) return
        if (!NovaNotificationHelper.hasSystemPermission(this)) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NOTIF_ID, buildNotification(text, progress, indeterminate)) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIF_ID = 2104
        private const val NOTIF_COMPLETE_BASE_ID = 3100
        private const val MIN_MULTIPART_BYTES = 1_048_576L // 1 MB threshold

        const val ACTION_START_QUEUE = "com.python.Nova.download.START_QUEUE"
        const val ACTION_PAUSE = "com.python.Nova.download.PAUSE"
        const val ACTION_RESUME = "com.python.Nova.download.RESUME"
        const val ACTION_CANCEL = "com.python.Nova.download.CANCEL"
        const val EXTRA_DOWNLOAD_ID = "extra_download_id"

        private val _speedMap = MutableStateFlow<Map<Long, Long>>(emptyMap())
        val speedBytesPerSec: StateFlow<Map<Long, Long>> = _speedMap.asStateFlow()

        private val _warnings = MutableSharedFlow<String>(extraBufferCapacity = 8)
        val warnings: SharedFlow<String> = _warnings.asSharedFlow()

        private val BLOCKED_YOUTUBE_HOSTS = setOf(
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtu.be",
            "googlevideo.com",
            "youtube-nocookie.com",
            "ytimg.com"
        )

        private val DRM_KEYWORDS = listOf(
            "widevine", "playready", "fairplay", "drm", "clearkey", "license", "eme"
        )

        /**
         * Returns a non-null explanation if downloading this URL is disallowed
         * (YouTube domains or DRM-protected streams).
         */
        fun getBlockedMediaReason(url: String, mimeType: String = ""): String? {
            val lowerUrl = url.lowercase()
            val lowerMime = mimeType.lowercase()
            val host = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
            if (BLOCKED_YOUTUBE_HOSTS.any { host == it || host.endsWith(".$it") }) {
                return "YouTube downloads are not supported."
            }
            if (lowerUrl.contains(".mpd") || lowerMime.contains("dash+xml") || lowerMime.contains("drm")) {
                return "DRM-protected or DASH streams cannot be downloaded."
            }
            if (DRM_KEYWORDS.any { lowerUrl.contains(it) && (lowerUrl.contains("key") || lowerUrl.contains("lic") || lowerUrl.contains("manifest")) }) {
                return "DRM-protected media is not supported."
            }
            return null
        }

        fun isWifiConnected(context: Context): Boolean {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }

        fun startQueue(context: Context) {
            val i = Intent(context, FastDownloadService::class.java).apply { action = ACTION_START_QUEUE }
            startServiceCompat(context, i)
        }

        fun pause(context: Context, id: Long) {
            val i = Intent(context, FastDownloadService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_DOWNLOAD_ID, id)
            }
            startServiceCompat(context, i)
        }

        fun resume(context: Context, id: Long) {
            val i = Intent(context, FastDownloadService::class.java).apply {
                action = ACTION_RESUME
                putExtra(EXTRA_DOWNLOAD_ID, id)
            }
            startServiceCompat(context, i)
        }

        fun cancel(context: Context, id: Long) {
            val i = Intent(context, FastDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_DOWNLOAD_ID, id)
            }
            startServiceCompat(context, i)
        }

        private fun startServiceCompat(context: Context, intent: Intent) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
