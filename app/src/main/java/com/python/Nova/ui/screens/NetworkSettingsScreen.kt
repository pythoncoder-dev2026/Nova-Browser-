package com.python.Nova.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.browser.UrlUtils
import com.python.Nova.data.db.AdWhitelistEntity
import com.python.Nova.model.BlockerLevel
import com.python.Nova.model.ConnectionHealth
import com.python.Nova.model.DnsMode
import com.python.Nova.model.HealthStatus
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.ProxyProtocol
import com.python.Nova.model.ProxyStatus
import com.python.Nova.model.TorBridgeMode
import com.python.Nova.model.TorConnectionPhase
import com.python.Nova.model.TorStatus
import com.python.Nova.model.VpnStatus
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.NovaDanger
import com.python.Nova.ui.theme.NovaEmerald

@Composable
fun NetworkSettingsScreen(
    settings: NovaSettings,
    currentPageUrl: String,
    bundledHostCount: Int,
    whitelist: List<AdWhitelistEntity>,
    proxyStatus: ProxyStatus,
    vpnStatus: VpnStatus,
    torStatus: TorStatus,
    torProxyOverrideSupported: Boolean,
    dnsHealth: ConnectionHealth,
    proxyHealth: ConnectionHealth,
    proxyTesting: Boolean,
    proxyTestResult: String?,
    onUpdateSettings: ((NovaSettings) -> NovaSettings) -> Unit,
    onToggleTor: (Boolean) -> Unit,
    onSaveTorConfig: (TorBridgeMode, String, String, Boolean) -> Unit,
    onNewTorIdentity: () -> Unit,
    onCheckTorConnection: () -> Unit,
    onClearTorLogs: () -> Unit,
    onAddWhitelist: (String) -> Unit,
    onRemoveWhitelist: (String) -> Unit,
    onSaveAndTestDns: (DnsMode, String) -> Unit,
    onSaveAndTestProxy: (ProxyProtocol, String, Int, String, String) -> Unit,
    onTestProxy: () -> Unit,
    onImportWgConfigFile: () -> Unit,
    onToggleVpn: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val currentHost = UrlUtils.extractHost(currentPageUrl)
    var newWhitelistHost by remember { mutableStateOf("") }
    var customBlockInput by remember(settings.customBlockHosts) { mutableStateOf(settings.customBlockHosts) }
    var customAllowInput by remember(settings.customAllowHosts) { mutableStateOf(settings.customAllowHosts) }
    var dohInput by remember(settings.customDohUrl) { mutableStateOf(settings.customDohUrl) }
    var proxyHostInput by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
    var proxyPortInput by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }
    var proxyUserInput by remember(settings.proxyUsername) { mutableStateOf(settings.proxyUsername) }
    var proxyPassInput by remember(settings.proxyPassword) { mutableStateOf(settings.proxyPassword) }
    var wgConfigInput by remember(settings.vpnConfigText) { mutableStateOf(settings.vpnConfigText) }
    var torBridgeSelection by remember(settings.torBridgeMode) { mutableStateOf(settings.torBridgeMode) }
    var torCustomBridgesInput by remember(settings.torCustomBridges) { mutableStateOf(settings.torCustomBridges) }
    var torExitCountryInput by remember(settings.torExitCountry) { mutableStateOf(settings.torExitCountry) }
    var torAutoConnectInput by remember(settings.torAutoConnect) { mutableStateOf(settings.torAutoConnect) }
    var showTorLogs by remember { mutableStateOf(false) }

    val torHealth = when {
        torStatus.phase == TorConnectionPhase.CONNECTED && torStatus.verified -> ConnectionHealth(
            HealthStatus.CONNECTED,
            buildString {
                append("Connected (verified)")
                if (torStatus.exitIp.isNotBlank()) append(" • Exit ${torStatus.exitIp}")
            }
        )
        torStatus.phase == TorConnectionPhase.ERROR -> ConnectionHealth(
            HealthStatus.FAILED,
            torStatus.error?.ifBlank { "Tor connection failed" } ?: "Tor connection failed"
        )
        torStatus.phase == TorConnectionPhase.CONNECTING || torStatus.phase == TorConnectionPhase.VERIFYING -> ConnectionHealth(
            HealthStatus.TESTING,
            "${torStatus.summary} (${torStatus.bootstrapPercent}%)"
        )
        else -> ConnectionHealth(HealthStatus.OFF, if (settings.torEnabled) "Waiting (kill switch active)" else "Off")
    }

    val vpnHealth = when {
        vpnStatus.isConnecting -> ConnectionHealth(HealthStatus.TESTING, vpnStatus.statusText.ifBlank { "Testing tunnel…" })
        vpnStatus.error != null -> ConnectionHealth(HealthStatus.FAILED, vpnStatus.error)
        vpnStatus.isRunning -> ConnectionHealth(
            HealthStatus.CONNECTED,
            buildString {
                append(vpnStatus.statusText.ifBlank { "Connected" })
                append(" • ↓${UrlUtils.formatBytes(vpnStatus.rxBytes)} ↑${UrlUtils.formatBytes(vpnStatus.txBytes)}")
            }
        )
        else -> ConnectionHealth(HealthStatus.OFF, vpnStatus.statusText.ifBlank { "Disconnected" })
    }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Privacy & Network",
                subtitle = "Tor • Ad Block • DoH • Proxy • WireGuard",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live fail-closed status banner
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Strict fail-closed routing", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Local proxy: ${if (proxyStatus.active) "127.0.0.1:${proxyStatus.listenPort} (${proxyStatus.modeLabel})" else "Off"} • Never falls back to direct when proxy or VPN fails.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            proxyStatus.lastError?.let {
                                Text("Last error: $it", style = MaterialTheme.typography.labelSmall, color = NovaDanger)
                            }
                        }
                    }
                }
            }

            // Built-in Tor (SOCKS5 + remote DNS + hard kill switch)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = if (settings.torEnabled) {
                        BorderStroke(1.dp, if (torStatus.verified && torStatus.phase == TorConnectionPhase.CONNECTED) NovaEmerald else MaterialTheme.colorScheme.primary)
                    } else null
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Built-in Tor", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "SOCKS5 + remote DNS • Supports .onion",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.torEnabled,
                                enabled = torProxyOverrideSupported || settings.torEnabled,
                                onCheckedChange = onToggleTor,
                                modifier = Modifier.testTag("tor_mode_switch")
                            )
                        }

                        if (!torProxyOverrideSupported) {
                            Text(
                                "Tor mode is disabled because this device's System WebView does not support PROXY_OVERRIDE.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaDanger
                            )
                        }

                        ConnectionHealthRow(health = torHealth, testTag = "tor_status_dot")

                        if (torStatus.phase == TorConnectionPhase.CONNECTING || torStatus.phase == TorConnectionPhase.VERIFYING) {
                            LinearProgressIndicator(
                                progress = { (torStatus.bootstrapPercent / 100f).coerceIn(0.05f, 1f) },
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                            )
                        }

                        // Notice: Not Tor Browser
                        SurfaceNoteCard(
                            text = "Notice: Nova Browser with built-in Tor is NOT Tor Browser and does not provide the same anonymity or anti-fingerprinting protection. While Tor is on, WebRTC, location, camera, microphone, third-party cookies, and history saving are disabled, and traffic is blocked (kill switch) if Tor drops."
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onNewTorIdentity,
                                enabled = settings.torEnabled,
                                modifier = Modifier.weight(1f).testTag("tor_new_identity_button")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New identity")
                            }
                            OutlinedButton(
                                onClick = onCheckTorConnection,
                                enabled = settings.torEnabled && !torStatus.checkingConnection,
                                modifier = Modifier.weight(1f).testTag("tor_check_button")
                            ) {
                                if (torStatus.checkingConnection) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Check my Tor")
                                }
                            }
                        }

                        torStatus.checkResult?.let { res ->
                            Text(
                                text = res,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (res.startsWith("OK:")) NovaEmerald else NovaDanger
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text("Bridges", style = MaterialTheme.typography.titleSmall)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TorBridgeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = torBridgeSelection == mode,
                                    onClick = { torBridgeSelection = mode },
                                    label = { Text(mode.label, maxLines = 1) }
                                )
                            }
                        }

                        if (torBridgeSelection.requiresPtBinary) {
                            Text(
                                "${torBridgeSelection.label} requires the optional IPtProxy binary (~20 MB), which is omitted to keep Nova Browser's APK small. Connecting with ${torBridgeSelection.label} will report an error instead of falling back.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaDanger
                            )
                        }

                        if (torBridgeSelection == TorBridgeMode.CUSTOM) {
                            OutlinedTextField(
                                value = torCustomBridgesInput,
                                onValueChange = { torCustomBridgesInput = it },
                                label = { Text("Custom bridge lines (one per line)") },
                                placeholder = { Text("IP:PORT FINGERPRINT") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = torExitCountryInput,
                            onValueChange = { torExitCountryInput = it.filter(Char::isLetter).lowercase().take(2) },
                            label = { Text("Exit country (optional, 2-letter code)") },
                            placeholder = { Text("e.g. de, nl, ch") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-connect on start", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Connects Tor automatically when Nova opens",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = torAutoConnectInput,
                                onCheckedChange = { torAutoConnectInput = it }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = {
                                    onSaveTorConfig(
                                        torBridgeSelection,
                                        torCustomBridgesInput,
                                        torExitCountryInput,
                                        torAutoConnectInput
                                    )
                                },
                                modifier = Modifier.testTag("tor_save_config_button")
                            ) {
                                Text(if (settings.torEnabled) "Save & Reconnect" else "Save Tor settings")
                            }
                            TextButton(onClick = { showTorLogs = !showTorLogs }) {
                                Text(if (showTorLogs) "Hide logs" else "Tor logs (${torStatus.logs.size})")
                            }
                        }

                        if (showTorLogs) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "Tor logs (URLs, .onion & IPs redacted)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(onClick = onClearTorLogs) {
                                            Text("Clear")
                                        }
                                    }
                                    if (torStatus.logs.isEmpty()) {
                                        Text(
                                            "No logs yet.",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        torStatus.logs.takeLast(25).forEach { line ->
                                            Text(
                                                text = line,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Ad & Tracker Blocker
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Ad & Tracker Blocker", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "$bundledHostCount rules • Engine: ${settings.searchEngine.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.adBlockEnabled,
                                onCheckedChange = { enabled -> onUpdateSettings { it.copy(adBlockEnabled = enabled) } }
                            )
                        }

                        if (!settings.adBlockEnabled) {
                            Text(
                                text = "Turn on Ad & Tracker Blocker to use rules and filters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // Stats summary row (shown only inside Privacy & Network)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${settings.totalBlockedAds}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Text("Ads blocked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${settings.totalBlockedTrackers}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = NovaEmerald)
                                    Text("Trackers blocked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${settings.totalBlockedAds + settings.totalBlockedTrackers}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        // Separate toggles for Ads and Trackers
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Block ads", style = MaterialTheme.typography.titleSmall)
                                Text("Blocks ad networks and popunder domains", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.blockAdsEnabled,
                                enabled = settings.adBlockEnabled,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(blockAdsEnabled = v) } }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Block trackers", style = MaterialTheme.typography.titleSmall)
                                Text("Blocks analytics, telemetry, and cross-site pixels", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.blockTrackersEnabled,
                                enabled = settings.adBlockEnabled,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(blockTrackersEnabled = v) } }
                            )
                        }

                        // Basic / Strict level selector
                        Text("Blocking level", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BlockerLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = settings.blockerLevel == level,
                                    enabled = settings.adBlockEnabled,
                                    onClick = { onUpdateSettings { it.copy(blockerLevel = level) } },
                                    label = { Text(level.label) }
                                )
                            }
                        }
                        Text(
                            text = if (settings.blockerLevel == BlockerLevel.STRICT) {
                                "Strict adds extra telemetry, social pixels, and aggressive ad hosts."
                            } else {
                                "Basic blocks common ads and trackers while maximizing site compatibility."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Custom Block & Allow lists
                        OutlinedTextField(
                            value = customBlockInput,
                            onValueChange = { customBlockInput = it },
                            enabled = settings.adBlockEnabled,
                            label = { Text("Custom block list (one domain per line)") },
                            placeholder = { Text("ads.example.com") },
                            minLines = 2,
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth().testTag("custom_block_list_input")
                        )
                        OutlinedTextField(
                            value = customAllowInput,
                            onValueChange = { customAllowInput = it },
                            enabled = settings.adBlockEnabled,
                            label = { Text("Custom allow list (always permitted)") },
                            placeholder = { Text("cdn.example.com") },
                            minLines = 2,
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth().testTag("custom_allow_list_input")
                        )
                        Button(
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        customBlockHosts = customBlockInput.trim(),
                                        customAllowHosts = customAllowInput.trim()
                                    )
                                }
                            },
                            enabled = settings.adBlockEnabled,
                            modifier = Modifier.fillMaxWidth().testTag("save_custom_blocker_lists")
                        ) {
                            Text("Save custom lists")
                        }

                        // Per-site exceptions (whitelist)
                        Text("Per-site exceptions", style = MaterialTheme.typography.titleSmall)
                        if (currentHost != null) {
                            val isWl = whitelist.any { it.host == currentHost }
                            OutlinedButton(
                                onClick = { if (isWl) onRemoveWhitelist(currentHost) else onAddWhitelist(currentHost) },
                                enabled = settings.adBlockEnabled,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isWl) "Re-enable blocker on $currentHost" else "Pause blocker on $currentHost")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newWhitelistHost,
                                onValueChange = { newWhitelistHost = it },
                                enabled = settings.adBlockEnabled,
                                label = { Text("Add site exception") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = settings.adBlockEnabled,
                                onClick = {
                                    val h = newWhitelistHost.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore("/")
                                    if (h.isNotBlank()) { onAddWhitelist(h); newWhitelistHost = "" }
                                }
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add site exception")
                            }
                        }
                        whitelist.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    entry.host,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (settings.adBlockEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    enabled = settings.adBlockEnabled,
                                    onClick = { onRemoveWhitelist(entry.host) }
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove site exception", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Private DNS (DoH)
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Private DNS (DoH)", style = MaterialTheme.typography.titleMedium)
                                Text("Routed via in-app 127.0.0.1 proxy + ProxyController", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (settings.dnsMode != DnsMode.OFF) {
                                IconButton(
                                    onClick = { onSaveAndTestDns(settings.dnsMode, dohInput.trim()) },
                                    modifier = Modifier.testTag("retest_dns_button")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Test DNS", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        ConnectionHealthRow(health = dnsHealth, testTag = "dns_status_dot")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DnsMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.dnsMode == mode,
                                    onClick = { onSaveAndTestDns(mode, dohInput.trim()) },
                                    label = { Text(mode.label.substringBefore(" ")) }
                                )
                            }
                        }
                        if (settings.dnsMode == DnsMode.CUSTOM) {
                            OutlinedTextField(
                                value = dohInput,
                                onValueChange = { dohInput = it },
                                label = { Text("DNS-over-HTTPS URL") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                modifier = Modifier.fillMaxWidth().testTag("custom_doh_input")
                            )
                            Button(
                                onClick = { onSaveAndTestDns(DnsMode.CUSTOM, dohInput.trim()) },
                                enabled = dnsHealth.status != HealthStatus.TESTING,
                                modifier = Modifier.testTag("save_test_doh_button")
                            ) {
                                if (dnsHealth.status == HealthStatus.TESTING) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Testing…")
                                } else {
                                    Text("Save & Test DoH")
                                }
                            }
                        }
                    }
                }
            }

            // User Proxy (HTTP / HTTPS / SOCKS5)
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text("User Proxy", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (settings.proxyProtocol != ProxyProtocol.OFF) {
                                IconButton(
                                    onClick = { onTestProxy() },
                                    enabled = !proxyTesting,
                                    modifier = Modifier.testTag("retest_proxy_button")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Test Proxy", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        ConnectionHealthRow(health = proxyHealth, testTag = "proxy_status_dot")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProxyProtocol.entries.forEach { proto ->
                                FilterChip(
                                    selected = settings.proxyProtocol == proto,
                                    onClick = {
                                        onSaveAndTestProxy(
                                            proto,
                                            proxyHostInput.trim(),
                                            proxyPortInput.toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
                                            proxyUserInput,
                                            proxyPassInput
                                        )
                                    },
                                    label = { Text(proto.label) }
                                )
                            }
                        }
                        if (settings.proxyProtocol != ProxyProtocol.OFF) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = proxyHostInput,
                                    onValueChange = { proxyHostInput = it },
                                    label = { Text("Host") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                    modifier = Modifier.weight(2f)
                                )
                                OutlinedTextField(
                                    value = proxyPortInput,
                                    onValueChange = { proxyPortInput = it.filter(Char::isDigit) },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = proxyUserInput,
                                onValueChange = { proxyUserInput = it },
                                label = { Text("Username (optional)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = proxyPassInput,
                                onValueChange = { proxyPassInput = it },
                                label = { Text("Password (optional)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    enabled = !proxyTesting,
                                    onClick = {
                                        onSaveAndTestProxy(
                                            settings.proxyProtocol,
                                            proxyHostInput.trim(),
                                            proxyPortInput.toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
                                            proxyUserInput,
                                            proxyPassInput
                                        )
                                    },
                                    modifier = Modifier.testTag("apply_test_proxy_button")
                                ) { Text("Save & Test") }
                                OutlinedButton(
                                    onClick = { onTestProxy() },
                                    enabled = !proxyTesting
                                ) {
                                    if (proxyTesting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    else Text("Test Again")
                                }
                            }
                            proxyTestResult?.let { res ->
                                Text(
                                    text = res,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (res.startsWith("OK:")) NovaEmerald else NovaDanger
                                )
                            }
                        }
                    }
                }
            }

            // WireGuard VPN (app-scoped VpnService)
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.VpnKey, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("WireGuard VPN", style = MaterialTheme.typography.titleMedium)
                                Text("Scoped strictly to Nova Browser", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = vpnStatus.isRunning || vpnStatus.isConnecting,
                                onCheckedChange = { enable ->
                                    onUpdateSettings { it.copy(vpnConfigText = wgConfigInput) }
                                    onToggleVpn(enable)
                                }
                            )
                        }

                        ConnectionHealthRow(health = vpnHealth, testTag = "vpn_status_dot")

                        OutlinedButton(onClick = onImportWgConfigFile, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import WireGuard .conf file")
                        }

                        OutlinedTextField(
                            value = wgConfigInput,
                            onValueChange = { wgConfigInput = it },
                            label = { Text("WireGuard configuration") },
                            placeholder = { Text("[Interface]\nPrivateKey = ...\nAddress = ...\n\n[Peer]\nPublicKey = ...\nEndpoint = ...") },
                            minLines = 5,
                            maxLines = 9,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            onUpdateSettings { it.copy(vpnConfigText = wgConfigInput) }
                            if (vpnStatus.isRunning || vpnStatus.isConnecting) {
                                onToggleVpn(true)
                            }
                        }) {
                            Text(if (vpnStatus.isRunning || vpnStatus.isConnecting) "Save & Reconnect" else "Save WireGuard config")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ConnectionHealthRow(
    health: ConnectionHealth,
    testTag: String
) {
    val dotColor = when (health.status) {
        HealthStatus.CONNECTED -> NovaEmerald
        HealthStatus.FAILED -> NovaDanger
        HealthStatus.TESTING, HealthStatus.OFF -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    }
    val textColor = when (health.status) {
        HealthStatus.CONNECTED -> NovaEmerald
        HealthStatus.FAILED -> NovaDanger
        HealthStatus.TESTING, HealthStatus.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when (health.status) {
        HealthStatus.OFF -> health.detail.ifBlank { "Off" }
        HealthStatus.TESTING -> health.detail.ifBlank { "Testing…" }
        HealthStatus.CONNECTED -> health.detail.ifBlank { "Connected" }
        HealthStatus.FAILED -> health.detail.ifBlank { "Connection failed" }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SurfaceNoteCard(text: String) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(10.dp)
        )
    }
}
