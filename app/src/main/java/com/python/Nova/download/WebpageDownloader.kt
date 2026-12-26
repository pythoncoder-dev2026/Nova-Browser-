package com.python.Nova.download

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.WebView
import com.python.Nova.logging.DevLogger
import com.python.Nova.model.NovaSettings
import com.python.Nova.network.ProxyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume

enum class WebpageFormat(val ext: String, val mimeType: String, val label: String) {
    MHT("mht", "message/rfc822", "Web Archive (.mht)"),
    PDF("pdf", "application/pdf", "PDF Document (.pdf)"),
    ZIP("zip", "application/zip", "ZIP Bundle (.zip)")
}

data class WebpageDownloadState(
    val dialogVisible: Boolean = false,
    val isIncognitoConfirmPending: Boolean = false,
    val isSaving: Boolean = false,
    val pageTitle: String = "",
    val pageUrl: String = "",
    val isIncognito: Boolean = false,
    val fileNameBase: String = "webpage",
    val format: WebpageFormat = WebpageFormat.MHT,
    val waitForLazyImages: Boolean = true,
    val progress: Float = 0f,
    val statusText: String = "",
    val skippedResources: Int = 0
)

data class WebpageSaveResult(
    val localFile: File,
    val displayName: String,
    val format: WebpageFormat,
    val sizeBytes: Long,
    val savedAssets: Int = 0,
    val skippedAssets: Int = 0,
    val mediaStoreUri: String? = null,
    val usedFallback: Boolean = false,
    val warningMessage: String? = null
)

object WebpageDownloader {

    private const val MAX_SINGLE_RESOURCE_BYTES = 10L * 1024L * 1024L // 10 MB per resource
    private const val MAX_TOTAL_ZIP_BYTES = 50L * 1024L * 1024L       // 50 MB total ZIP payload
    private const val MAX_ZIP_RESOURCES = 80
    private const val MAX_PDF_PAGES = 40
    private const val MAX_CONCURRENT_FETCHES = 6
    private const val URI_MAP_PREFS = "nova_offline_mediastore_uris"

    private val INVALID_NAME_CHARS = Regex("""[^a-zA-Z0-9._ -]+""")
    private val MULTI_SPACE_OR_DASH = Regex("""[\s_-]+""")

    fun sanitizeBaseFileName(raw: String, fallback: String = "webpage"): String {
        val stripped = raw
            .replace("..", "")
            .replace("/", "_")
            .replace("\\", "_")
            .replace(INVALID_NAME_CHARS, "")
            .replace(MULTI_SPACE_OR_DASH, "_")
            .trim('_', '.', ' ')
            .take(64)
        return stripped.ifBlank { fallback }
    }

    fun detectFormat(filePath: String): WebpageFormat {
        val lower = filePath.lowercase(Locale.US)
        return when {
            lower.endsWith(".pdf") -> WebpageFormat.PDF
            lower.endsWith(".zip") -> WebpageFormat.ZIP
            else -> WebpageFormat.MHT
        }
    }

    /**
     * Scrolls through the page gently to trigger lazy-loaded images, waits briefly,
     * and restores the original scroll position before capture.
     */
    suspend fun triggerLazyImageLoad(
        webView: WebView,
        onStatus: (String, Float) -> Unit,
        isCancelled: () -> Boolean
    ) {
        onStatus("Loading lazy images…", 0.06f)
        val originalScrollY = withContext(Dispatchers.Main) { webView.scrollY }
        val metricsJs = """
            (function(){
              var imgs = document.querySelectorAll('img');
              for (var i = 0; i < imgs.length; i++) {
                var img = imgs[i];
                if (img.loading === 'lazy') img.loading = 'eager';
                var ds = img.getAttribute('data-src') || img.getAttribute('data-lazy-src') || img.getAttribute('data-original');
                if (ds && (!img.getAttribute('src') || img.getAttribute('src').indexOf('data:') === 0)) {
                  img.setAttribute('src', ds);
                }
              }
              return JSON.stringify({
                scrollHeight: Math.max(document.documentElement.scrollHeight || 0, document.body ? document.body.scrollHeight : 0),
                viewHeight: window.innerHeight || 800
              });
            })();
        """.trimIndent()
        val raw = evalJsSuspend(webView, metricsJs)
        val obj = runCatching { JSONObject(decodeJsString(raw)) }.getOrNull()
        val scrollHeight = obj?.optInt("scrollHeight", 0) ?: 0
        val viewHeight = (obj?.optInt("viewHeight", 800) ?: 800).coerceAtLeast(300)

        if (scrollHeight > viewHeight) {
            val step = (viewHeight * 0.9f).toInt().coerceAtLeast(300)
            val maxScroll = (scrollHeight - viewHeight).coerceAtMost(viewHeight * 12)
            var y = 0
            while (y <= maxScroll && !isCancelled()) {
                val targetY = y
                withContext(Dispatchers.Main) {
                    webView.scrollTo(0, targetY)
                }
                val frac = (0.06f + 0.14f * (y.toFloat() / maxScroll.coerceAtLeast(1))).coerceIn(0.06f, 0.2f)
                onStatus("Scrolling for lazy images…", frac)
                delay(180L)
                y += step
            }
            withContext(Dispatchers.Main) {
                webView.scrollTo(0, originalScrollY)
            }
            delay(350L)
        } else {
            delay(250L)
        }
    }

    suspend fun saveAsMht(
        context: Context,
        webView: WebView,
        baseName: String,
        customTreeUri: String = "",
        onStatus: (String, Float) -> Unit
    ): WebpageSaveResult {
        val safeBase = sanitizeBaseFileName(baseName)
        val fileName = "${safeBase}_${System.currentTimeMillis()}.mht"
        val dir = offlineDir(context)
        val outFile = File(dir, fileName)
        onStatus("Saving web archive (.mht)…", 0.45f)

        val savedPath = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<String?> { cont ->
                runCatching {
                    webView.saveWebArchive(outFile.absolutePath, false) { path ->
                        if (cont.isActive) cont.resume(path)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        val actualFile = if (!savedPath.isNullOrBlank()) File(savedPath) else outFile
        if (!actualFile.exists() || actualFile.length() == 0L) {
            runCatching { actualFile.delete() }
            throw IllegalStateException("WebView could not save MHT archive for this page.")
        }

        onStatus("Saving to download folder…", 0.88f)
        val displayName = "$safeBase.mht"
        val saveRes = withContext(Dispatchers.IO) {
            DownloadStorageHelper.saveFileToConfiguredFolder(
                context = context,
                source = actualFile,
                displayName = displayName,
                mimeType = WebpageFormat.MHT.mimeType,
                customTreeUri = customTreeUri
            )
        }
        rememberMediaStoreUri(context, actualFile.absolutePath, saveRes.uri?.let { Uri.parse(it) })
        return WebpageSaveResult(
            localFile = actualFile,
            displayName = saveRes.savedDisplayName,
            format = WebpageFormat.MHT,
            sizeBytes = actualFile.length(),
            mediaStoreUri = saveRes.uri,
            usedFallback = saveRes.usedFallback,
            warningMessage = saveRes.warningMessage
        )
    }

    suspend fun saveAsPdf(
        context: Context,
        webView: WebView,
        baseName: String,
        customTreeUri: String = "",
        onStatus: (String, Float) -> Unit,
        isCancelled: () -> Boolean
    ): WebpageSaveResult {
        val safeBase = sanitizeBaseFileName(baseName)
        val fileName = "${safeBase}_${System.currentTimeMillis()}.pdf"
        val outFile = File(offlineDir(context), fileName)
        onStatus("Rendering PDF pages…", 0.25f)

        val pdfDoc = PdfDocument()
        try {
            val (widthPx, totalHeightPx, origScrollY) = withContext(Dispatchers.Main) {
                val w = webView.width.coerceAtLeast(360)
                @Suppress("DEPRECATION")
                val scale = webView.scale.takeIf { it > 0.1f } ?: 1f
                val contentH = (webView.contentHeight * scale).toInt().coerceAtLeast(webView.height.coerceAtLeast(640))
                Triple(w, contentH, webView.scrollY)
            }
            val pageHeight = (widthPx * 1.414f).toInt().coerceAtLeast(640) // A4 aspect ratio
            val pageCount = ((totalHeightPx + pageHeight - 1) / pageHeight).coerceIn(1, MAX_PDF_PAGES)

            for (i in 0 until pageCount) {
                if (isCancelled()) throw CancellationException("Cancelled")
                val topY = i * pageHeight
                val sliceHeight = (totalHeightPx - topY).coerceIn(1, pageHeight)
                val info = PdfDocument.PageInfo.Builder(widthPx, pageHeight, i + 1).create()
                val page = pdfDoc.startPage(info)
                withContext(Dispatchers.Main) {
                    val canvas: Canvas = page.canvas
                    canvas.save()
                    canvas.drawColor(android.graphics.Color.WHITE)
                    webView.scrollTo(0, topY)
                    canvas.clipRect(0, 0, widthPx, sliceHeight)
                    webView.draw(canvas)
                    canvas.restore()
                }
                pdfDoc.finishPage(page)
                onStatus("Rendering PDF (${i + 1}/$pageCount)…", 0.25f + 0.55f * ((i + 1).toFloat() / pageCount))
            }

            withContext(Dispatchers.Main) { webView.scrollTo(0, origScrollY) }

            onStatus("Writing PDF file…", 0.84f)
            withContext(Dispatchers.IO) {
                FileOutputStream(outFile).use { fos -> pdfDoc.writeTo(fos) }
            }
        } finally {
            pdfDoc.close()
        }

        if (!outFile.exists() || outFile.length() == 0L) {
            runCatching { outFile.delete() }
            throw IllegalStateException("Failed to create PDF file.")
        }

        onStatus("Saving to download folder…", 0.92f)
        val displayName = "$safeBase.pdf"
        val saveRes = withContext(Dispatchers.IO) {
            DownloadStorageHelper.saveFileToConfiguredFolder(
                context = context,
                source = outFile,
                displayName = displayName,
                mimeType = WebpageFormat.PDF.mimeType,
                customTreeUri = customTreeUri
            )
        }
        rememberMediaStoreUri(context, outFile.absolutePath, saveRes.uri?.let { Uri.parse(it) })
        return WebpageSaveResult(
            localFile = outFile,
            displayName = saveRes.savedDisplayName,
            format = WebpageFormat.PDF,
            sizeBytes = outFile.length(),
            mediaStoreUri = saveRes.uri,
            usedFallback = saveRes.usedFallback,
            warningMessage = saveRes.warningMessage
        )
    }

    suspend fun saveAsZip(
        context: Context,
        webView: WebView,
        pageUrl: String,
        baseName: String,
        settings: NovaSettings,
        proxyManager: ProxyManager,
        customTreeUri: String = "",
        onStatus: (String, Float) -> Unit,
        isCancelled: () -> Boolean
    ): WebpageSaveResult {
        val safeBase = sanitizeBaseFileName(baseName)
        val fileName = "${safeBase}_${System.currentTimeMillis()}.zip"
        val outFile = File(offlineDir(context), fileName)

        onStatus("Extracting HTML & assets…", 0.24f)
        val extractJs = """
            (function(){
              var assets = [];
              var seen = {};
              function add(raw, kind){
                if(!raw || typeof raw !== 'string') return;
                if(raw.indexOf('data:') === 0 || raw.indexOf('blob:') === 0 || raw.indexOf('javascript:') === 0) return;
                var abs = raw;
                try { abs = new URL(raw, location.href).href; } catch(e) { return; }
                if(abs.indexOf('http://') !== 0 && abs.indexOf('https://') !== 0) return;
                if(seen[abs]) return;
                seen[abs] = 1;
                assets.push({raw: raw, url: abs, kind: kind});
              }
              document.querySelectorAll('img[src]').forEach(function(el){
                add(el.currentSrc || el.getAttribute('src'), 'img');
              });
              document.querySelectorAll('link[rel~="stylesheet"][href]').forEach(function(el){
                add(el.getAttribute('href'), 'css');
              });
              document.querySelectorAll('script[src]').forEach(function(el){
                add(el.getAttribute('src'), 'js');
              });
              return JSON.stringify({
                html: '<!DOCTYPE html>\n' + (document.documentElement ? document.documentElement.outerHTML : ''),
                assets: assets.slice(0, $MAX_ZIP_RESOURCES)
              });
            })();
        """.trimIndent()

        val rawJson = evalJsSuspend(webView, extractJs)
        val parsed = runCatching { JSONObject(decodeJsString(rawJson)) }
            .getOrElse { throw IllegalStateException("Could not read webpage HTML.") }
        var html = parsed.optString("html")
        if (html.isBlank()) throw IllegalStateException("Webpage HTML was empty.")

        val assetsArr = parsed.optJSONArray("assets") ?: JSONArray()
        data class AssetSpec(val raw: String, val url: String, val kind: String, val entryPath: String)
        val specs = mutableListOf<AssetSpec>()
        val usedNames = HashSet<String>()

        for (i in 0 until assetsArr.length()) {
            val item = assetsArr.optJSONObject(i) ?: continue
            val raw = item.optString("raw")
            val url = item.optString("url")
            val kind = item.optString("kind", "asset")
            if (url.isBlank()) continue
            val ext = guessAssetExtension(url, kind)
            var candidate = "assets/${kind}_${i + 1}.$ext"
            var suffix = 1
            while (!usedNames.add(candidate)) {
                candidate = "assets/${kind}_${i + 1}_${suffix++}.$ext"
            }
            specs.add(AssetSpec(raw, url, kind, candidate))
        }

        // Build OkHttpClient respecting current Proxy / Private DNS settings (fail closed if active proxy has invalid port)
        val client = buildProxyAwareClient(settings, proxyManager)
        val totalBytes = AtomicLong(0L)
        val completedCount = AtomicInteger(0)
        val skippedCount = AtomicInteger(0)
        val savedAssets = mutableListOf<Pair<AssetSpec, ByteArray>>()
        val semaphore = Semaphore(MAX_CONCURRENT_FETCHES)

        if (specs.isNotEmpty()) {
            onStatus("Downloading ${specs.size} resources…", 0.30f)
            val fetched = withContext(Dispatchers.IO) {
                coroutineScope {
                    specs.map { spec ->
                        async {
                            if (isCancelled()) throw CancellationException("Cancelled")
                            semaphore.withPermit {
                                val bytes = runCatching {
                                    fetchResourceBounded(client, spec.url, totalBytes)
                                }.getOrNull()
                                val done = completedCount.incrementAndGet()
                                val frac = 0.30f + 0.52f * (done.toFloat() / specs.size)
                                if (bytes != null) {
                                    onStatus("Downloaded $done/${specs.size} resources…", frac)
                                    spec to bytes
                                } else {
                                    skippedCount.incrementAndGet()
                                    onStatus("Skipped failed resource ($done/${specs.size})…", frac)
                                    null
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
            fetched.forEach { pair -> if (pair != null) savedAssets.add(pair) }
        }

        if (isCancelled()) throw CancellationException("Cancelled")

        // Rewrite HTML references for downloaded assets so index.html works offline
        for ((spec, _) in savedAssets) {
            if (spec.raw.isNotBlank()) {
                html = html.replace(spec.raw, spec.entryPath)
            }
            html = html.replace(spec.url, spec.entryPath)
        }
        // Inject a small source comment with domain only (avoid persisting private URL queries if incognito)
        val safeDomain = DevLogger.extractDomainOnly(pageUrl).orEmpty()
        if (safeDomain.isNotBlank()) {
            html = "<!-- Saved by Nova Browser from $safeDomain -->\n$html"
        }

        onStatus("Creating ZIP archive…", 0.86f)
        withContext(Dispatchers.IO) {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                zos.putNextEntry(ZipEntry("index.html"))
                zos.write(html.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                for ((spec, bytes) in savedAssets) {
                    if (isCancelled()) throw CancellationException("Cancelled")
                    zos.putNextEntry(ZipEntry(spec.entryPath))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
        }

        if (!outFile.exists() || outFile.length() == 0L) {
            runCatching { outFile.delete() }
            throw IllegalStateException("Failed to create ZIP archive.")
        }

        onStatus("Saving to download folder…", 0.94f)
        val displayName = "$safeBase.zip"
        val saveRes = withContext(Dispatchers.IO) {
            DownloadStorageHelper.saveFileToConfiguredFolder(
                context = context,
                source = outFile,
                displayName = displayName,
                mimeType = WebpageFormat.ZIP.mimeType,
                customTreeUri = customTreeUri
            )
        }
        rememberMediaStoreUri(context, outFile.absolutePath, saveRes.uri?.let { Uri.parse(it) })
        return WebpageSaveResult(
            localFile = outFile,
            displayName = saveRes.savedDisplayName,
            format = WebpageFormat.ZIP,
            sizeBytes = outFile.length(),
            savedAssets = savedAssets.size,
            skippedAssets = skippedCount.get(),
            mediaStoreUri = saveRes.uri,
            usedFallback = saveRes.usedFallback,
            warningMessage = saveRes.warningMessage
        )
    }

    /**
     * Safely reads an offline ZIP bundle into an HTML string with downloaded images/CSS inlined as data URIs
     * so it renders cleanly inside WebView even with allowFileAccess = false.
     */
    fun loadZipAsSelfContainedHtml(zipFile: File): String? {
        if (!zipFile.exists()) return null
        return runCatching {
            val entries = mutableMapOf<String, ByteArray>()
            var totalRead = 0L
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name
                    // Zip-slip protection
                    if (name.contains("..") || name.startsWith("/") || name.contains("\\")) {
                        zis.closeEntry()
                        continue
                    }
                    if (!entry.isDirectory && totalRead < MAX_TOTAL_ZIP_BYTES) {
                        val data = zis.readBytesLimited(MAX_SINGLE_RESOURCE_BYTES)
                        if (data != null) {
                            totalRead += data.size
                            entries[name] = data
                        }
                    }
                    zis.closeEntry()
                }
            }
            var html = entries["index.html"]?.toString(Charsets.UTF_8) ?: return@runCatching null
            for ((path, bytes) in entries) {
                if (path == "index.html") continue
                val mime = mimeForExtension(path.substringAfterLast('.', ""))
                if (path.endsWith(".css", ignoreCase = true)) {
                    val css = bytes.toString(Charsets.UTF_8)
                    val b64 = Base64.getEncoder().encodeToString(css.toByteArray(Charsets.UTF_8))
                    html = html.replace(path, "data:text/css;charset=utf-8;base64,$b64")
                } else if (mime.startsWith("image/") && bytes.size <= 2 * 1024 * 1024) {
                    val b64 = Base64.getEncoder().encodeToString(bytes)
                    html = html.replace(path, "data:$mime;base64,$b64")
                }
            }
            html
        }.getOrNull()
    }

    fun deleteSavedFiles(context: Context, localFilePath: String) {
        runCatching {
            val f = File(localFilePath)
            if (f.exists()) f.delete()
        }
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(URI_MAP_PREFS, Context.MODE_PRIVATE)
            val uriStr = prefs.getString(localFilePath, null)
            if (!uriStr.isNullOrBlank()) {
                runCatching { context.contentResolver.delete(Uri.parse(uriStr), null, null) }
                prefs.edit().remove(localFilePath).apply()
            }
        }
    }

    private fun buildProxyAwareClient(settings: NovaSettings, proxyManager: ProxyManager): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)

        val needsProxy = proxyManager.localProxyServer.shouldBeActive(settings)
        if (needsProxy) {
            val port = proxyManager.localProxyServer.ensureStarted()
            if (port !in 1..65535) {
                throw IllegalStateException("Local proxy/DNS server is unavailable (fail-closed).")
            }
            builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)))
        } else {
            builder.proxy(Proxy.NO_PROXY)
        }
        return builder.build()
    }

    private fun fetchResourceBounded(client: OkHttpClient, url: String, totalBytes: AtomicLong): ByteArray? {
        if (totalBytes.get() >= MAX_TOTAL_ZIP_BYTES) return null
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 NovaBrowser/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body ?: return null
            val declared = body.contentLength()
            if (declared > MAX_SINGLE_RESOURCE_BYTES) return null
            val bytes = body.byteStream().readBytesLimited(MAX_SINGLE_RESOURCE_BYTES) ?: return null
            val newTotal = totalBytes.addAndGet(bytes.size.toLong())
            if (newTotal > MAX_TOTAL_ZIP_BYTES) {
                totalBytes.addAndGet(-bytes.size.toLong())
                return null
            }
            return bytes
        }
    }

    private fun java.io.InputStream.readBytesLimited(limit: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n == -1) break
            total += n
            if (total > limit) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun exportToDownloads(context: Context, source: File, displayName: String, mimeType: String): Uri? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NovaBrowser")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { inp -> inp.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val dlDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                    "NovaBrowser"
                ).apply { mkdirs() }
                val dest = File(dlDir, displayName)
                source.copyTo(dest, overwrite = true)
                Uri.fromFile(dest)
            }
        }.getOrNull()
    }

    private fun rememberMediaStoreUri(context: Context, localPath: String, uri: Uri?) {
        if (uri == null) return
        runCatching {
            context.applicationContext.getSharedPreferences(URI_MAP_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(localPath, uri.toString())
                .apply()
        }
    }

    private fun offlineDir(context: Context): File =
        File(context.applicationContext.filesDir, "offline_pages").apply { mkdirs() }

    private fun guessAssetExtension(url: String, kind: String): String {
        val clean = url.substringBefore('?').substringBefore('#')
        val ext = clean.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.length in 2..5 && ext.all { it.isLetterOrDigit() }) return ext
        return when (kind) {
            "css" -> "css"
            "js" -> "js"
            "img" -> "png"
            else -> "bin"
        }
    }

    private fun mimeForExtension(ext: String): String = when (ext.lowercase(Locale.US)) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "css" -> "text/css"
        "js" -> "application/javascript"
        else -> "application/octet-stream"
    }

    private suspend fun evalJsSuspend(webView: WebView, js: String): String? =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    webView.evaluateJavascript(js) { res ->
                        if (cont.isActive) cont.resume(res)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching { JSONObject("{\"v\":$raw}").getString("v") }.getOrDefault(raw)
    }
}
