package com.python.Nova.network

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.TorBridgeMode
import com.python.Nova.model.TorConnectionPhase
import com.python.Nova.model.TorStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.freehaven.tor.control.RawEventListener
import net.freehaven.tor.control.TorControlConnection
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.torproject.jni.GeoipUtils
import org.torproject.jni.TorService
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Manages the bundled Guardian Project Tor daemon (org.torproject.jni.TorService)
 * and its jtorctl control channel.
 *
 * Security invariants:
 * - Never marks Tor CONNECTED (green) unless https://check.torproject.org/api/ip
 *   returns IsTor == true through the local kill-switch proxy.
 * - Redacts URLs, .onion addresses, and IP addresses from all user-visible logs.
 * - Clears activeSocksPort immediately on stop/drop so LocalProxyServer fails closed.
 */
class TorManager(
    private val appContext: Context,
    private val localProxyServer: LocalProxyServer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(TorStatus())
    val status: StateFlow<TorStatus> = _status.asStateFlow()

    @Volatile
    var activeSocksPort: Int = 0
        private set

    @Volatile
    var isTorVerified: Boolean = false
        private set

    @Volatile
    private var desiredRunning: Boolean = false

    @Volatile
    private var torService: TorService? = null

    @Volatile
    private var controlConnection: TorControlConnection? = null

    private var receiverRegistered = false
    private var serviceBound = false
    private var verifyJob: Job? = null
    private var attachJob: Job? = null
    private var listenerAttached = false

    private val logLock = Any()
    private val logBuffer = ArrayDeque<String>(MAX_LOG_LINES + 4)

    private val bootstrapProgressRegex = Regex("PROGRESS=(\\d+)")
    private val bootstrapSummaryRegex = Regex("SUMMARY=\"([^\"]+)\"")
    private val urlRegex = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val onionRegex = Regex("\\b[a-z2-7]{16,56}\\.onion\\b", RegexOption.IGNORE_CASE)
    private val ipv4Regex = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d+)?\\b")
    private val ipv6Regex = Regex("\\[[0-9a-fA-F:]+\\](?::\\d+)?")
    private val bracketHostRegex = Regex("'[^']*(?:\\.[a-z]{2,}|\\.onion)[^']*'", RegexOption.IGNORE_CASE)
    private val isoCountryRegex = Regex("^[a-zA-Z]{2}$")

    private val rawEventListener = RawEventListener { keyword, data ->
        if (keyword.equals("STATUS_CLIENT", ignoreCase = true) && data.contains("BOOTSTRAP")) {
            val pct = bootstrapProgressRegex.find(data)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val summary = bootstrapSummaryRegex.find(data)?.groupValues?.getOrNull(1)
            if (pct != null) {
                val safeSummary = redactLog(summary ?: "Bootstrapping Tor…")
                appendLog("Bootstrap $pct%: $safeSummary")
                if (desiredRunning && !isTorVerified) {
                    updateStatus { cur ->
                        cur.copy(
                            phase = if (pct >= 100) TorConnectionPhase.VERIFYING else TorConnectionPhase.CONNECTING,
                            bootstrapPercent = pct.coerceIn(0, 100),
                            summary = safeSummary,
                            error = null
                        )
                    }
                }
            }
        } else if (keyword.equals("NOTICE", ignoreCase = true) ||
            keyword.equals("WARN", ignoreCase = true) ||
            keyword.equals("ERR", ignoreCase = true)
        ) {
            appendLog("[$keyword] $data")
            if (keyword.equals("ERR", ignoreCase = true) && desiredRunning && !isTorVerified) {
                updateStatus { it.copy(error = redactLog(data)) }
            }
        }
    }

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            when (intent.action) {
                TorService.ACTION_STATUS -> {
                    val state = intent.getStringExtra(TorService.EXTRA_STATUS).orEmpty()
                    handleTorBroadcastStatus(state)
                }
                TorService.ACTION_ERROR -> {
                    val err = intent.getStringExtra(Intent.EXTRA_TEXT)
                        ?: intent.getStringExtra("error")
                        ?: "Tor service reported an error"
                    handleTorError(err)
                }
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? TorService.LocalBinder ?: return
            val ts = binder.service
            torService = ts
            serviceBound = true
            appendLog("Bound to Tor daemon")
            startControlAttachLoop()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            torService = null
            controlConnection = null
            listenerAttached = false
            serviceBound = false
            activeSocksPort = 0
            isTorVerified = false
            if (desiredRunning) {
                val msg = "Tor daemon disconnected unexpectedly. Traffic blocked by kill switch."
                appendLog(msg)
                updateStatus {
                    it.copy(
                        phase = TorConnectionPhase.ERROR,
                        verified = false,
                        socksPort = 0,
                        error = msg,
                        summary = "Disconnected (kill switch active)"
                    )
                }
                notifyForegroundService()
            }
        }
    }

    fun startTor(settings: NovaSettings) {
        desiredRunning = true
        isTorVerified = false
        activeSocksPort = 0
        listenerAttached = false

        // Honest pluggable transport check: do not fake obfs4/Snowflake without IPtProxy.
        if (settings.torBridgeMode.requiresPtBinary) {
            val msg = "${settings.torBridgeMode.label} requires the optional IPtProxy binary (~20 MB), " +
                "which is omitted to keep Nova Browser's APK small. Select None or vanilla Custom bridges."
            appendLog(msg)
            updateStatus {
                TorStatus(
                    phase = TorConnectionPhase.ERROR,
                    bootstrapPercent = 0,
                    summary = "Bridge transport unavailable",
                    verified = false,
                    socksPort = 0,
                    error = msg,
                    logs = snapshotLogs()
                )
            }
            TorForegroundService.startOrUpdate(appContext, "Tor error: ${settings.torBridgeMode.label} unavailable")
            return
        }

        if (settings.torBridgeMode == TorBridgeMode.CUSTOM && sanitizeBridgeLines(settings.torCustomBridges).isEmpty()) {
            val msg = "Custom bridge mode is selected, but no valid bridge lines were entered."
            appendLog(msg)
            updateStatus {
                TorStatus(
                    phase = TorConnectionPhase.ERROR,
                    bootstrapPercent = 0,
                    summary = "Missing bridge lines",
                    verified = false,
                    socksPort = 0,
                    error = msg,
                    logs = snapshotLogs()
                )
            }
            TorForegroundService.startOrUpdate(appContext, "Tor error: missing bridge lines")
            return
        }

        appendLog("Starting built-in Tor…")
        updateStatus {
            TorStatus(
                phase = TorConnectionPhase.CONNECTING,
                bootstrapPercent = 5,
                summary = "Preparing Tor configuration…",
                verified = false,
                socksPort = 0,
                error = null,
                logs = snapshotLogs()
            )
        }
        TorForegroundService.startOrUpdate(appContext, "Starting Tor… (traffic locked)")

        scope.launch {
            val torrcResult = runCatching { writeTorrc(settings) }
            if (torrcResult.isFailure) {
                handleTorError("Failed to write torrc: ${torrcResult.exceptionOrNull()?.message}")
                return@launch
            }
            withContext(Dispatchers.Main) {
                registerReceiverIfNeeded()
                runCatching {
                    val intent = Intent(appContext, TorService::class.java).apply {
                        action = TorService.ACTION_START
                    }
                    appContext.startService(intent)
                    appContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
                }.onFailure { err ->
                    handleTorError("Failed to start TorService: ${err.message}")
                }
            }
        }
    }

    fun stopTor() {
        desiredRunning = false
        verifyJob?.cancel()
        attachJob?.cancel()
        verifyJob = null
        attachJob = null
        activeSocksPort = 0
        isTorVerified = false
        listenerAttached = false

        val conn = controlConnection
        controlConnection = null
        if (conn != null) {
            scope.launch {
                runCatching { conn.removeRawEventListener(rawEventListener) }
                runCatching { conn.shutdownTor("SHUTDOWN") }
            }
        }

        if (serviceBound) {
            runCatching { appContext.unbindService(serviceConnection) }
            serviceBound = false
        }
        torService = null

        runCatching {
            appContext.stopService(Intent(appContext, TorService::class.java))
        }
        unregisterReceiverIfNeeded()
        TorForegroundService.stop(appContext)
        appendLog("Tor stopped")
        updateStatus {
            TorStatus(
                phase = TorConnectionPhase.OFF,
                bootstrapPercent = 0,
                summary = "Off",
                verified = false,
                socksPort = 0,
                exitIp = "",
                exitCountry = "",
                error = null,
                logs = snapshotLogs()
            )
        }
    }

    private fun handleTorBroadcastStatus(state: String) {
        if (!desiredRunning && state != TorService.STATUS_OFF) return
        when (state) {
            TorService.STATUS_STARTING -> {
                appendLog("Tor daemon starting…")
                updateStatus {
                    it.copy(
                        phase = TorConnectionPhase.CONNECTING,
                        summary = "Connecting to Tor network…",
                        bootstrapPercent = it.bootstrapPercent.coerceAtLeast(10),
                        verified = false
                    )
                }
                startControlAttachLoop()
                notifyForegroundService()
            }
            TorService.STATUS_ON -> {
                appendLog("Tor reported ready; reading SOCKS5 port…")
                val port = readSocksPort()
                if (port > 0) {
                    activeSocksPort = port
                    updateStatus {
                        it.copy(
                            phase = TorConnectionPhase.VERIFYING,
                            bootstrapPercent = 100,
                            socksPort = port,
                            summary = "Verifying Tor connection…",
                            verified = false,
                            error = null
                        )
                    }
                    notifyForegroundService()
                    scheduleVerification()
                } else {
                    startControlAttachLoop()
                }
            }
            TorService.STATUS_STOPPING -> {
                activeSocksPort = 0
                isTorVerified = false
                if (desiredRunning) {
                    updateStatus {
                        it.copy(
                            phase = TorConnectionPhase.CONNECTING,
                            verified = false,
                            socksPort = 0,
                            summary = "Restarting Tor…"
                        )
                    }
                }
            }
            TorService.STATUS_OFF -> {
                activeSocksPort = 0
                isTorVerified = false
                if (desiredRunning) {
                    handleTorError("Tor stopped unexpectedly. Kill switch is blocking traffic.")
                }
            }
        }
    }

    private fun handleTorError(rawMessage: String) {
        val safe = redactLog(rawMessage).ifBlank { "Tor connection error" }
        activeSocksPort = 0
        isTorVerified = false
        appendLog("ERROR: $safe")
        updateStatus {
            it.copy(
                phase = TorConnectionPhase.ERROR,
                verified = false,
                socksPort = 0,
                error = safe,
                summary = "Failed (kill switch active)"
            )
        }
        notifyForegroundService()
    }

    private fun startControlAttachLoop() {
        if (attachJob?.isActive == true) return
        attachJob = scope.launch {
            var attempts = 0
            while (isActive && desiredRunning && attempts < 120) {
                attempts++
                val ts = torService
                if (ts != null) {
                    val port = runCatching { ts.socksPort }.getOrDefault(0)
                    if (port in 1..65535 && activeSocksPort != port) {
                        activeSocksPort = port
                        appendLog("Local Tor SOCKS5 bound on 127.0.0.1:$port")
                    }
                    val conn = runCatching { ts.torControlConnection }.getOrNull()
                    if (conn != null && !listenerAttached) {
                        controlConnection = conn
                        runCatching {
                            conn.addRawEventListener(rawEventListener)
                            conn.setEvents(listOf("STATUS_CLIENT", "NOTICE", "WARN", "ERR"))
                            listenerAttached = true
                            appendLog("Attached Tor control channel")
                        }
                    }
                    if (conn != null) {
                        val bootstrapLine = runCatching { conn.getInfo("status/bootstrap-phase") }.getOrNull().orEmpty()
                        val pct = bootstrapProgressRegex.find(bootstrapLine)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        val summary = bootstrapSummaryRegex.find(bootstrapLine)?.groupValues?.getOrNull(1)
                        if (pct != null && !isTorVerified) {
                            updateStatus { cur ->
                                cur.copy(
                                    phase = if (pct >= 100) TorConnectionPhase.VERIFYING else TorConnectionPhase.CONNECTING,
                                    bootstrapPercent = pct.coerceIn(0, 100),
                                    socksPort = activeSocksPort,
                                    summary = redactLog(summary ?: "Bootstrapping Tor…")
                                )
                            }
                            notifyForegroundService()
                        }
                        if (pct == 100 && activeSocksPort in 1..65535) {
                            scheduleVerification()
                            break
                        }
                    }
                }
                delay(750)
            }
        }
    }

    private fun readSocksPort(): Int {
        val ts = torService ?: return 0
        val direct = runCatching { ts.socksPort }.getOrDefault(0)
        if (direct in 1..65535) return direct
        val info = runCatching { ts.getInfo("net/listeners/socks") }.getOrNull().orEmpty()
        return info.substringAfterLast(":").substringBefore("\"").trim().toIntOrNull() ?: 0
    }

    private fun scheduleVerification() {
        if (verifyJob?.isActive == true) return
        verifyJob = scope.launch {
            verifyTorConnectionInternal(isManualCheck = false)
        }
    }

    suspend fun checkTorConnection(): Result<String> = withContext(Dispatchers.IO) {
        updateStatus { it.copy(checkingConnection = true, checkResult = null) }
        val result = verifyTorConnectionInternal(isManualCheck = true)
        updateStatus {
            it.copy(
                checkingConnection = false,
                checkResult = result.fold(
                    onSuccess = { msg -> "OK: $msg" },
                    onFailure = { err -> "ERR: ${redactLog(err.message ?: "Check failed")}" }
                )
            )
        }
        result
    }

    private suspend fun verifyTorConnectionInternal(isManualCheck: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            if (!desiredRunning || activeSocksPort !in 1..65535) {
                isTorVerified = false
                val msg = if (!desiredRunning) "Tor is off" else "Tor SOCKS5 port is not ready yet"
                if (isManualCheck) return@withContext Result.failure(IllegalStateException(msg))
                updateStatus {
                    it.copy(
                        phase = TorConnectionPhase.ERROR,
                        verified = false,
                        error = msg,
                        summary = msg
                    )
                }
                notifyForegroundService()
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val proxyPort = localProxyServer.ensureStarted()
            val client = OkHttpClient.Builder()
                .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort)))
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .build()

            runCatching {
                val req = Request.Builder()
                    .url("https://check.torproject.org/api/ip")
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Tor check returned HTTP ${resp.code}")
                    }
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val isTor = json.optBoolean("IsTor", false)
                    val ip = json.optString("IP", "").trim()
                    if (!isTor) {
                        throw IllegalStateException("Traffic did NOT exit through Tor (IsTor=false)")
                    }
                    isTorVerified = true
                    appendLog("Tor connection verified")
                    updateStatus {
                        it.copy(
                            phase = TorConnectionPhase.CONNECTED,
                            bootstrapPercent = 100,
                            verified = true,
                            socksPort = activeSocksPort,
                            exitIp = ip,
                            summary = "Connected (verified)",
                            error = null
                        )
                    }
                    notifyForegroundService()
                    "Verified Tor connection"
                }
            }.onFailure { err ->
                val safe = redactLog(err.message ?: "Tor verification failed")
                isTorVerified = false
                appendLog("Verification failed: $safe")
                updateStatus {
                    it.copy(
                        phase = TorConnectionPhase.ERROR,
                        verified = false,
                        error = safe,
                        summary = "Verification failed (kill switch active)"
                    )
                }
                notifyForegroundService()
            }
        }

    suspend fun newIdentity(): Result<String> = withContext(Dispatchers.IO) {
        if (!desiredRunning) {
            return@withContext Result.failure(IllegalStateException("Tor is not running"))
        }
        val conn = controlConnection ?: torService?.torControlConnection
            ?: return@withContext Result.failure(IllegalStateException("Tor control channel unavailable"))
        runCatching {
            conn.signal("NEWNYM")
            isTorVerified = false
            appendLog("Requested new Tor identity (NEWNYM)")
            updateStatus {
                it.copy(
                    phase = TorConnectionPhase.VERIFYING,
                    verified = false,
                    summary = "Switching Tor circuit…"
                )
            }
            notifyForegroundService()
            delay(1_200)
            verifyTorConnectionInternal(isManualCheck = false).getOrElse {
                "New circuit requested (re-verifying)"
            }
        }
    }

    fun clearLogs() {
        synchronized(logLock) {
            logBuffer.clear()
        }
        updateStatus { it.copy(logs = emptyList()) }
    }

    private fun writeTorrc(settings: NovaSettings) {
        val torrcFile = TorService.getTorrc(appContext)
        torrcFile.parentFile?.mkdirs()

        val sb = StringBuilder()
        sb.appendLine("SocksPort 127.0.0.1:auto IsolateDestAddr IsolateDestPort")
        sb.appendLine("DNSPort 127.0.0.1:0")
        sb.appendLine("AutomapHostsOnResolve 1")
        sb.appendLine("VirtualAddrNetworkIPv4 10.192.0.0/10")
        sb.appendLine("AvoidDiskWrites 1")
        sb.appendLine("ClientOnly 1")
        sb.appendLine("SafeLogging 1")
        sb.appendLine("HardwareAccel 1")

        // Bundle GeoIP databases for ExitNodes country filtering
        runCatching {
            val geo = GeoipUtils.getGeoIPFile(appContext)
            if (geo.isFile) sb.appendLine("GeoIPFile ${geo.absolutePath}")
            val geo6 = GeoipUtils.getGeoIP6File(appContext)
            if (geo6.isFile) sb.appendLine("GeoIPv6File ${geo6.absolutePath}")
        }

        val cc = settings.torExitCountry.trim().lowercase(Locale.US)
        if (isoCountryRegex.matches(cc)) {
            sb.appendLine("ExitNodes {$cc}")
            sb.appendLine("StrictNodes 1")
        }

        if (settings.torBridgeMode == TorBridgeMode.CUSTOM) {
            val bridges = sanitizeBridgeLines(settings.torCustomBridges)
            if (bridges.isNotEmpty()) {
                sb.appendLine("UseBridges 1")
                bridges.forEach { sb.appendLine("Bridge $it") }
            }
        }

        torrcFile.writeText(sb.toString())
        // Ensure defaults torrc exists
        val defaultsFile: File = TorService.getDefaultsTorrc(appContext)
        if (!defaultsFile.exists()) {
            defaultsFile.parentFile?.mkdirs()
            defaultsFile.writeText("")
        }
        appendLog("Wrote torrc (${if (isoCountryRegex.matches(cc)) "exit=${cc.uppercase(Locale.US)}" else "auto exit"})")
    }

    private fun sanitizeBridgeLines(raw: String): List<String> =
        raw.lineSequence()
            .map { it.trim().removePrefix("Bridge ").removePrefix("bridge ").trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("#") &&
                    !line.contains('\n') &&
                    !line.contains('\r')
            }
            .toList()

    private fun redactLog(raw: String): String {
        var text = raw.replace('\n', ' ').replace('\r', ' ').trim()
        text = urlRegex.replace(text, "[url]")
        text = onionRegex.replace(text, "[onion]")
        text = ipv6Regex.replace(text, "[ip]")
        text = ipv4Regex.replace(text, "[ip]")
        text = bracketHostRegex.replace(text, "'[host]'")
        return if (text.length > 220) text.take(220) + "…" else text
    }

    private fun appendLog(raw: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = "$ts ${redactLog(raw)}"
        val snap = synchronized(logLock) {
            if (logBuffer.size >= MAX_LOG_LINES) logBuffer.removeFirst()
            logBuffer.addLast(line)
            logBuffer.toList()
        }
        _status.value = _status.value.copy(logs = snap)
    }

    private fun snapshotLogs(): List<String> = synchronized(logLock) { logBuffer.toList() }

    private fun updateStatus(transform: (TorStatus) -> TorStatus) {
        _status.value = transform(_status.value)
    }

    private fun notifyForegroundService() {
        if (!desiredRunning) return
        val s = _status.value
        val msg = when (s.phase) {
            TorConnectionPhase.CONNECTED -> if (s.verified) "Tor connected (verified)" else "Verifying Tor…"
            TorConnectionPhase.VERIFYING -> "Verifying Tor connection…"
            TorConnectionPhase.CONNECTING -> "Connecting to Tor (${s.bootstrapPercent}%)…"
            TorConnectionPhase.ERROR -> "Tor error • Kill switch blocking traffic"
            TorConnectionPhase.OFF -> "Tor off"
        }
        TorForegroundService.startOrUpdate(appContext, msg)
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(TorService.ACTION_STATUS)
            addAction(TorService.ACTION_ERROR)
        }
        ContextCompat.registerReceiver(appContext, statusReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    private fun unregisterReceiverIfNeeded() {
        if (!receiverRegistered) return
        runCatching { appContext.unregisterReceiver(statusReceiver) }
        receiverRegistered = false
    }

    companion object {
        private const val MAX_LOG_LINES = 80
    }
}
