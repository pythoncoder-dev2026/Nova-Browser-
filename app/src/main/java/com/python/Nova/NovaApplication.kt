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
import com.python.Nova.security.CrashReporter
import com.python.Nova.security.CryptoHelper
import com.python.Nova.security.SecurityGuard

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
    lateinit var securityStatus: SecurityGuard.SecurityStatus
        private set

    override fun onCreate() {
        super.onCreate()
        DevLogger.init(this)
        CrashReporter.install(this)
        DevLogger.info("Lifecycle", "Application.onCreate")
        runCatching { CryptoHelper.init(this) }
        securityStatus = runCatching { SecurityGuard.evaluate(this) }
            .getOrDefault(SecurityGuard.SecurityStatus())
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
}
