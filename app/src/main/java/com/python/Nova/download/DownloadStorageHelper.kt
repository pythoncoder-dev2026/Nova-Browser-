package com.python.Nova.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale

/**
 * Zero-permission Storage Access Framework (SAF) + MediaStore download helper.
 * Supports:
 * - Default phone Downloads folder (Downloads/NovaBrowser)
 * - User-picked folder via ACTION_OPEN_DOCUMENT_TREE with persisted read/write grant
 * - Reliable existence & permission validation
 * - Automatic fallback to default Downloads folder with warning if custom folder is deleted or inaccessible
 */
object DownloadStorageHelper {

    const val DEFAULT_FOLDER_LABEL = "Downloads/NovaBrowser"
    private const val SUBFOLDER_NAME = "NovaBrowser"
    private const val URI_MAP_PREFS = "nova_saved_download_uris"

    data class FolderStatus(
        val usingCustom: Boolean,
        val displayPath: String,
        val isAccessible: Boolean,
        val warningMessage: String? = null
    )

    data class SaveResult(
        val uri: String?,
        val filePath: String?,
        val savedDisplayName: String,
        val usedFallback: Boolean,
        val warningMessage: String? = null
    )

    fun persistTreePermission(context: Context, treeUri: Uri): Boolean {
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        }.getOrDefault(false)
    }

    fun releaseTreePermission(context: Context, treeUriStr: String) {
        if (treeUriStr.isBlank()) return
        runCatching {
            val uri = Uri.parse(treeUriStr)
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
    }

    fun formatTreeUriLabel(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val parts = docId.split(":", limit = 2)
            val volume = parts.getOrNull(0).orEmpty()
            val relPath = parts.getOrNull(1).orEmpty().trim('/')
            val volumeLabel = when {
                volume.equals("primary", ignoreCase = true) -> "Internal storage"
                volume.equals("home", ignoreCase = true) -> "Documents"
                volume.isNotBlank() -> volume
                else -> "Storage"
            }
            return if (relPath.isNotBlank()) "$volumeLabel/$relPath" else volumeLabel
        }
        return treeUri.lastPathSegment?.replace(':', '/')?.ifBlank { "Custom folder" } ?: "Custom folder"
    }

    fun hasValidTreeAccess(context: Context, treeUriStr: String): Boolean {
        if (treeUriStr.isBlank()) return false
        return runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val persisted = context.contentResolver.persistedUriPermissions.firstOrNull { perm ->
                perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
            } ?: return@runCatching false

            if (!persisted.isWritePermission) return@runCatching false

            val docId = DocumentsContract.getTreeDocumentId(treeUri) ?: return@runCatching false
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@runCatching false
                val mime = cursor.getString(1).orEmpty()
                mime == DocumentsContract.Document.MIME_TYPE_DIR
            } ?: false
        }.getOrDefault(false)
    }

    fun inspectFolderStatus(context: Context, customTreeUri: String, savedLabel: String): FolderStatus {
        if (customTreeUri.isBlank()) {
            return FolderStatus(
                usingCustom = false,
                displayPath = DEFAULT_FOLDER_LABEL,
                isAccessible = true
            )
        }
        val label = savedLabel.ifBlank { runCatching { formatTreeUriLabel(Uri.parse(customTreeUri)) }.getOrDefault("Custom folder") }
        val accessible = hasValidTreeAccess(context, customTreeUri)
        return if (accessible) {
            FolderStatus(
                usingCustom = true,
                displayPath = label,
                isAccessible = true
            )
        } else {
            FolderStatus(
                usingCustom = true,
                displayPath = label,
                isAccessible = false,
                warningMessage = "Selected folder is missing or access was lost. Downloads will fall back to $DEFAULT_FOLDER_LABEL."
            )
        }
    }

    fun saveFileToConfiguredFolder(
        context: Context,
        source: File,
        displayName: String,
        mimeType: String,
        customTreeUri: String
    ): SaveResult {
        val safeName = sanitizeDisplayName(displayName)
        val effectiveMime = mimeType.ifBlank { "application/octet-stream" }
        return source.inputStream().use { input ->
            saveStreamToConfiguredFolder(context, input, safeName, effectiveMime, customTreeUri)
        }
    }

    fun saveTextToConfiguredFolder(
        context: Context,
        text: String,
        displayName: String,
        mimeType: String,
        customTreeUri: String
    ): SaveResult {
        val safeName = sanitizeDisplayName(displayName)
        val bytes = text.toByteArray(Charsets.UTF_8)
        return ByteArrayInputStream(bytes).use { input ->
            saveStreamToConfiguredFolder(context, input, safeName, mimeType, customTreeUri)
        }
    }

    fun fileExistsInConfiguredFolder(
        context: Context,
        displayName: String,
        customTreeUri: String
    ): Boolean {
        val safeName = sanitizeDisplayName(displayName)
        if (customTreeUri.isNotBlank() && hasValidTreeAccess(context, customTreeUri)) {
            return findSafChildUri(context, Uri.parse(customTreeUri), safeName) != null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return findMediaStoreDownloadUri(context, safeName) != null
        }
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            SUBFOLDER_NAME
        )
        return File(dir, safeName).exists()
    }

    fun saveTextWithConflictMode(
        context: Context,
        text: String,
        displayName: String,
        mimeType: String,
        customTreeUri: String,
        replaceExisting: Boolean
    ): SaveResult {
        val safeName = sanitizeDisplayName(displayName)
        val effectiveMime = mimeType.ifBlank { "text/plain" }
        val bytes = text.toByteArray(Charsets.UTF_8)

        if (customTreeUri.isNotBlank() && hasValidTreeAccess(context, customTreeUri)) {
            val treeUri = Uri.parse(customTreeUri)
            if (replaceExisting) {
                val existing = findSafChildUri(context, treeUri, safeName)
                if (existing != null) {
                    val wrote = runCatching {
                        context.contentResolver.openOutputStream(existing, "wt")?.use { out ->
                            out.write(bytes)
                            out.flush()
                        } ?: error("Cannot open output stream")
                        true
                    }.getOrDefault(false)
                    if (wrote) {
                        return SaveResult(
                            uri = existing.toString(),
                            filePath = null,
                            savedDisplayName = safeName,
                            usedFallback = false
                        )
                    }
                }
            }
            val finalName = if (replaceExisting) safeName else computeUniqueCopyName(context, safeName, customTreeUri)
            return ByteArrayInputStream(bytes).use { input ->
                saveStreamToConfiguredFolder(context, input, finalName, effectiveMime, customTreeUri)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (replaceExisting) {
                val existing = findMediaStoreDownloadUri(context, safeName)
                if (existing != null) {
                    val replaced = runCatching {
                        context.contentResolver.openOutputStream(existing, "wt")?.use { out ->
                            out.write(bytes)
                            out.flush()
                        } ?: error("Cannot open output stream")
                        true
                    }.getOrDefault(false)
                    if (replaced) {
                        return SaveResult(
                            uri = existing.toString(),
                            filePath = null,
                            savedDisplayName = safeName,
                            usedFallback = customTreeUri.isNotBlank(),
                            warningMessage = if (customTreeUri.isNotBlank()) {
                                "Selected download folder was unavailable. Replaced in $DEFAULT_FOLDER_LABEL instead."
                            } else null
                        )
                    }
                }
            }
            val finalName = if (replaceExisting) safeName else computeUniqueCopyName(context, safeName, "")
            return ByteArrayInputStream(bytes).use { input ->
                saveStreamToConfiguredFolder(context, input, finalName, effectiveMime, customTreeUri)
            }
        }

        val targetDir = runCatching {
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                SUBFOLDER_NAME
            )
            if (publicDir.exists() || publicDir.mkdirs()) publicDir else null
        }.getOrNull() ?: File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            SUBFOLDER_NAME
        ).apply { mkdirs() }

        val dest = if (replaceExisting) File(targetDir, safeName) else uniqueFile(targetDir, safeName)
        dest.writeBytes(bytes)
        return SaveResult(
            uri = Uri.fromFile(dest).toString(),
            filePath = dest.absolutePath,
            savedDisplayName = dest.name,
            usedFallback = customTreeUri.isNotBlank()
        )
    }

    private fun computeUniqueCopyName(context: Context, displayName: String, customTreeUri: String): String {
        val dot = displayName.lastIndexOf('.')
        val base = if (dot > 0) displayName.substring(0, dot) else displayName
        val ext = if (dot > 0) displayName.substring(dot) else ""
        if (!fileExistsInConfiguredFolder(context, displayName, customTreeUri)) return displayName
        var i = 1
        while (i < 500) {
            val candidate = "$base ($i)$ext"
            if (!fileExistsInConfiguredFolder(context, candidate, customTreeUri)) return candidate
            i++
        }
        return "$base (${System.currentTimeMillis()})$ext"
    }

    private fun findSafChildUri(context: Context, treeUri: Uri, displayName: String): Uri? = runCatching {
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri) ?: return@runCatching null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                if (name.equals(displayName, ignoreCase = true)) {
                    return@runCatching DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                }
            }
            null
        }
    }.getOrNull()

    private fun findMediaStoreDownloadUri(context: Context, displayName: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER_NAME/"
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME),
                "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?",
                arrayOf(displayName, relPath),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                } else null
            }
        }.getOrNull()
    }

    fun saveStreamToConfiguredFolder(
        context: Context,
        input: InputStream,
        displayName: String,
        mimeType: String,
        customTreeUri: String
    ): SaveResult {
        val safeName = sanitizeDisplayName(displayName)
        val effectiveMime = mimeType.ifBlank { "application/octet-stream" }
        var usedFallback = false
        var warning: String? = null

        if (customTreeUri.isNotBlank()) {
            val valid = hasValidTreeAccess(context, customTreeUri)
            if (valid) {
                val safResult = runCatching {
                    writeToSafTree(context, Uri.parse(customTreeUri), safeName, effectiveMime, input)
                }.getOrNull()
                if (safResult != null) {
                    return SaveResult(
                        uri = safResult.first.toString(),
                        filePath = null,
                        savedDisplayName = safResult.second,
                        usedFallback = false,
                        warningMessage = null
                    )
                } else {
                    usedFallback = true
                    warning = "Selected download folder could not be written. Saved to $DEFAULT_FOLDER_LABEL instead."
                }
            } else {
                usedFallback = true
                warning = "Selected download folder was deleted or access was lost. Saved to $DEFAULT_FOLDER_LABEL instead."
            }
        }

        val fallback = writeToDefaultDownloads(context, safeName, effectiveMime, input)
        return fallback.copy(
            usedFallback = usedFallback,
            warningMessage = warning ?: fallback.warningMessage
        )
    }

    private fun writeToSafTree(
        context: Context,
        treeUri: Uri,
        displayName: String,
        mimeType: String,
        input: InputStream
    ): Pair<Uri, String>? {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri) ?: return null
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val created = DocumentsContract.createDocument(resolver, parentDocUri, mimeType, displayName)
            ?: return null
        val output = resolver.openOutputStream(created, "w") ?: run {
            runCatching { DocumentsContract.deleteDocument(resolver, created) }
            return null
        }
        output.use { out ->
            input.copyTo(out, bufferSize = 32 * 1024)
            out.flush()
        }
        val actualName = runCatching {
            resolver.query(created, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: displayName
        return created to actualName
    }

    private fun writeToDefaultDownloads(
        context: Context,
        displayName: String,
        mimeType: String,
        input: InputStream
    ): SaveResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val savedMediaStore = runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER_NAME")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                val out = resolver.openOutputStream(uri) ?: run {
                    runCatching { resolver.delete(uri, null, null) }
                    return@runCatching null
                }
                out.use { stream ->
                    input.copyTo(stream, bufferSize = 32 * 1024)
                    stream.flush()
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                val actualName = runCatching {
                    resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: displayName
                SaveResult(
                    uri = uri.toString(),
                    filePath = null,
                    savedDisplayName = actualName,
                    usedFallback = false
                )
            }.getOrNull()
            if (savedMediaStore != null) return savedMediaStore
        }

        // Legacy or fallback destination
        val targetDir = runCatching {
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                SUBFOLDER_NAME
            )
            if (publicDir.exists() || publicDir.mkdirs()) publicDir else null
        }.getOrNull() ?: File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            SUBFOLDER_NAME
        ).apply { mkdirs() }

        val dest = uniqueFile(targetDir, displayName)
        dest.outputStream().use { out ->
            input.copyTo(out, bufferSize = 32 * 1024)
            out.flush()
        }
        return SaveResult(
            uri = Uri.fromFile(dest).toString(),
            filePath = dest.absolutePath,
            savedDisplayName = dest.name,
            usedFallback = false
        )
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (candidate.exists() && i < 1000) {
            candidate = File(dir, "$base ($i)$ext")
            i++
        }
        return candidate
    }

    fun sanitizeDisplayName(raw: String): String {
        val cleaned = raw
            .replace("/", "_")
            .replace("\\", "_")
            .replace("\u0000", "")
            .trim()
            .ifBlank { "download_${System.currentTimeMillis()}" }
        return cleaned.take(120)
    }

    fun rememberSavedUri(context: Context, keyPath: String, uri: String?) {
        if (keyPath.isBlank() || uri.isNullOrBlank()) return
        runCatching {
            context.applicationContext.getSharedPreferences(URI_MAP_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(keyPath, uri)
                .apply()
        }
    }

    fun getSavedUri(context: Context, keyPath: String): String? {
        if (keyPath.isBlank()) return null
        return runCatching {
            context.applicationContext.getSharedPreferences(URI_MAP_PREFS, Context.MODE_PRIVATE)
                .getString(keyPath, null)
        }.getOrNull()
    }

    fun describeSaveDestination(customTreeUri: String, customLabel: String, usedFallback: Boolean): String {
        if (usedFallback || customTreeUri.isBlank()) return DEFAULT_FOLDER_LABEL
        return customLabel.ifBlank {
            runCatching { formatTreeUriLabel(Uri.parse(customTreeUri)) }.getOrDefault(DEFAULT_FOLDER_LABEL)
        }
    }
}
