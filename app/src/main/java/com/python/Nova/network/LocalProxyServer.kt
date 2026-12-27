package com.python.Nova.network

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import android.system.OsConstants
import com.python.Nova.logging.DevLogger
import com.python.Nova.model.DnsMode
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.ProxyProtocol
import com.python.Nova.model.ProxyStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.URI
import java.net.URL
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocketFactory

/**
 * In-app loopback HTTP/HTTPS-CONNECT proxy bound strictly to 127.0.0.1.
 * Supports:
 *  - Private DNS (DoH) resolution before opening upstream socket
 *  - Upstream HTTP, HTTPS, and SOCKS5 proxies with optional username/password
 *
 * STRICT FAIL-CLOSED: When DoH or an upstream proxy is configured and fails,
 * this server NEVER falls back to a direct connection or system DNS.
 */
class LocalProxyServer(
    private val dohResolver: DohResolver = DohResolver(),
    private val context: Context? = null
) {

    private var serverSocket: ServerSocket? = null
    private val running = AtomicBoolean(false)
    private val executor = Executors.newCachedThreadPool()

    @Volatile
    private var config: NovaSettings = NovaSettings()
    @Volatile
    private var lastDnsKey: String = ""
    @Volatile
    var torSocksPortProvider: () -> Int = { 0 }

    private val _status = MutableStateFlow(ProxyStatus())
    val status: StateFlow<ProxyStatus> = _status.asStateFlow()

    val listenPort: Int
        get() = serverSocket?.localPort ?: 0

    fun shouldBeActive(settings: NovaSettings): Boolean =
        settings.torEnabled || settings.proxyProtocol != ProxyProtocol.OFF || settings.dnsMode != DnsMode.OFF

    fun isActiveConfig(): Boolean = shouldBeActive(config)

    fun isTorEnabled(): Boolean = config.torEnabled

    fun updateConfig(settings: NovaSettings) {
        val nextDnsKey = "${settings.dnsMode}|${settings.customDohUrl}"
        if (nextDnsKey != lastDnsKey) {
            lastDnsKey = nextDnsKey
            runCatching { dohResolver.clearCache() }
        }
        config = settings
        if (shouldBeActive(settings)) {
            val started = runCatching { ensureStarted() }
            if (started.isSuccess) {
                _status.value = ProxyStatus(
                    active = running.get(),
                    listenPort = listenPort,
                    modeLabel = buildModeLabel(settings),
                    lastError = null,
                    failClosed = true
                )
            } else {
                val err = started.exceptionOrNull()?.message ?: "Failed to bind loopback proxy"
                stop()
                _status.value = ProxyStatus(
                    active = false,
                    listenPort = 0,
                    modeLabel = buildModeLabel(settings),
                    lastError = err,
                    failClosed = true
                )
                throw IllegalStateException(err)
            }
        } else {
            stop()
            _status.value = ProxyStatus(
                active = false,
                listenPort = 0,
                modeLabel = "Direct",
                lastError = null,
                failClosed = false
            )
        }
    }

    private fun buildModeLabel(s: NovaSettings): String {
        if (s.torEnabled) {
            return "Tor SOCKS5 (kill switch)"
        }
        val parts = mutableListOf<String>()
        if (s.proxyProtocol != ProxyProtocol.OFF) {
            parts.add("${s.proxyProtocol.label} (${s.proxyHost}:${s.proxyPort})")
        }
        if (s.dnsMode == DnsMode.AUTOMATIC) {
            parts.add("DoH Auto")
        } else if (s.dnsMode == DnsMode.CUSTOM) {
            parts.add("DoH Custom")
        }
        return if (parts.isEmpty()) "Direct" else parts.joinToString(" + ")
    }

    @Synchronized
    fun ensureStarted(): Int {
        if (running.get() && serverSocket != null && !serverSocket!!.isClosed) {
            return serverSocket!!.localPort
        }
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 256)
        }
        serverSocket = socket
        running.set(true)
        executor.submit { acceptLoop(socket) }
        return socket.localPort
    }

    @Synchronized
    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun acceptLoop(server: ServerSocket) {
        while (running.get() && !server.isClosed) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            runCatching {
                executor.submit {
                    runCatching { handleClient(client) }
                        .onFailure { runCatching { client.close() } }
                }
            }.onFailure {
                runCatching { client.close() }
            }
        }
    }

    private fun isCallerAuthorized(clientSock: Socket): Boolean {
        val remoteAddr = clientSock.inetAddress ?: return false
        if (!remoteAddr.isLoopbackAddress) return false
        val ctx = context
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ctx != null) {
            val uid = runCatching {
                val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@runCatching -1
                val local = InetSocketAddress(clientSock.localAddress, clientSock.localPort)
                val remote = InetSocketAddress(remoteAddr, clientSock.port)
                cm.getConnectionOwnerUid(OsConstants.IPPROTO_TCP, remote, local)
            }.getOrDefault(-1)
            if (uid != -1 && uid != Process.INVALID_UID && uid != Process.myUid()) {
                return false
            }
        }
        return true
    }

    private fun handleClient(client: Socket) {
        client.use { clientSock ->
            if (!isCallerAuthorized(clientSock)) {
                runCatching {
                    val out = BufferedOutputStream(clientSock.getOutputStream())
                    sendError(out, 403, "Forbidden", "Access restricted to Nova Browser.")
                }
                return
            }
            clientSock.soTimeout = 60_000
            runCatching { clientSock.tcpNoDelay = true }
            val input = BufferedInputStream(clientSock.getInputStream(), 32 * 1024)
            val output = BufferedOutputStream(clientSock.getOutputStream(), 32 * 1024)
            val headerBytes = readHeaders(input) ?: return
            val headerText = String(headerBytes, Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull()?.trim() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 3) return
            val method = parts[0].uppercase()
            val target = parts[1]
            val version = parts[2]
            val currentCfg = config

            if (method == "CONNECT") {
                val hostPort = parseHostPort(target, 443) ?: run {
                    sendError(output, 400, "Bad Request", "Invalid CONNECT host.")
                    return
                }
                val upstream = runCatching { openTunnel(hostPort.first, hostPort.second, currentCfg) }.getOrElse { err ->
                    reportError(err.message ?: "Proxy tunnel error")
                    sendError(output, 502, "Bad Gateway", "Fail-closed: ${err.message}")
                    return
                }
                upstream.use { upSock ->
                    output.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                    output.flush()
                    clearErrorIfNeeded()
                    relayBidirectional(clientSock, input, output, upSock)
                }
            } else {
                // Plain HTTP request forwarding
                val uri = runCatching { URI(target) }.getOrNull()
                val host = uri?.host ?: lines.firstOrNull { it.startsWith("Host:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim()?.substringBefore(":")
                if (host.isNullOrBlank()) {
                    sendError(output, 400, "Bad Request", "Missing Host header.")
                    return
                }
                val port = if (uri != null && uri.port > 0) uri.port else 80
                val upstream = runCatching {
                    when {
                        currentCfg.torEnabled -> openTorSocks5Socket(host, port)
                        currentCfg.proxyProtocol == ProxyProtocol.HTTP || currentCfg.proxyProtocol == ProxyProtocol.HTTPS ->
                            openHttpProxySocket(currentCfg)
                        currentCfg.proxyProtocol == ProxyProtocol.SOCKS5 -> openSocks5Socket(host, port, currentCfg)
                        else -> openDohDirectSocket(host, port, currentCfg)
                    }
                }.getOrElse { err ->
                    reportError(err.message ?: "Upstream HTTP error")
                    sendError(output, 502, "Bad Gateway", "Fail-closed: ${err.message}")
                    return
                }
                upstream.use { upSock ->
                    val upOut = BufferedOutputStream(upSock.getOutputStream())
                    if (!currentCfg.torEnabled &&
                        (currentCfg.proxyProtocol == ProxyProtocol.HTTP || currentCfg.proxyProtocol == ProxyProtocol.HTTPS)
                    ) {
                        val rebuilt = buildHttpProxyRequest(method, target, version, lines.drop(1), currentCfg)
                        upOut.write(rebuilt)
                    } else {
                        val path = buildOriginPath(uri, target)
                        val rebuilt = buildOriginRequest(method, path, version, lines.drop(1))
                        upOut.write(rebuilt)
                    }
                    upOut.flush()
                    clearErrorIfNeeded()
                    relayBidirectional(clientSock, input, output, upSock)
                }
            }
        }
    }

    private fun openTunnel(host: String, port: Int, cfg: NovaSettings): Socket {
        if (cfg.torEnabled) {
            return openTorSocks5Socket(host, port)
        }
        return when (cfg.proxyProtocol) {
            ProxyProtocol.SOCKS5 -> openSocks5Socket(host, port, cfg)
            ProxyProtocol.HTTP, ProxyProtocol.HTTPS -> {
                val upSock = openHttpProxySocket(cfg)
                val upOut = BufferedOutputStream(upSock.getOutputStream())
                val upIn = BufferedInputStream(upSock.getInputStream())
                val sb = StringBuilder()
                sb.append("CONNECT $host:$port HTTP/1.1\r\n")
                sb.append("Host: $host:$port\r\n")
                val authHeader = basicProxyAuth(cfg)
                if (authHeader != null) sb.append("Proxy-Authorization: $authHeader\r\n")
                sb.append("Proxy-Connection: Keep-Alive\r\n\r\n")
                upOut.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                upOut.flush()
                val respHeader = readHeaders(upIn) ?: run {
                    upSock.close()
                    throw IllegalStateException("Upstream proxy closed connection")
                }
                val statusLine = String(respHeader, Charsets.ISO_8859_1).lineSequence().firstOrNull().orEmpty()
                if (!statusLine.contains(" 200")) {
                    upSock.close()
                    throw IllegalStateException("Upstream proxy rejected CONNECT: $statusLine")
                }
                upSock
            }
            ProxyProtocol.OFF -> openDohDirectSocket(host, port, cfg)
        }
    }

    private fun openDohDirectSocket(host: String, port: Int, cfg: NovaSettings): Socket {
        val targetAddr = when (cfg.dnsMode) {
            DnsMode.AUTOMATIC -> dohResolver.resolve(host, DnsMode.AUTOMATIC.defaultUrl)
            DnsMode.CUSTOM -> {
                require(cfg.customDohUrl.isNotBlank()) { "Custom DoH URL is empty" }
                dohResolver.resolve(host, cfg.customDohUrl.trim())
            }
            DnsMode.OFF -> InetAddress.getByName(host)
        }
        val socket = Socket()
        runCatching { socket.tcpNoDelay = true }
        socket.connect(InetSocketAddress(targetAddr, port), 10_000)
        socket.soTimeout = 60_000
        return socket
    }

    private fun openHttpProxySocket(cfg: NovaSettings): Socket {
        require(cfg.proxyHost.isNotBlank()) { "Proxy host is empty" }
        require(cfg.proxyPort in 1..65535) { "Invalid proxy port" }
        val proxyAddr = resolveProxyHost(cfg)
        val raw = Socket()
        runCatching { raw.tcpNoDelay = true }
        raw.connect(InetSocketAddress(proxyAddr, cfg.proxyPort), 10_000)
        raw.soTimeout = 60_000
        return if (cfg.proxyProtocol == ProxyProtocol.HTTPS) {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val sslSock = sslFactory.createSocket(raw, cfg.proxyHost.trim(), cfg.proxyPort, true)
            sslSock.soTimeout = 60_000
            sslSock
        } else {
            raw
        }
    }

    private fun openTorSocks5Socket(targetHost: String, targetPort: Int): Socket {
        val socksPort = torSocksPortProvider()
        if (socksPort !in 1..65535) {
            throw IllegalStateException("Tor kill switch active: Tor is not connected yet.")
        }
        val socket = Socket()
        runCatching { socket.tcpNoDelay = true }
        socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), socksPort), 15_000)
        socket.soTimeout = 60_000
        val out = socket.getOutputStream()
        val inp = socket.getInputStream()

        // No-auth SOCKS5 handshake
        out.write(byteArrayOf(0x05, 0x01, 0x00))
        out.flush()
        val ver = inp.read()
        val method = inp.read()
        if (ver != 0x05 || method != 0x00) {
            socket.close()
            throw IllegalStateException("Tor SOCKS5 greeting rejected")
        }

        // CONNECT with ATYP=0x03 so DNS (including .onion) always resolves inside Tor
        val cleanHost = targetHost.trim().removeSurrounding("[", "]")
        val hostBytes = cleanHost.toByteArray(Charsets.US_ASCII)
        if (hostBytes.isEmpty() || hostBytes.size > 255) {
            socket.close()
            throw IllegalStateException("Invalid target host for Tor SOCKS5")
        }
        val req = ByteArrayOutputStream()
        req.write(0x05)
        req.write(0x01) // CONNECT
        req.write(0x00) // RSV
        req.write(0x03) // DOMAINNAME
        req.write(hostBytes.size)
        req.write(hostBytes)
        req.write((targetPort ushr 8) and 0xFF)
        req.write(targetPort and 0xFF)
        out.write(req.toByteArray())
        out.flush()

        val respVer = inp.read()
        val rep = inp.read()
        inp.read() // RSV
        val atyp = inp.read()
        if (respVer != 0x05 || rep != 0x00) {
            socket.close()
            throw IllegalStateException("Tor SOCKS5 CONNECT failed (code $rep)")
        }
        when (atyp) {
            0x01 -> inp.skipBytesExact(4 + 2)
            0x04 -> inp.skipBytesExact(16 + 2)
            0x03 -> {
                val len = inp.read().coerceAtLeast(0)
                inp.skipBytesExact(len + 2)
            }
            else -> {
                socket.close()
                throw IllegalStateException("Tor SOCKS5 invalid address type $atyp")
            }
        }
        return socket
    }

    private fun openSocks5Socket(targetHost: String, targetPort: Int, cfg: NovaSettings): Socket {
        require(cfg.proxyHost.isNotBlank()) { "SOCKS5 host is empty" }
        require(cfg.proxyPort in 1..65535) { "Invalid SOCKS5 port" }
        val proxyAddr = resolveProxyHost(cfg)
        val socket = Socket()
        runCatching { socket.tcpNoDelay = true }
        socket.connect(InetSocketAddress(proxyAddr, cfg.proxyPort), 10_000)
        socket.soTimeout = 60_000
        val out = socket.getOutputStream()
        val inp = socket.getInputStream()

        val hasAuth = cfg.proxyUsername.isNotEmpty()
        if (hasAuth) {
            out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            out.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        out.flush()

        val ver = inp.read()
        val method = inp.read()
        if (ver != 0x05 || method == 0xFF || method == -1) {
            socket.close()
            throw IllegalStateException("SOCKS5 greeting rejected")
        }
        if (method == 0x02) {
            val u = cfg.proxyUsername.toByteArray(Charsets.UTF_8)
            val p = cfg.proxyPassword.toByteArray(Charsets.UTF_8)
            val authReq = ByteArrayOutputStream()
            authReq.write(0x01)
            authReq.write(u.size)
            authReq.write(u)
            authReq.write(p.size)
            authReq.write(p)
            out.write(authReq.toByteArray())
            out.flush()
            val authVer = inp.read()
            val authStatus = inp.read()
            if (authVer != 0x01 || authStatus != 0x00) {
                socket.close()
                throw IllegalStateException("SOCKS5 authentication failed")
            }
        }

        // CONNECT with ATYP=0x03 (domain name resolved remotely by SOCKS5 server)
        val hostBytes = targetHost.toByteArray(Charsets.US_ASCII)
        val req = ByteArrayOutputStream()
        req.write(0x05)
        req.write(0x01) // CONNECT
        req.write(0x00) // RSV
        req.write(0x03) // DOMAINNAME
        req.write(hostBytes.size)
        req.write(hostBytes)
        req.write((targetPort ushr 8) and 0xFF)
        req.write(targetPort and 0xFF)
        out.write(req.toByteArray())
        out.flush()

        val respVer = inp.read()
        val rep = inp.read()
        inp.read() // RSV
        val atyp = inp.read()
        if (respVer != 0x05 || rep != 0x00) {
            socket.close()
            throw IllegalStateException("SOCKS5 CONNECT failed (code $rep)")
        }
        // Consume bound address & port
        when (atyp) {
            0x01 -> inp.skipBytesExact(4 + 2)
            0x04 -> inp.skipBytesExact(16 + 2)
            0x03 -> {
                val len = inp.read().coerceAtLeast(0)
                inp.skipBytesExact(len + 2)
            }
            else -> {
                socket.close()
                throw IllegalStateException("SOCKS5 invalid address type $atyp")
            }
        }
        return socket
    }

    private fun resolveProxyHost(cfg: NovaSettings): InetAddress {
        val host = cfg.proxyHost.trim()
        return when (cfg.dnsMode) {
            DnsMode.AUTOMATIC -> dohResolver.resolve(host, DnsMode.AUTOMATIC.defaultUrl)
            DnsMode.CUSTOM -> dohResolver.resolve(host, cfg.customDohUrl.trim())
            DnsMode.OFF -> InetAddress.getByName(host)
        }
    }

    suspend fun testProxyConnection(cfg: NovaSettings): Result<String> = withContext(Dispatchers.IO) {
        if (cfg.proxyProtocol == ProxyProtocol.OFF) {
            return@withContext Result.failure(IllegalStateException("Proxy is off"))
        }
        runCatching {
            val start = System.currentTimeMillis()
            openTunnel("example.com", 443, cfg).use { sock ->
                val elapsed = System.currentTimeMillis() - start
                if (!sock.isConnected) throw IllegalStateException("Socket did not connect")
                clearErrorIfNeeded()
                "Connected via ${cfg.proxyProtocol.label} (${elapsed}ms)"
            }
        }.onFailure { err ->
            reportError(err.message ?: "Proxy connection failed")
        }
    }

    suspend fun testDohConnection(dohUrl: String): Result<String> = dohResolver.testDohConnection(dohUrl)

    private fun basicProxyAuth(cfg: NovaSettings): String? {
        if (cfg.proxyUsername.isEmpty()) return null
        val creds = "${cfg.proxyUsername}:${cfg.proxyPassword}".toByteArray(Charsets.UTF_8)
        return "Basic " + Base64.getEncoder().encodeToString(creds)
    }

    private fun buildHttpProxyRequest(
        method: String,
        target: String,
        version: String,
        headers: List<String>,
        cfg: NovaSettings
    ): ByteArray {
        val sb = StringBuilder()
        sb.append("$method $target $version\r\n")
        headers.filter {
            it.isNotBlank() &&
                !it.startsWith("Proxy-Authorization:", ignoreCase = true) &&
                !it.startsWith("Proxy-Connection:", ignoreCase = true)
        }.forEach { sb.append("$it\r\n") }
        basicProxyAuth(cfg)?.let { sb.append("Proxy-Authorization: $it\r\n") }
        sb.append("Connection: close\r\n\r\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun buildOriginPath(uri: URI?, raw: String): String {
        if (uri == null) return raw
        val path = uri.rawPath.orEmpty().ifEmpty { "/" }
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        return "$path$query"
    }

    private fun buildOriginRequest(method: String, path: String, version: String, headers: List<String>): ByteArray {
        val sb = StringBuilder()
        sb.append("$method $path $version\r\n")
        headers.filter {
            it.isNotBlank() && !it.startsWith("Proxy-Connection:", ignoreCase = true)
        }.forEach { sb.append("$it\r\n") }
        sb.append("Connection: close\r\n\r\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun relayBidirectional(
        clientSock: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        upSock: Socket
    ) {
        val upIn = upSock.getInputStream()
        val upOut = upSock.getOutputStream()
        val f1 = executor.submit {
            runCatching { copyStream(clientIn, upOut) }
            runCatching { upSock.shutdownOutput() }
        }
        runCatching { copyStream(upIn, clientOut) }
        runCatching { clientSock.shutdownOutput() }
        runCatching { f1.get() }
    }

    private fun copyStream(inp: InputStream, out: OutputStream) {
        val buf = ByteArray(32 * 1024)
        while (true) {
            val n = inp.read(buf)
            if (n == -1) break
            out.write(buf, 0, n)
            if (inp.available() == 0) {
                out.flush()
            }
        }
        out.flush()
    }

    private fun readHeaders(inp: InputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        var state = 0
        while (baos.size() < 65_536) {
            val b = inp.read()
            if (b == -1) return null
            baos.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (state == 4) return baos.toByteArray()
        }
        return null
    }

    private fun parseHostPort(target: String, defaultPort: Int): Pair<String, Int>? {
        val clean = target.trim()
        return if (clean.startsWith("[")) {
            val end = clean.indexOf(']')
            if (end == -1) return null
            val host = clean.substring(1, end)
            val port = clean.substring(end + 1).removePrefix(":").toIntOrNull() ?: defaultPort
            host to port
        } else {
            val idx = clean.lastIndexOf(':')
            if (idx == -1) clean to defaultPort
            else clean.substring(0, idx) to (clean.substring(idx + 1).toIntOrNull() ?: defaultPort)
        }
    }

    private fun sendError(out: OutputStream, code: Int, reason: String, message: String) {
        val body = message.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        runCatching {
            out.write(headers.toByteArray(Charsets.ISO_8859_1))
            out.write(body)
            out.flush()
        }
    }

    private fun reportError(msg: String) {
        DevLogger.error("ProxyDNS", msg)
        _status.value = _status.value.copy(lastError = msg)
    }

    private fun clearErrorIfNeeded() {
        if (_status.value.lastError != null) {
            _status.value = _status.value.copy(lastError = null)
        }
    }

    private fun InputStream.skipBytesExact(count: Int) {
        var remaining = count
        while (remaining > 0) {
            val b = read()
            if (b == -1) break
            remaining--
        }
    }

    companion object {
        @Volatile
        private var activeInstance: LocalProxyServer? = null

        fun registerGlobal(instance: LocalProxyServer) {
            activeInstance = instance
        }

        fun currentProxyOrNull(): Proxy? {
            val inst = activeInstance ?: return null
            if (!inst.isActiveConfig()) return null
            val port = runCatching { inst.ensureStarted() }.getOrDefault(0)
            return if (port in 1..65535) {
                Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port))
            } else {
                // Fail closed: return unreachable loopback proxy instead of direct!
                Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 1))
            }
        }

        fun isTorActive(): Boolean = activeInstance?.isTorEnabled() == true

        fun openConnection(url: URL): HttpURLConnection {
            val proxy = currentProxyOrNull()
            return if (proxy != null) {
                url.openConnection(proxy) as HttpURLConnection
            } else {
                url.openConnection() as HttpURLConnection
            }
        }

        val okHttpProxySelector: ProxySelector = object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val host = uri?.host.orEmpty()
                if (host == "127.0.0.1" || host == "localhost" || host == "::1") {
                    return listOf(Proxy.NO_PROXY)
                }
                val proxy = currentProxyOrNull()
                return listOf(proxy ?: Proxy.NO_PROXY)
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) {
                // Never fall back to direct on failure.
            }
        }
    }
}
