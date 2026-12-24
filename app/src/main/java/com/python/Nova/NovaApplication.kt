package com.python.Nova

import android.app.Application
import com.python.Nova.data.db.NovaDatabase
import com.python.Nova.data.prefs.NovaPreferences
import com.python.Nova.data.repository.NovaRepository
import com.python.Nova.network.AdBlocker
import com.python.Nova.network.LocalProxyServer
import com.python.Nova.network.ProxyManager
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
    lateinit var proxyManager: ProxyManager
        private set
    lateinit var securityStatus: SecurityGuard.SecurityStatus
        private set

    override fun onCreate() {
        super.onCreate()
        CryptoHelper.init(this)
        securityStatus = SecurityGuard.evaluate(this)
        database = NovaDatabase.getInstance(this)
        preferences = NovaPreferences(this)
        repository = NovaRepository(database, preferences)
        adBlocker = AdBlocker(this)
        proxyManager = ProxyManager(LocalProxyServer(context = this))
    }
}
