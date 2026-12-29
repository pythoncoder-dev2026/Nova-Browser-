package com.python.Nova.logging

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.webkit.WebViewCompat
import com.python.Nova.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Private, release-safe local file logger for Nova Browser.
 * - Completely independent of android.util.Log (survives R8 log stripping).
 * - Disabled by default; records nothing unless explicitly enabled by the user.
 * - Strictly excludes incognito events, passwords, cookies, tokens, form data,
 *   vault contents, and full URLs (domain name only).
 * - Rotates strictly within 1 MB total (512 KB active + 512 KB archive).
 * - Non-blocking single-thread writer for normal events; synchronous flush for crashes.
 */
object DevLogger {

    enum class LogLevel(val label: String) {
        INFO("INFO"),
        WARN("WARN"),
        ERROR("ERROR"),
        CRASH("CRASH")
    }

    data class LogEntry(
        val timestamp: String,
        val level: LogLevel,
        val tag: String,
        val message: String,
        val rawText: String
    )

    // Salted PBKDF2WithHmacSHA256 verifier (120,000 iterations, 256-bit key).
    // Plain-text password is NEVER stored in source code or resources.
    private const val PASSWORD_SALT_B64 = "mu/Uwh3ZmOdXOPjuOUHXYA=="
    private const val PASSWORD_HASH_B64 = "nllihT3cCdAbx9dzLI0BIfdW9ETnYw89ahOcK4oj4do="
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_BITS = 256

    private const val PREFS_NAME = "nova_dev_logger_prefs"
    private const val KEY_ENABLED = "dev_logs_enabled"
    private const val KEY_FAILED_ATTEMPTS = "dev_logs_failed_attempts"
    private const val KEY_LOCKOUT_UNTIL = "dev_logs_lockout_until_ms"
    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_DURATION_MS = 60_000L

    private const val LOG_DIR_NAME = "dev_logs"
    private const val ACTIVE_LOG_FILE = "nova_dev.log"
    private const val ARCHIVE_LOG_FILE = "nova_dev.log.1"
    private const val MAX_FILE_BYTES = 512L * 1024L // 512 KB active + 512 KB archive = 1 MB max total

    private val URL_REGEX = Regex(
        """(?i)\b(?:https?|ftp|file|content|data|intent|nova|ws|wss)://[^\s'"<>\]\)]+"""
    )
    private val SENSITIVE_KV_REGEX = Regex(
        """(?i)\b(password|passwd|pwd|pass|secret|token|api[_-]?key|authorization|auth|cookie|set-cookie|session[_-]?id|form[_-]?data|csrf|bearer)\s*[:=]\s*[^\s,;&'"\]\)]+"""
    )
    private val EMAIL_REGEX = Regex(
        """[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""
    )
    private val HOST_WITH_PATH_REGEX = Regex(
        """(?i)\bwww\.[a-z0-9.-]+\.[a-z]{2,}(?:/[^\s'"<>\]\)]*)?"""
    )
    private val ENTRY_HEADER_REGEX = Regex(
        """^\[(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})\] \[(INFO|WARN|ERROR|CRASH)\] \[([^\]]+)\] (.*)$"""
    )

    private val enabled = AtomicBoolean(false)
    private val fileLock = Any()
    private val pendingQueue = ConcurrentLinkedQueue<String>()
    private val pendingCount = AtomicInteger(0)
    private val flushScheduled = AtomicBoolean(false)
    @Volatile private var appContext: Context? = null

    private const val BATCH_FLUSH_COUNT = 20
    private const val BATCH_FLUSH_DELAY_MS = 2_000L

    private val writerExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "NovaDevLogWriter").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    private val utcFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
    }

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        // Avoid reading SharedPreferences synchronously on the main thread during cold startup.
        runCatching {
            writerExecutor.execute {
                val isOn = runCatching {
                    ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getBoolean(KEY_ENABLED, false)
                }.getOrDefault(false)
                enabled.set(isOn)
            }
        }
    }

    fun flushNow() {
        val ctx = appContext ?: return
        if (pendingCount.get() <= 0) return
        if (flushScheduled.compareAndSet(false, true)) {
            runCatching {
                writerExecutor.execute {
                    flushScheduled.set(false)
                    flushPendingSync(ctx)
                }
            }.onFailure { flushScheduled.set(false) }
        }
    }

    fun isEnabled(): Boolean = enabled.get()

    fun setEnabled(context: Context, isEnabled: Boolean) {
        val ctx = context.applicationContext
        appContext = ctx
        val prev = enabled.getAndSet(isEnabled)
        runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, isEnabled)
                .apply()
        }
        if (isEnabled && !prev) {
            info("DevLogger", "Developer logging enabled")
        } else if (!isEnabled && prev) {
            flushPendingSync(ctx)
        }
    }

    fun verifyPassword(candidate: String): Boolean {
        if (candidate.isEmpty()) return false
        return runCatching {
            val salt = Base64.decode(PASSWORD_SALT_B64, Base64.NO_WRAP)
            val expected = Base64.decode(PASSWORD_HASH_B64, Base64.NO_WRAP)
            val spec = PBEKeySpec(candidate.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
            val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            spec.clearPassword()
            MessageDigest.isEqual(expected, derived)
        }.getOrDefault(false)
    }

    fun getLockoutRemainingSeconds(context: Context): Int {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
            val remainingMs = until - System.currentTimeMillis()
            if (remainingMs <= 0L) 0 else ((remainingMs + 999L) / 1000L).toInt()
        }.getOrDefault(0)
    }

    /**
     * Records a failed password attempt.
     * Returns Pair(failedAttempts, lockoutRemainingSeconds).
     */
    fun recordFailedAttempt(context: Context): Pair<Int, Int> {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                val until = System.currentTimeMillis() + LOCKOUT_DURATION_MS
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putLong(KEY_LOCKOUT_UNTIL, until)
                    .apply()
                attempts to (LOCKOUT_DURATION_MS / 1000L).toInt()
            } else {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts).apply()
                attempts to 0
            }
        }.getOrDefault(1 to 0)
    }

    fun resetFailedAttempts(context: Context) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .apply()
        }
    }

    fun info(
        tag: String,
        message: String,
        urlForDomainOnly: String? = null,
        isIncognito: Boolean = false
    ) {
        enqueue(LogLevel.INFO, tag, message, urlForDomainOnly, isIncognito, null)
    }

    fun warn(
        tag: String,
        message: String,
        urlForDomainOnly: String? = null,
        isIncognito: Boolean = false,
        throwable: Throwable? = null
    ) {
        enqueue(LogLevel.WARN, tag, message, urlForDomainOnly, isIncognito, throwable)
    }

    fun error(
        tag: String,
        message: String,
        urlForDomainOnly: String? = null,
        isIncognito: Boolean = false,
        throwable: Throwable? = null
    ) {
        enqueue(LogLevel.ERROR, tag, message, urlForDomainOnly, isIncognito, throwable)
    }

    /**
     * Records page load duration and blocked request count (domains only; never incognito).
     */
    fun logPageLoadMetrics(
        pageUrl: String?,
        loadTimeMs: Long,
        blockedCount: Int,
        blockedDomains: Collection<String>,
        isIncognito: Boolean
    ) {
        if (!enabled.get() || isIncognito) return
        val domain = extractDomainOnly(pageUrl) ?: return
        val safeDomains = blockedDomains
            .asSequence()
            .mapNotNull { d -> d.trim().lowercase().takeIf { it.isNotEmpty() && !it.contains("/") } }
            .distinct()
            .take(15)
            .joinToString(",")
        val msg = if (blockedCount > 0 && safeDomains.isNotEmpty()) {
            "domain=$domain loadMs=$loadTimeMs blocked=$blockedCount blockedDomains=[$safeDomains]"
        } else {
            "domain=$domain loadMs=$loadTimeMs blocked=$blockedCount"
        }
        enqueue(LogLevel.INFO, "PageLoad", msg, null, false, null)
    }

    /**
     * Synchronously flushes pending entries and persists a fatal crash report + stack trace.
     */
    fun logCrashSync(sanitizedReport: String, isIncognito: Boolean = false) {
        if (!enabled.get() || isIncognito) return
        val ctx = appContext ?: return
        runCatching {
            flushPendingSync(ctx)
            val line = formatLine(LogLevel.CRASH, "Crash", sanitize(sanitizedReport))
            writeBatchSync(ctx, line)
        }
    }

    private fun enqueue(
        level: LogLevel,
        tag: String,
        message: String,
        urlForDomainOnly: String?,
        isIncognito: Boolean,
        throwable: Throwable?
    ) {
        if (!enabled.get() || isIncognito) return
        val ctx = appContext ?: return
        val domainSuffix = extractDomainOnly(urlForDomainOnly)?.let { " [domain=$it]" }.orEmpty()
        val stackSuffix = throwable?.let { t ->
            val sw = StringWriter()
            PrintWriter(sw).use { pw -> t.printStackTrace(pw) }
            "\n" + sw.toString()
        }.orEmpty()
        val safeMsg = sanitize(message + domainSuffix + stackSuffix)
        val line = formatLine(level, tag.take(32), safeMsg)
        pendingQueue.offer(line)
        val count = pendingCount.incrementAndGet()
        if (count >= BATCH_FLUSH_COUNT) {
            if (flushScheduled.compareAndSet(false, true)) {
                runCatching {
                    writerExecutor.execute {
                        flushScheduled.set(false)
                        flushPendingSync(ctx)
                    }
                }.onFailure { flushScheduled.set(false) }
            }
        } else if (flushScheduled.compareAndSet(false, true)) {
            runCatching {
                writerExecutor.schedule({
                    flushScheduled.set(false)
                    flushPendingSync(ctx)
                }, BATCH_FLUSH_DELAY_MS, TimeUnit.MILLISECONDS)
            }.onFailure { flushScheduled.set(false) }
        }
    }

    private fun flushPendingSync(context: Context) {
        val batch = StringBuilder()
        while (true) {
            val line = pendingQueue.poll() ?: break
            pendingCount.decrementAndGet()
            batch.append(line)
        }
        if (batch.isNotEmpty()) {
            runCatching { writeBatchSync(context, batch.toString()) }
        }
    }

    private fun formatLine(level: LogLevel, tag: String, message: String): String {
        val fmt = utcFormat.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return "[${fmt.format(Date())}] [${level.label}] [$tag] $message\n"
    }

    private fun writeBatchSync(context: Context, text: String) {
        synchronized(fileLock) {
            val dir = File(context.filesDir, LOG_DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val active = File(dir, ACTIVE_LOG_FILE)
            val bytes = text.toByteArray(Charsets.UTF_8)

            // Rotate before exceeding 512 KB active file (512 KB active + 512 KB archive = 1 MB max).
            if (active.exists() && active.length() + bytes.size > MAX_FILE_BYTES) {
                val archive = File(dir, ARCHIVE_LOG_FILE)
                if (archive.exists()) archive.delete()
                if (!active.renameTo(archive)) {
                    active.delete()
                }
            }

            if (bytes.size > MAX_FILE_BYTES) {
                val trimmed = text.take((MAX_FILE_BYTES - 1024).toInt()) + "\n...[truncated]\n"
                active.appendText(trimmed, Charsets.UTF_8)
            } else {
                active.appendText(text, Charsets.UTF_8)
            }
        }
    }

    fun getDeviceHeader(context: Context): String {
        val webViewVersion = runCatching {
            WebViewCompat.getCurrentWebViewPackage(context)?.let { pkg ->
                "${pkg.versionName ?: "unknown"} (${pkg.packageName})"
            } ?: "System WebView (unknown)"
        }.getOrDefault("System WebView (unknown)")

        return buildString {
            appendLine("=== Nova Browser Developer Logs ===")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) [${if (BuildConfig.DEBUG) "debug" else "release"}]")
            appendLine("Package: ${BuildConfig.APPLICATION_ID}")
            appendLine("Android Version: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Phone Model: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("WebView Version: $webViewVersion")
            appendLine("Privacy: Local only, max 1 MB rotating, no passwords/cookies/tokens/full URLs/incognito.")
            appendLine("===================================")
        }.trimEnd()
    }

    fun getTotalLogBytes(context: Context): Long {
        flushPendingSync(context.applicationContext)
        synchronized(fileLock) {
            val dir = File(context.applicationContext.filesDir, LOG_DIR_NAME)
            if (!dir.exists()) return 0L
            val active = File(dir, ACTIVE_LOG_FILE)
            val archive = File(dir, ARCHIVE_LOG_FILE)
            return (if (active.exists()) active.length() else 0L) +
                (if (archive.exists()) archive.length() else 0L)
        }
    }

    fun readEntries(context: Context): List<LogEntry> {
        val raw = readRawText(context)
        if (raw.isBlank()) return emptyList()
        val entries = mutableListOf<LogEntry>()
        val lines = raw.lines()
        var currentTs = ""
        var currentLevel = LogLevel.INFO
        var currentTag = "App"
        val currentBuf = StringBuilder()

        fun flushCurrent() {
            if (currentTs.isNotEmpty() || currentBuf.isNotEmpty()) {
                val msg = currentBuf.toString().trimEnd()
                entries.add(
                    LogEntry(
                        timestamp = currentTs,
                        level = currentLevel,
                        tag = currentTag,
                        message = msg,
                        rawText = if (currentTs.isNotEmpty()) "[$currentTs] [${currentLevel.label}] [$currentTag] $msg" else msg
                    )
                )
                currentBuf.clear()
            }
        }

        for (line in lines) {
            val m = ENTRY_HEADER_REGEX.matchEntire(line)
            if (m != null) {
                flushCurrent()
                currentTs = m.groupValues[1]
                currentLevel = runCatching { LogLevel.valueOf(m.groupValues[2]) }.getOrDefault(LogLevel.INFO)
                currentTag = m.groupValues[3]
                currentBuf.append(m.groupValues[4])
            } else if (currentBuf.isNotEmpty() || currentTs.isNotEmpty()) {
                currentBuf.append('\n').append(line)
            } else if (line.isNotBlank()) {
                currentBuf.append(line)
            }
        }
        flushCurrent()
        return entries.asReversed() // newest first
    }

    fun readRawText(context: Context): String {
        flushPendingSync(context.applicationContext)
        synchronized(fileLock) {
            val dir = File(context.applicationContext.filesDir, LOG_DIR_NAME)
            if (!dir.exists()) return ""
            val archive = File(dir, ARCHIVE_LOG_FILE)
            val active = File(dir, ACTIVE_LOG_FILE)
            return buildString {
                if (archive.exists()) {
                    append(runCatching { archive.readText(Charsets.UTF_8) }.getOrDefault(""))
                }
                if (active.exists()) {
                    append(runCatching { active.readText(Charsets.UTF_8) }.getOrDefault(""))
                }
            }
        }
    }

    fun buildExportText(context: Context, entries: List<LogEntry>? = null): String {
        val header = getDeviceHeader(context)
        val body = if (entries != null) {
            entries.asReversed().joinToString("\n") { it.rawText }
        } else {
            readRawText(context).trimEnd()
        }
        return if (body.isBlank()) "$header\n\n(No logs recorded)" else "$header\n\n$body"
    }

    fun writeShareableLogFile(context: Context, entries: List<LogEntry>? = null): File {
        val shareDir = File(context.applicationContext.cacheDir, "shared_logs").apply { mkdirs() }
        val file = File(shareDir, "nova_dev_logs.txt")
        file.writeText(buildExportText(context, entries), Charsets.UTF_8)
        return file
    }

    fun clearLogs(context: Context) {
        while (pendingQueue.poll() != null) {
            pendingCount.decrementAndGet()
        }
        synchronized(fileLock) {
            val dir = File(context.applicationContext.filesDir, LOG_DIR_NAME)
            if (dir.exists()) {
                runCatching { File(dir, ACTIVE_LOG_FILE).delete() }
                runCatching { File(dir, ARCHIVE_LOG_FILE).delete() }
            }
        }
    }

    fun extractDomainOnly(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val host = Uri.parse(url.trim()).host?.lowercase()?.trimEnd('.')
            host?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun sanitize(input: String): String {
        if (input.isEmpty()) return ""
        return input
            .replace(URL_REGEX) { match ->
                val domain = extractDomainOnly(match.value)
                if (domain != null) "[domain:$domain]" else "[URL_REDACTED]"
            }
            .replace(HOST_WITH_PATH_REGEX) { match ->
                val domain = match.value.substringBefore('/')
                "[domain:$domain]"
            }
            .replace(SENSITIVE_KV_REGEX) { match -> "${match.groupValues[1]}=[REDACTED]" }
            .replace(EMAIL_REGEX, "[EMAIL_REDACTED]")
    }
}
