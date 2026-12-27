package com.python.Nova.webapps

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.python.Nova.model.WEB_APP_DOMAIN_SUFFIX
import com.python.Nova.model.WEB_APP_ICON_COLORS
import com.python.Nova.model.WebAppEntry
import com.python.Nova.model.WebAppFileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private val Context.webAppsDataStore: DataStore<Preferences> by preferencesDataStore(name = "nova_my_web_apps")

/**
 * Private storage and isolated origin server for My Web Apps.
 *
 * Security guarantees:
 * - Each app lives in `filesDir/my_web_apps/<app-id>/` and is served strictly on
 *   `https://<app-id>.webapps.invalid/` via `shouldInterceptRequest`.
 * - Path traversal, null bytes, encoded separators, and symlinks are blocked.
 * - Cross-app requests and third-party requests targeting `.webapps.invalid` return 403.
 * - Unknown `.webapps.invalid` hosts return 404 locally so they never leak to DNS.
 * - ZIP imports enforce strict compressed size, total uncompressed size, per-file size,
 *   entry count, and compression ratio (zip bomb) limits.
 * - Online requests (fetch, APIs, CDNs) return null so Chromium routes them through
 *   active DNS, Proxy, VPN, and Tor settings; local assets work 100% offline.
 */
class WebAppManager(private val context: Context) {

    private data class RegisteredApp(
        val id: String,
        val name: String,
        val canonicalDir: File,
        val entryFile: String,
        val isTemporary: Boolean
    )

    companion object {
        private const val ROOT_FOLDER = "my_web_apps"
        private const val MAX_ZIP_COMPRESSED_BYTES = 25L * 1024L * 1024L // 25 MB
        private const val MAX_ZIP_UNCOMPRESSED_BYTES = 50L * 1024L * 1024L // 50 MB
        private const val MAX_SINGLE_FILE_BYTES = 15L * 1024L * 1024L // 15 MB
        private const val MAX_PASTED_HTML_BYTES = 5L * 1024L * 1024L // 5 MB
        private const val MAX_ZIP_ENTRIES = 500
        private const val MAX_EDIT_FILE_BYTES = 2L * 1024L * 1024L // 2 MB editor cap
        private const val MAX_ZIP_RATIO = 120L

        private val APP_ID_REGEX = Regex("""^(app|tmp)-[a-z0-9]{10}$""")
        private val ID_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
        private val EDITABLE_EXTENSIONS = setOf(
            "html", "htm", "css", "js", "mjs", "cjs", "json", "txt", "svg", "xml", "md", "webmanifest"
        )
        private val TEXT_MIME_EXTENSIONS = setOf(
            "html", "htm", "css", "js", "mjs", "cjs", "json", "txt", "svg", "xml", "md", "webmanifest", "csv"
        )

        fun isWebAppHost(host: String?): Boolean {
            if (host.isNullOrBlank()) return false
            return host.lowercase(Locale.ROOT).trimEnd('.').endsWith(WEB_APP_DOMAIN_SUFFIX)
        }

        fun extractAppIdFromHost(host: String?): String? {
            if (host.isNullOrBlank()) return null
            val clean = host.lowercase(Locale.ROOT).trimEnd('.')
            if (!clean.endsWith(WEB_APP_DOMAIN_SUFFIX)) return null
            val id = clean.removeSuffix(WEB_APP_DOMAIN_SUFFIX)
            return id.takeIf { APP_ID_REGEX.matches(it) }
        }
    }

    private val appsKey = stringPreferencesKey("saved_web_apps_v1")
    private val rng = SecureRandom()
    private val baseDir: File by lazy {
        File(context.filesDir, ROOT_FOLDER).apply { if (!exists()) mkdirs() }
    }

    // Lock-free lookup map read on Chromium's background thread inside shouldInterceptRequest.
    private val registry = ConcurrentHashMap<String, RegisteredApp>()

    private val _apps = MutableStateFlow<List<WebAppEntry>>(emptyList())
    val apps: StateFlow<List<WebAppEntry>> = _apps.asStateFlow()

    val savedAppsFlow: Flow<List<WebAppEntry>> = context.webAppsDataStore.data.map { prefs ->
        decodeApps(prefs[appsKey].orEmpty()).filter { !it.isTemporary }
    }

    suspend fun initAndCleanup() = withContext(Dispatchers.IO) {
        val loaded = decodeApps(context.webAppsDataStore.data.first()[appsKey].orEmpty())
            .filter { !it.isTemporary }
        val valid = mutableListOf<WebAppEntry>()
        registry.clear()

        // Remove stale temporary previews and orphan folders safely.
        val validIds = loaded.map { it.id }.toSet()
        baseDir.listFiles()?.forEach { child ->
            if (child.name.startsWith("tmp-") || (child.isDirectory && child.name !in validIds)) {
                runCatching { child.deleteRecursively() }
            }
        }

        loaded.forEach { entry ->
            if (APP_ID_REGEX.matches(entry.id)) {
                val dir = File(baseDir, entry.id).canonicalFile
                if (isStrictlyInside(baseDir.canonicalFile, dir) && dir.isDirectory) {
                    val (bytes, count) = measureDir(dir)
                    val refreshed = entry.copy(totalBytes = bytes, fileCount = count.coerceAtLeast(1))
                    valid.add(refreshed)
                    registerInMemory(refreshed, dir)
                }
            }
        }
        _apps.value = valid.sortedByDescending { it.updatedAt }
    }

    fun getAppDisplayNameByHost(host: String?): String? {
        val id = extractAppIdFromHost(host) ?: return null
        return registry[id]?.name
    }

    /**
     * Thread-safe Chromium request interceptor.
     * Runs on a Chromium background thread: never touches DB, DataStore, UI, or logs.
     */
    fun interceptRequest(request: WebResourceRequest, pageHost: String?): WebResourceResponse? {
        val uri = request.url ?: return null
        val reqHost = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
        if (!reqHost.endsWith(WEB_APP_DOMAIN_SUFFIX)) return null

        // Block other websites or other web apps from fetching this web app's resources.
        val normalizedPageHost = pageHost?.lowercase(Locale.ROOT)?.trimEnd('.')
        if (!request.isForMainFrame && !normalizedPageHost.isNullOrBlank() && normalizedPageHost != reqHost) {
            return textErrorResponse(403, "Forbidden", "Cross-origin access to web apps is blocked.")
        }

        val appId = extractAppIdFromHost(reqHost)
            ?: return textErrorResponse(404, "Not Found", "Invalid web app origin.")
        val app = registry[appId]
            ?: return textErrorResponse(404, "Not Found", "Web app not found or deleted.")

        val rawPath = uri.encodedPath ?: "/"
        val decodedPath = runCatching { URLDecoder.decode(rawPath, "UTF-8") }.getOrNull()
            ?: return textErrorResponse(400, "Bad Request", "Invalid request path.")

        if (decodedPath.contains('\u0000') || decodedPath.contains('\\')) {
            return textErrorResponse(400, "Bad Request", "Blocked unsafe path.")
        }
        val cleanRel = decodedPath.trimStart('/')
        val segments = cleanRel.split('/')
        if (segments.any { it == ".." }) {
            return textErrorResponse(403, "Forbidden", "Path traversal blocked.")
        }

        val relativeTarget = when {
            cleanRel.isBlank() || decodedPath.endsWith("/") -> {
                if (cleanRel.isBlank()) app.entryFile else "$cleanRel/index.html".replace("//", "/")
            }
            else -> cleanRel
        }

        val targetFile = runCatching {
            File(app.canonicalDir, relativeTarget).canonicalFile
        }.getOrNull() ?: return textErrorResponse(400, "Bad Request", "Invalid file path.")

        if (!isStrictlyInside(app.canonicalDir, targetFile)) {
            return textErrorResponse(403, "Forbidden", "Access outside app storage blocked.")
        }

        val finalFile = when {
            targetFile.isFile -> targetFile
            targetFile.isDirectory -> {
                val nested = File(targetFile, "index.html").canonicalFile
                if (isStrictlyInside(app.canonicalDir, nested) && nested.isFile) nested else null
            }
            else -> null
        } ?: return textErrorResponse(404, "Not Found", "File not found in this web app.")

        return runCatching {
            val mime = guessMimeType(finalFile.name)
            val ext = finalFile.extension.lowercase(Locale.ROOT)
            val encoding = if (ext in TEXT_MIME_EXTENSIONS) "UTF-8" else null
            val headers = mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Referrer-Policy" to "no-referrer",
                "Cache-Control" to "no-store, no-cache, must-revalidate",
                "Cross-Origin-Resource-Policy" to "same-origin"
            )
            WebResourceResponse(
                mime,
                encoding,
                200,
                "OK",
                headers,
                FileInputStream(finalFile).buffered(16 * 1024)
            )
        }.getOrElse {
            textErrorResponse(500, "Internal Error", "Could not read app resource.")
        }
    }

    suspend fun importHtmlFileToDraft(uri: Uri, fallbackName: String = "My Web App"): Result<WebAppEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = readUriBounded(uri, MAX_SINGLE_FILE_BYTES, "HTML file exceeds 15 MB limit.")
                require(bytes.isNotEmpty()) { "Selected HTML file is empty." }
                val id = generateId(temporary = true)
                val dir = createAppDir(id)
                try {
                    val outFile = File(dir, "index.html").canonicalFile
                    require(isStrictlyInside(dir, outFile)) { "Invalid destination path." }
                    FileOutputStream(outFile).use { it.write(bytes) }
                    val cleanName = fallbackName.substringBeforeLast('.').trim().ifBlank { "My Web App" }.take(60)
                    val entry = WebAppEntry(
                        id = id,
                        name = cleanName,
                        entryFile = "index.html",
                        iconColorArgb = pickColorForId(id),
                        totalBytes = bytes.size.toLong(),
                        fileCount = 1,
                        isTemporary = true
                    )
                    registerInMemory(entry, dir)
                    entry
                } catch (e: Throwable) {
                    runCatching { dir.deleteRecursively() }
                    throw e
                }
            }
        }

    suspend fun importZipFileToDraft(uri: Uri, fallbackName: String = "My Web App"): Result<WebAppEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val compressedBytes = readUriBounded(uri, MAX_ZIP_COMPRESSED_BYTES, "ZIP file exceeds 25 MB limit.")
                require(compressedBytes.isNotEmpty()) { "Selected ZIP file is empty." }
                val id = generateId(temporary = true)
                val dir = createAppDir(id)
                try {
                    val (entryFile, totalBytes, fileCount) = extractZipSafely(compressedBytes, dir)
                    val cleanName = fallbackName.substringBeforeLast('.').trim().ifBlank { "My Web App" }.take(60)
                    val entry = WebAppEntry(
                        id = id,
                        name = cleanName,
                        entryFile = entryFile,
                        iconColorArgb = pickColorForId(id),
                        totalBytes = totalBytes,
                        fileCount = fileCount,
                        isTemporary = true
                    )
                    registerInMemory(entry, dir)
                    entry
                } catch (e: Throwable) {
                    runCatching { dir.deleteRecursively() }
                    throw e
                }
            }
        }

    suspend fun importPastedHtmlToDraft(html: String, name: String, iconEmoji: String, iconColorArgb: Long): Result<WebAppEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = html.toByteArray(Charsets.UTF_8)
                require(bytes.isNotEmpty()) { "HTML code cannot be empty." }
                require(bytes.size <= MAX_PASTED_HTML_BYTES) { "Pasted HTML exceeds 5 MB limit." }
                val id = generateId(temporary = true)
                val dir = createAppDir(id)
                try {
                    val outFile = File(dir, "index.html").canonicalFile
                    FileOutputStream(outFile).use { it.write(bytes) }
                    val entry = WebAppEntry(
                        id = id,
                        name = name.trim().ifBlank { "My Web App" }.take(60),
                        entryFile = "index.html",
                        iconEmoji = iconEmoji.ifBlank { "🌐" },
                        iconColorArgb = iconColorArgb,
                        totalBytes = bytes.size.toLong(),
                        fileCount = 1,
                        isTemporary = true
                    )
                    registerInMemory(entry, dir)
                    entry
                } catch (e: Throwable) {
                    runCatching { dir.deleteRecursively() }
                    throw e
                }
            }
        }

    suspend fun saveDraftAsPermanent(
        draft: WebAppEntry,
        name: String,
        iconEmoji: String,
        iconColorArgb: Long
    ): Result<WebAppEntry> = withContext(Dispatchers.IO) {
        runCatching {
            require(APP_ID_REGEX.matches(draft.id)) { "Invalid draft ID." }
            val srcDir = File(baseDir, draft.id).canonicalFile
            require(isStrictlyInside(baseDir.canonicalFile, srcDir) && srcDir.isDirectory) {
                "Temporary draft files are no longer available."
            }
            val newId = generateId(temporary = false)
            val dstDir = File(baseDir, newId).canonicalFile
            require(isStrictlyInside(baseDir.canonicalFile, dstDir)) { "Invalid destination path." }
            if (!srcDir.renameTo(dstDir)) {
                srcDir.copyRecursively(dstDir, overwrite = true)
                srcDir.deleteRecursively()
            }
            registry.remove(draft.id)
            val (bytes, count) = measureDir(dstDir)
            val now = System.currentTimeMillis()
            val saved = WebAppEntry(
                id = newId,
                name = name.trim().ifBlank { "My Web App" }.take(60),
                entryFile = draft.entryFile,
                iconEmoji = iconEmoji.ifBlank { "🌐" },
                iconColorArgb = iconColorArgb,
                createdAt = now,
                updatedAt = now,
                totalBytes = bytes,
                fileCount = count.coerceAtLeast(1),
                isTemporary = false
            )
            registerInMemory(saved, dstDir)
            upsertPersisted(saved)
            saved
        }
    }

    suspend fun discardDraft(draftId: String) = withContext(Dispatchers.IO) {
        if (!draftId.startsWith("tmp-") || !APP_ID_REGEX.matches(draftId)) return@withContext
        registry.remove(draftId)
        val dir = File(baseDir, draftId).canonicalFile
        if (isStrictlyInside(baseDir.canonicalFile, dir)) {
            runCatching { dir.deleteRecursively() }
        }
    }

    suspend fun renameApp(id: String, newName: String, iconEmoji: String, iconColorArgb: Long): Result<WebAppEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanName = newName.trim().take(60)
                require(cleanName.isNotEmpty()) { "App name cannot be empty." }
                val existing = _apps.value.firstOrNull { it.id == id } ?: error("App not found.")
                val updated = existing.copy(
                    name = cleanName,
                    iconEmoji = iconEmoji.ifBlank { existing.iconEmoji },
                    iconColorArgb = iconColorArgb,
                    updatedAt = System.currentTimeMillis()
                )
                val dir = File(baseDir, id).canonicalFile
                if (isStrictlyInside(baseDir.canonicalFile, dir) && dir.isDirectory) {
                    registerInMemory(updated, dir)
                }
                upsertPersisted(updated)
                updated
            }
        }

    suspend fun duplicateApp(id: String): Result<WebAppEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = _apps.value.firstOrNull { it.id == id } ?: error("App not found.")
            val srcDir = File(baseDir, id).canonicalFile
            require(isStrictlyInside(baseDir.canonicalFile, srcDir) && srcDir.isDirectory) {
                "Source app files not found."
            }
            val newId = generateId(temporary = false)
            val dstDir = createAppDir(newId)
            try {
                srcDir.copyRecursively(dstDir, overwrite = true)
                val (bytes, count) = measureDir(dstDir)
                val now = System.currentTimeMillis()
                val copyEntry = existing.copy(
                    id = newId,
                    name = "${existing.name} (Copy)".take(60),
                    createdAt = now,
                    updatedAt = now,
                    totalBytes = bytes,
                    fileCount = count.coerceAtLeast(1),
                    isTemporary = false
                )
                registerInMemory(copyEntry, dstDir)
                upsertPersisted(copyEntry)
                copyEntry
            } catch (e: Throwable) {
                runCatching { dstDir.deleteRecursively() }
                throw e
            }
        }
    }

    suspend fun replaceAppWithFile(id: String, uri: Uri, isZip: Boolean): Result<WebAppEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = _apps.value.firstOrNull { it.id == id } ?: error("App not found.")
                val targetDir = File(baseDir, id).canonicalFile
                require(isStrictlyInside(baseDir.canonicalFile, targetDir)) { "Invalid app directory." }
                val tempDir = File(baseDir, "swap-${System.nanoTime()}").canonicalFile
                tempDir.mkdirs()
                try {
                    val (entryFile, totalBytes, fileCount) = if (isZip) {
                        val compressed = readUriBounded(uri, MAX_ZIP_COMPRESSED_BYTES, "ZIP file exceeds 25 MB limit.")
                        extractZipSafely(compressed, tempDir)
                    } else {
                        val bytes = readUriBounded(uri, MAX_SINGLE_FILE_BYTES, "HTML file exceeds 15 MB limit.")
                        require(bytes.isNotEmpty()) { "Selected HTML file is empty." }
                        FileOutputStream(File(tempDir, "index.html")).use { it.write(bytes) }
                        Triple("index.html", bytes.size.toLong(), 1)
                    }
                    // Atomic-ish swap: clear target only after extraction/validation succeeded.
                    val backupDir = File(baseDir, "bak-${System.nanoTime()}").canonicalFile
                    val movedOld = if (targetDir.exists()) targetDir.renameTo(backupDir) else true
                    if (!movedOld) {
                        targetDir.deleteRecursively()
                    }
                    if (!tempDir.renameTo(targetDir)) {
                        tempDir.copyRecursively(targetDir, overwrite = true)
                        tempDir.deleteRecursively()
                    }
                    if (backupDir.exists()) backupDir.deleteRecursively()

                    val updated = existing.copy(
                        entryFile = entryFile,
                        totalBytes = totalBytes,
                        fileCount = fileCount,
                        updatedAt = System.currentTimeMillis()
                    )
                    registerInMemory(updated, targetDir)
                    upsertPersisted(updated)
                    updated
                } catch (e: Throwable) {
                    runCatching { tempDir.deleteRecursively() }
                    throw e
                }
            }
        }

    suspend fun listAppFiles(id: String): List<WebAppFileInfo> = withContext(Dispatchers.IO) {
        if (!APP_ID_REGEX.matches(id)) return@withContext emptyList()
        val dir = File(baseDir, id).canonicalFile
        if (!isStrictlyInside(baseDir.canonicalFile, dir) || !dir.isDirectory) return@withContext emptyList()
        val basePath = dir.canonicalPath + File.separator
        dir.walkTopDown()
            .filter { it.isFile }
            .map { file ->
                val rel = file.canonicalPath.removePrefix(basePath).replace(File.separatorChar, '/')
                val ext = file.extension.lowercase(Locale.ROOT)
                val size = file.length()
                WebAppFileInfo(
                    relativePath = rel,
                    sizeBytes = size,
                    isEditableText = ext in EDITABLE_EXTENSIONS && size <= MAX_EDIT_FILE_BYTES
                )
            }
            .sortedWith(compareBy({ !it.relativePath.equals("index.html", ignoreCase = true) }, { it.relativePath }))
            .toList()
    }

    suspend fun readAppTextFile(id: String, relativePath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveSafeAppFile(id, relativePath)
            require(file.isFile) { "File not found." }
            require(file.length() <= MAX_EDIT_FILE_BYTES) { "File is too large for the built-in editor (> 2 MB)." }
            file.readText(Charsets.UTF_8)
        }
    }

    suspend fun writeAppTextFile(id: String, relativePath: String, content: String): Result<WebAppEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = content.toByteArray(Charsets.UTF_8)
                require(bytes.size <= MAX_EDIT_FILE_BYTES) { "Content exceeds 2 MB editor limit." }
                val file = resolveSafeAppFile(id, relativePath)
                file.parentFile?.mkdirs()
                FileOutputStream(file).use { it.write(bytes) }

                val existing = _apps.value.firstOrNull { it.id == id } ?: error("App not found.")
                val dir = File(baseDir, id).canonicalFile
                val (totalBytes, count) = measureDir(dir)
                val updated = existing.copy(
                    totalBytes = totalBytes,
                    fileCount = count.coerceAtLeast(1),
                    updatedAt = System.currentTimeMillis()
                )
                registerInMemory(updated, dir)
                upsertPersisted(updated)
                updated
            }
        }

    suspend fun exportAppToZip(id: String, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!APP_ID_REGEX.matches(id)) error("Invalid app ID.")
            val dir = File(baseDir, id).canonicalFile
            require(isStrictlyInside(baseDir.canonicalFile, dir) && dir.isDirectory) {
                "App files not found."
            }
            val basePath = dir.canonicalPath + File.separator
            val out = context.contentResolver.openOutputStream(destUri)
                ?: error("Cannot write to selected export location.")
            out.use { rawOut ->
                ZipOutputStream(rawOut.buffered(16 * 1024)).use { zos ->
                    dir.walkTopDown().filter { it.isFile }.forEach { f ->
                        val rel = f.canonicalPath.removePrefix(basePath).replace(File.separatorChar, '/')
                        val entry = ZipEntry(rel)
                        zos.putNextEntry(entry)
                        FileInputStream(f).use { fis -> fis.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        }
    }

    suspend fun deleteApp(id: String): Result<WebAppEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = _apps.value.firstOrNull { it.id == id } ?: error("App not found.")
            registry.remove(id)
            val dir = File(baseDir, id).canonicalFile
            if (isStrictlyInside(baseDir.canonicalFile, dir) && dir.exists()) {
                dir.deleteRecursively()
            }
            val remaining = _apps.value.filterNot { it.id == id }
            _apps.value = remaining
            savePersistedList(remaining)
            existing
        }
    }

    private fun extractZipSafely(compressedBytes: ByteArray, destDir: File): Triple<String, Long, Int> {
        val canonicalDest = destDir.canonicalFile
        var entryCount = 0
        var totalWritten = 0L
        val maxAllowedByRatio = (compressedBytes.size.toLong() * MAX_ZIP_RATIO).coerceAtLeast(1024L * 1024L)
        val effectiveUncompressedCap = minOf(MAX_ZIP_UNCOMPRESSED_BYTES, maxAllowedByRatio)
        val extractedPaths = mutableListOf<String>()

        ZipInputStream(ByteArrayInputStream(compressedBytes).buffered()).use { zis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val ze = zis.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { "ZIP contains too many files (max $MAX_ZIP_ENTRIES)." }
                val rawName = ze.name.orEmpty().replace('\\', '/')
                if (rawName.contains('\u0000') || rawName.startsWith("/") || rawName.startsWith("__MACOSX/")) {
                    zis.closeEntry()
                    continue
                }
                val parts = rawName.split('/').filter { it.isNotEmpty() }
                if (parts.any { it == ".." || it == "." }) {
                    throw IllegalArgumentException("Blocked unsafe path in ZIP: $rawName")
                }
                val normalized = parts.joinToString("/")
                if (normalized.isBlank()) {
                    zis.closeEntry()
                    continue
                }
                if (ze.isDirectory) {
                    val d = File(canonicalDest, normalized).canonicalFile
                    require(isStrictlyInside(canonicalDest, d)) { "Blocked directory traversal in ZIP." }
                    d.mkdirs()
                    zis.closeEntry()
                    continue
                }

                val outFile = File(canonicalDest, normalized).canonicalFile
                require(isStrictlyInside(canonicalDest, outFile)) { "Blocked path traversal in ZIP." }
                outFile.parentFile?.mkdirs()

                var entryBytes = 0L
                FileOutputStream(outFile).buffered(16 * 1024).use { fos ->
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        entryBytes += read
                        totalWritten += read
                        require(entryBytes <= MAX_SINGLE_FILE_BYTES) {
                            "A file inside the ZIP exceeds the 15 MB limit."
                        }
                        require(totalWritten <= effectiveUncompressedCap) {
                            "ZIP expands too large (possible zip bomb or > 50 MB total)."
                        }
                        fos.write(buf, 0, read)
                    }
                }
                extractedPaths.add(normalized)
                zis.closeEntry()
            }
        }

        require(extractedPaths.isNotEmpty()) { "ZIP archive contains no usable files." }

        // If every file is nested inside one single wrapper folder (e.g. "site/index.html"), flatten it.
        val topSegments = extractedPaths.map { it.substringBefore('/') }.distinct()
        val hasSlashInAll = extractedPaths.all { it.contains('/') }
        if (topSegments.size == 1 && hasSlashInAll) {
            val wrapperDir = File(canonicalDest, topSegments.first()).canonicalFile
            if (isStrictlyInside(canonicalDest, wrapperDir) && wrapperDir.isDirectory) {
                val flattenedTmp = File(baseDir, "flat-${System.nanoTime()}").canonicalFile
                wrapperDir.copyRecursively(flattenedTmp, overwrite = true)
                canonicalDest.deleteRecursively()
                flattenedTmp.renameTo(canonicalDest)
                val stripped = extractedPaths.map { it.substringAfter('/') }
                extractedPaths.clear()
                extractedPaths.addAll(stripped)
            }
        }

        val entryFile = extractedPaths.firstOrNull { it.equals("index.html", ignoreCase = true) }
            ?: extractedPaths.firstOrNull { it.endsWith("/index.html", ignoreCase = true) }
            ?: extractedPaths.firstOrNull { it.endsWith(".html", ignoreCase = true) || it.endsWith(".htm", ignoreCase = true) }
            ?: error("ZIP must contain an index.html (or another .html) file.")

        return Triple(entryFile, totalWritten, extractedPaths.size)
    }

    private fun resolveSafeAppFile(id: String, relativePath: String): File {
        require(APP_ID_REGEX.matches(id)) { "Invalid app ID." }
        require(!relativePath.contains('\u0000') && !relativePath.contains('\\')) { "Invalid file path." }
        val clean = relativePath.trimStart('/')
        require(clean.isNotBlank() && clean.split('/').none { it == ".." }) { "Blocked unsafe path." }
        val appDir = File(baseDir, id).canonicalFile
        require(isStrictlyInside(baseDir.canonicalFile, appDir) && appDir.isDirectory) { "App not found." }
        val target = File(appDir, clean).canonicalFile
        require(isStrictlyInside(appDir, target)) { "Access outside app directory blocked." }
        return target
    }

    private fun readUriBounded(uri: Uri, maxBytes: Long, limitError: String): ByteArray {
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Unable to open selected file.")
        stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                require(total <= maxBytes) { limitError }
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    private fun registerInMemory(entry: WebAppEntry, canonicalDir: File) {
        registry[entry.id] = RegisteredApp(
            id = entry.id,
            name = entry.name,
            canonicalDir = canonicalDir.canonicalFile,
            entryFile = entry.entryFile.ifBlank { "index.html" },
            isTemporary = entry.isTemporary
        )
    }

    private fun createAppDir(id: String): File {
        val dir = File(baseDir, id).canonicalFile
        require(isStrictlyInside(baseDir.canonicalFile, dir)) { "Invalid app directory." }
        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()
        return dir
    }

    private fun isStrictlyInside(parentCanonical: File, childCanonical: File): Boolean {
        val p = parentCanonical.path.trimEnd(File.separatorChar) + File.separator
        return childCanonical.path.startsWith(p)
    }

    private fun measureDir(dir: File): Pair<Long, Int> {
        var bytes = 0L
        var count = 0
        dir.walkTopDown().filter { it.isFile }.forEach {
            bytes += it.length()
            count++
        }
        return bytes to count
    }

    private fun generateId(temporary: Boolean): String {
        val prefix = if (temporary) "tmp-" else "app-"
        repeat(20) {
            val suffix = buildString(10) {
                repeat(10) { append(ID_CHARS[rng.nextInt(ID_CHARS.length)]) }
            }
            val candidate = prefix + suffix
            if (!File(baseDir, candidate).exists() && !registry.containsKey(candidate)) {
                return candidate
            }
        }
        return prefix + java.lang.Long.toString(System.nanoTime(), 36).takeLast(10).padStart(10, '0')
    }

    private fun pickColorForId(id: String): Long =
        WEB_APP_ICON_COLORS[kotlin.math.abs(id.hashCode()) % WEB_APP_ICON_COLORS.size]

    private suspend fun upsertPersisted(entry: WebAppEntry) {
        val current = _apps.value.toMutableList()
        val idx = current.indexOfFirst { it.id == entry.id }
        if (idx >= 0) current[idx] = entry else current.add(0, entry)
        val sorted = current.filter { !it.isTemporary }.sortedByDescending { it.updatedAt }
        _apps.value = sorted
        savePersistedList(sorted)
    }

    private suspend fun savePersistedList(list: List<WebAppEntry>) {
        val encoded = encodeApps(list)
        context.webAppsDataStore.edit { prefs ->
            prefs[appsKey] = encoded
        }
    }

    private fun encodeApps(list: List<WebAppEntry>): String = runCatching {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("entryFile", e.entryFile)
                    put("iconEmoji", e.iconEmoji)
                    put("iconColorArgb", e.iconColorArgb)
                    put("createdAt", e.createdAt)
                    put("updatedAt", e.updatedAt)
                    put("totalBytes", e.totalBytes)
                    put("fileCount", e.fileCount)
                }
            )
        }
        arr.toString()
    }.getOrDefault("[]")

    private fun decodeApps(raw: String): List<WebAppEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (!APP_ID_REGEX.matches(id)) continue
                    add(
                        WebAppEntry(
                            id = id,
                            name = o.optString("name", "Web App").take(60),
                            entryFile = o.optString("entryFile", "index.html").ifBlank { "index.html" },
                            iconEmoji = o.optString("iconEmoji", "🌐").ifBlank { "🌐" },
                            iconColorArgb = o.optLong("iconColorArgb", 0xFF4F46E5L),
                            createdAt = o.optLong("createdAt", 0L),
                            updatedAt = o.optLong("updatedAt", 0L),
                            totalBytes = o.optLong("totalBytes", 0L),
                            fileCount = o.optInt("fileCount", 1),
                            isTemporary = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun textErrorResponse(code: Int, reason: String, body: String): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "UTF-8",
            code,
            reason,
            mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Referrer-Policy" to "no-referrer"
            ),
            ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))
        )

    private fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs", "cjs" -> "text/javascript"
        "json" -> "application/json"
        "webmanifest" -> "application/manifest+json"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "ico" -> "image/x-icon"
        "avif" -> "image/avif"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "m4a" -> "audio/mp4"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "wasm" -> "application/wasm"
        "xml" -> "application/xml"
        "pdf" -> "application/pdf"
        "txt", "md", "csv" -> "text/plain"
        else -> "application/octet-stream"
    }
}
