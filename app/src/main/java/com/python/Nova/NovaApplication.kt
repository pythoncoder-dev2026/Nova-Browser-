package com.python.Nova

import android.app.Application
import com.python.Nova.data.db.NovaDatabase
import com.python.Nova.data.prefs.NovaPreferences
import com.python.Nova.data.repository.NovaRepository
import com.python.Nova.logging.DevLogger
import com.python.Nova.network.AdBlocker
import com.python.Nova.network.LocalProxyServer
import com.python.Nova.network.ProxyManager
import com.python.Nova.network.TorManager
import com.python.Nova.perf.PerformanceMonitor
import com.python.Nova.security.CrashReporter
import com.python.Nova.security.CryptoHelper
import com.python.Nova.security.SecurityGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

class NovaApplication : Application() {

    lateinit var database: NovaDatabase
        private set
    lateinit var preferences: NovaPreferences
        private set
    lateinit var repository: NovaRepository
        private set
    lateinit var adBlocker: AdBlocker
        private set
    lateinit var localProxyServer: LocalProxyServer
        private set
    lateinit var proxyManager: ProxyManager
        private set
    lateinit var torManager: TorManager
        private set

    private val _securityStatus = MutableStateFlow(SecurityGuard.SecurityStatus())
    val securityStatusFlow: StateFlow<SecurityGuard.SecurityStatus> = _securityStatus.asStateFlow()

    @Volatile
    var securityStatus: SecurityGuard.SecurityStatus = SecurityGuard.SecurityStatus()
        private set

    private val securityEvalStarted = AtomicBoolean(false)
    private val securityEvalFinished = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        PerformanceMonitor.markAppCreate()
        DevLogger.init(this)
        CrashReporter.install(this)
        DevLogger.info("Lifecycle", "Application.onCreate")
        database = NovaDatabase.getInstance(this)
        preferences = NovaPreferences(this)
        repository = NovaRepository(database, preferences)
        adBlocker = AdBlocker(this)
        localProxyServer = LocalProxyServer(context = this)
        LocalProxyServer.registerGlobal(localProxyServer)
        torManager = TorManager(this, localProxyServer)
        localProxyServer.torSocksPortProvider = { torManager.activeSocksPort }
        proxyManager = ProxyManager(localProxyServer)
    }

    /**
     * Runs CryptoHelper feature check and SecurityGuard anti-tamper checks on a background thread
     * after the first frame so cold startup stays fast without weakening any security protection.
     */
    fun triggerDeferredSecurityAndCryptoInit() {
        if (!securityEvalStarted.compareAndSet(false, true)) return
        Thread({
            runCatching { CryptoHelper.init(this) }
            val status = runCatching { SecurityGuard.evaluate(this) }
                .getOrDefault(SecurityGuard.SecurityStatus())
            securityStatus = status
            _securityStatus.value = status
            securityEvalFinished.set(true)
        }, "NovaSecurityInit").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
            start()
        }
    }

    /**
     * Ensures SecurityGuard has completed before sensitive screens (Passwords / Media Vault) open.
     */
    fun ensureSecurityEvaluatedSync(): SecurityGuard.SecurityStatus {
        if (securityEvalFinished.get()) return securityStatus
        triggerDeferredSecurityAndCryptoInit()
        // If called before background eval completes, evaluate directly so security is never bypassed.
        val status = runCatching { SecurityGuard.evaluate(this) }
            .getOrDefault(SecurityGuard.SecurityStatus())
        securityStatus = status
        _securityStatus.value = status
        securityEvalFinished.set(true)
        return status
    }
}
