package com.python.Nova.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.python.Nova.BuildConfig
import com.python.Nova.network.LocalProxyServer
import com.python.Nova.security.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Verified self-updater from a public GitHub Releases repository configured at build time
 * via GITHUB_RELEASES_REPO ("owner/repo"). Hidden automatically when unset.
 *
 * Security invariants:
 * - Strictly HTTPS only against GitHub release domains (no HTTP redirects allowed)
 * - Before launching Android installer, verifies downloaded APK has:
 *   1) Exact same packageName
 *   2) Exact same signing certificate SHA-256
 *   3) Strictly higher versionCode
 * - Deletes the downloaded APK immediately if any verification check fails.
 */
object UpdateChecker {

    private val REPO_REGEX = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")
    private val ALLOWED_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private val client = OkHttpClient.Builder()
        .proxySelector(LocalProxyServer.okHttpProxySelector)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps) {
                throw SecurityException("Refusing non-HTTPS update request.")
            }
            val host = req.url.host.lowercase()
            if (host !in ALLOWED_HOSTS && !host.endsWith(".githubusercontent.com")) {
                throw SecurityException("Blocked unexpected update host: $host")
            }
            chain.proceed(req)
        }
        .build()

    data class ReleaseInfo(
        val tagName: String,
        val apkName: String,
        val apkDownloadUrl: String,
        val releaseNotes: String,
        val sizeBytes: Long
    )

    val configuredRepo: String
        get() = BuildConfig.GITHUB_RELEASES_REPO.trim().takeIf { REPO_REGEX.matches(it) }.orEmpty()

    val isEnabled: Boolean
        get() = configuredRepo.isNotEmpty()

    suspend fun checkLatestRelease(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = configuredRepo
            require(repo.isNotEmpty()) { "Update repository is not configured." }
            val url = "https://api.github.com/repos/$repo/releases/latest"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NovaBrowser/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Update check failed (HTTP ${resp.code}).")
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name").ifBlank { error("Release tag missing.") }
                val notes = json.optString("body").take(800)
                val assets = json.optJSONArray("assets") ?: error("No release assets found.")
                var apkUrl = ""
                var apkName = ""
                var apkSize = 0L
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    val dlUrl = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && dlUrl.startsWith("https://")) {
                        apkName = name
                        apkUrl = dlUrl
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isEmpty()) error("No APK asset found in latest release $tag.")
                ReleaseInfo(
                    tagName = tag,
                    apkName = apkName,
                    apkDownloadUrl = apkUrl,
                    releaseNotes = notes,
                    sizeBytes = apkSize
                )
            }
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        var apkFile: File? = null
        runCatching {
            require(release.apkDownloadUrl.startsWith("https://")) { "Update URL must use HTTPS." }
            val safeName = release.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "nova_update.apk" }
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Remove older cached APKs
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
            val target = File(updatesDir, safeName)
            apkFile = target

            val req = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "NovaBrowser/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code}).")
                val body = resp.body ?: error("Empty APK download.")
                val total = if (body.contentLength() > 0) body.contentLength() else release.sizeBytes
                var readTotal = 0L
                body.byteStream().use { inp ->
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = inp.read(buf)
                            if (n == -1) break
                            out.write(buf, 0, n)
                            readTotal += n
                            if (total > 0) onProgress(((readTotal * 100L) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }

            verifyDownloadedApk(context, target).getOrThrow()
            target
        }.onFailure {
            runCatching { apkFile?.delete() }
        }
    }

    fun verifyDownloadedApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists() && apkFile.length() > 0L) { "Downloaded APK file is missing or empty." }
        val pm = context.packageManager

        val installedLongCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, 0).longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0).versionCode.toLong()
        }
        val installedHashes = SecurityGuard.getCurrentCertSha256Hex(context)
        require(installedHashes.isNotEmpty()) { "Could not read installed app signing certificate." }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: error("Downloaded file is not a valid Android APK.")

        if (archiveInfo.packageName != context.packageName) {
            error("Update rejected: package name mismatch.")
        }

        val archiveLongCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        if (archiveLongCode <= installedLongCode) {
            error("Already up to date (version code $archiveLongCode is not newer than $installedLongCode).")
        }

        val archiveCertBytes: List<ByteArray> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = archiveInfo.signingInfo ?: error("Update rejected: missing signing information.")
            val signers = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            signers?.map { it.toByteArray() } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.signatures?.map { it.toByteArray() } ?: emptyList()
        }
        require(archiveCertBytes.isNotEmpty()) { "Update rejected: APK is unsigned." }

        val md = MessageDigest.getInstance("SHA-256")
        val archiveHashes = archiveCertBytes.map { cert ->
            md.reset()
            md.digest(cert).joinToString("") { "%02X".format(it) }
        }
        val certMatches = archiveHashes.any { ah ->
            val ab = ah.toByteArray(Charsets.US_ASCII)
            installedHashes.any { ih -> MessageDigest.isEqual(ab, ih.toByteArray(Charsets.US_ASCII)) }
        }
        if (!certMatches) {
            error("Update rejected: signing certificate does not match this installation.")
        }
    }

    fun hasInstallPermission(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(settingsIntent) }
    }

    fun installVerifiedApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (!hasInstallPermission(context)) {
            error("Allow installs from Nova Browser, then tap Update again.")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }
}
