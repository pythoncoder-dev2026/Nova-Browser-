package com.python.Nova.security

import android.content.Context
import android.os.Build
import com.python.Nova.BuildConfig
import com.python.Nova.logging.DevLogger
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Local-only uncaught exception handler.
 * - Captures crashes on any thread, including crashes right at page load.
 * - Saves a sanitized stack trace to app-private storage (filesDir/last_crash.txt)
 *   and records it in DevLogger when developer logging is enabled.
 * - Scrubs URLs, emails, and password/token/cookie key-value pairs before saving.
 * - Never sends data over the network.
 */
object CrashReporter {

    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val MAX_REPORT_CHARS = 16_000

    private val URL_REGEX = Regex(
        """(?i)\b(?:https?|ftp|file|content|data|intent|nova|ws|wss)://[^\s'"<>\]\)]+"""
    )
    private val SENSITIVE_KV_REGEX = Regex(
        """(?i)\b(password|passwd|pwd|pass|secret|token|api[_-]?key|authorization|auth|cookie|set-cookie|session[_-]?id)\s*[:=]\s*[^\s,;&'"\]\)]+"""
    )
    private val EMAIL_REGEX = Regex(
        """[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""
    )
    private val HOST_WITH_PATH_REGEX = Regex(
        """(?i)\bwww\.[a-z0-9.-]+\.[a-z]{2,}(?:/[^\s'"<>\]\)]*)?"""
    )

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val report = buildSanitizedReport(thread, throwable)
                if (DevLogger.isEnabled()) {
                    saveReport(appContext, report)
                    DevLogger.logCrashSync(report)
                }
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    fun getPendingReport(context: Context): String? {
        return runCatching {
            val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
            if (!file.exists() || file.length() == 0L) return@runCatching null
            file.readText(Charsets.UTF_8).take(MAX_REPORT_CHARS).ifBlank { null }
        }.getOrNull()
    }

    fun clearPendingReport(context: Context) {
        runCatching {
            val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
            if (file.exists()) file.delete()
        }
    }

    private fun saveReport(context: Context, report: String) {
        val dir = context.filesDir ?: return
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, CRASH_FILE_NAME)
        val tmp = File(dir, "$CRASH_FILE_NAME.tmp")
        tmp.writeText(report.take(MAX_REPORT_CHARS), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(report.take(MAX_REPORT_CHARS), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun buildSanitizedReport(thread: Thread, throwable: Throwable): String {
        val sw = StringWriter()
        PrintWriter(sw).use { pw -> throwable.printStackTrace(pw) }
        val sanitizedStack = sanitizeText(sw.toString())

        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val timestamp = formatter.format(Date())
        val exceptionName = throwable.javaClass.name
        val message = sanitizeText(throwable.message.orEmpty()).ifBlank { "(no message)" }

        return buildString {
            appendLine("Nova Browser Crash Report (local only)")
            appendLine("Time: $timestamp")
            appendLine("App: ${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Build: ${if (BuildConfig.DEBUG) "debug" else "release"}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Thread: ${thread.name}")
            appendLine("Exception: $exceptionName")
            appendLine("Message: $message")
            appendLine()
            appendLine("Stack Trace:")
            append(sanitizedStack)
        }.take(MAX_REPORT_CHARS)
    }

    fun sanitizeText(input: String): String {
        if (input.isEmpty()) return ""
        return input
            .replace(URL_REGEX, "[URL_REDACTED]")
            .replace(HOST_WITH_PATH_REGEX, "[URL_REDACTED]")
            .replace(SENSITIVE_KV_REGEX) { match -> "${match.groupValues[1]}=[REDACTED]" }
            .replace(EMAIL_REGEX, "[EMAIL_REDACTED]")
    }
}
