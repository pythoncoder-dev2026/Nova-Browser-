package com.python.Nova.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.python.Nova.MainActivity
import com.python.Nova.R
import com.python.Nova.logging.DevLogger
import com.python.Nova.model.VpnStatus
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.Interface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.StringReader
import java.util.concurrent.TimeUnit

class NovaVpnService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var backend: GoBackend? = null
    private var tunnel: Tunnel? = null
    private var statsJob: Job? = null

    @Volatile
    private var verifying = false

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        backend = GoBackend(applicationContext)
        tunnel = object : Tunnel {
            override fun getName(): String = "nova_wg0"
            override fun onStateChange(newState: Tunnel.State) {
                if (newState == Tunnel.State.DOWN && !verifying) {
                    _vpnStatus.value = _vpnStatus.value.copy(
                        isRunning = false,
                        isConnecting = false,
                        statusText = if (_vpnStatus.value.error != null) _vpnStatus.value.statusText else "Disconnected"
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val configText = intent.getStringExtra(EXTRA_CONFIG).orEmpty()
                startForeground(NOTIFICATION_ID, buildNotification("Testing WireGuard tunnel…"))
                connectTunnel(configText)
            }
            ACTION_STOP -> disconnectTunnel()
        }
        return START_NOT_STICKY
    }

    private fun verifyTunnelReachability(): Result<String> {
        val urls = listOf(
            "https://clients3.google.com/generate_204",
            "https://1.1.1.1/cdn-cgi/trace"
        )
        var lastErr: Throwable? = null
        for (url in urls) {
            val res = runCatching {
                val start = System.currentTimeMillis()
                val req = Request.Builder().url(url).get().build()
                probeClient.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - start
                    if (resp.code in 200..399) {
                        "Connected • verified (${elapsed}ms)"
                    } else {
                        throw IllegalStateException("Probe HTTP ${resp.code}")
                    }
                }
            }
            if (res.isSuccess) return res
            lastErr = res.exceptionOrNull()
        }
        return Result.failure(lastErr ?: IllegalStateException("Tunnel connectivity check failed"))
    }

    private fun connectTunnel(rawConfig: String) {
        if (rawConfig.isBlank()) {
            _vpnStatus.value = VpnStatus(
                isRunning = false,
                isConnecting = false,
                statusText = "Config missing",
                error = "Import or paste a valid WireGuard configuration first."
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        verifying = true
        _vpnStatus.value = VpnStatus(isRunning = false, isConnecting = true, statusText = "Testing tunnel…", error = null)

        scope.launch {
            runCatching {
                val parsed = Config.parse(BufferedReader(StringReader(rawConfig)))
                // Scope VPN strictly to Nova Browser package (no system-wide routing).
                val scopedInterface = Interface.Builder().apply {
                    parsed.`interface`.addresses.forEach { addAddress(it) }
                    parsed.`interface`.dnsServers.forEach { addDnsServer(it) }
                    parsed.`interface`.dnsSearchDomains.forEach { addDnsSearchDomain(it) }
                    parsed.`interface`.keyPair.let { setKeyPair(it) }
                    parsed.`interface`.listenPort.ifPresent { setListenPort(it) }
                    parsed.`interface`.mtu.ifPresent { setMtu(it) }
                    includeApplication(applicationContext.packageName)
                }.build()

                val scopedConfig = Config.Builder().apply {
                    setInterface(scopedInterface)
                    parsed.peers.forEach { addPeer(it) }
                }.build()

                val endpointLabel = parsed.peers.firstOrNull()?.endpoint?.map { it.toString() }?.orElse("Configured Peer") ?: "Peer"
                backend?.setState(tunnel!!, Tunnel.State.UP, scopedConfig)

                // Wait briefly for WireGuard handshake before probing real connectivity through the tunnel.
                delay(700L)
                val probe = verifyTunnelReachability()
                if (probe.isFailure) {
                    val errMsg = probe.exceptionOrNull()?.message ?: "Handshake or connectivity test failed"
                    throw IllegalStateException(errMsg)
                }

                verifying = false
                DevLogger.info("VPN", "WireGuard tunnel verified and connected")
                _vpnStatus.value = VpnStatus(
                    isRunning = true,
                    isConnecting = false,
                    statusText = probe.getOrDefault("Connected (verified)"),
                    endpoint = endpointLabel,
                    error = null
                )
                updateNotification("Connected • $endpointLabel")
                startStatsLoop(endpointLabel)
            }.onFailure { err ->
                verifying = false
                runCatching { tunnel?.let { backend?.setState(it, Tunnel.State.DOWN, null) } }
                val msg = err.message ?: "Failed to bring up WireGuard tunnel"
                DevLogger.error("VPN", "WireGuard error: $msg", throwable = err)
                _vpnStatus.value = VpnStatus(
                    isRunning = false,
                    isConnecting = false,
                    statusText = "Connection failed",
                    error = msg
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startStatsLoop(endpointLabel: String) {
        statsJob?.cancel()
        statsJob = scope.launch {
            var tick = 0
            var consecutiveFailures = 0
            while (isActive) {
                runCatching {
                    val t = tunnel ?: return@runCatching
                    val stats = backend?.getStatistics(t)
                    if (stats != null) {
                        _vpnStatus.value = _vpnStatus.value.copy(
                            rxBytes = stats.totalRx(),
                            txBytes = stats.totalTx()
                        )
                    }
                    tick++
                    if (tick % 4 == 0) {
                        val probe = verifyTunnelReachability()
                        if (probe.isSuccess) {
                            consecutiveFailures = 0
                            if (!_vpnStatus.value.isRunning || _vpnStatus.value.error != null) {
                                _vpnStatus.value = _vpnStatus.value.copy(
                                    isRunning = true,
                                    isConnecting = false,
                                    statusText = probe.getOrDefault("Connected (verified)"),
                                    error = null
                                )
                                updateNotification("Connected • $endpointLabel")
                            }
                        } else {
                            consecutiveFailures++
                            val errMsg = probe.exceptionOrNull()?.message ?: "Connection dropped"
                            if (consecutiveFailures >= 1) {
                                DevLogger.warn("VPN", "Tunnel health probe failed: $errMsg")
                                _vpnStatus.value = _vpnStatus.value.copy(
                                    isRunning = false,
                                    isConnecting = false,
                                    statusText = "Connection dropped",
                                    error = errMsg
                                )
                                updateNotification("Connection dropped")
                            }
                        }
                    }
                }
                delay(2000L)
            }
        }
    }

    private fun disconnectTunnel() {
        verifying = false
        statsJob?.cancel()
        scope.launch {
            runCatching {
                tunnel?.let { backend?.setState(it, Tunnel.State.DOWN, null) }
            }
            _vpnStatus.value = VpnStatus(
                isRunning = false,
                isConnecting = false,
                statusText = "Disconnected",
                error = null
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        verifying = false
        statsJob?.cancel()
        runCatching { tunnel?.let { backend?.setState(it, Tunnel.State.DOWN, null) } }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Nova VPN",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Status for app-scoped WireGuard VPN tunnel"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nova Browser WireGuard")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val ACTION_START = "com.python.Nova.vpn.START"
        const val ACTION_STOP = "com.python.Nova.vpn.STOP"
        const val EXTRA_CONFIG = "wg_config_text"
        private const val CHANNEL_ID = "nova_vpn_channel"
        private const val NOTIFICATION_ID = 4201

        private val _vpnStatus = MutableStateFlow(VpnStatus())
        val vpnStatus: StateFlow<VpnStatus> = _vpnStatus.asStateFlow()

        fun prepareVpnIntent(context: Context): Intent? = GoBackend.VpnService.prepare(context)

        fun start(context: Context, configText: String) {
            val intent = Intent(context, NovaVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CONFIG, configText)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, NovaVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
