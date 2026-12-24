package com.python.Nova.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.python.Nova.browser.UrlUtils
import com.python.Nova.data.db.AdWhitelistEntity
import com.python.Nova.model.DnsMode
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.ProxyProtocol
import com.python.Nova.model.ProxyStatus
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
    proxyTesting: Boolean,
    proxyTestResult: String?,
    onUpdateSettings: ((NovaSettings) -> NovaSettings) -> Unit,
    onAddWhitelist: (String) -> Unit,
    onRemoveWhitelist: (String) -> Unit,
    onTestProxy: () -> Unit,
    onImportWgConfigFile: () -> Unit,
    onToggleVpn: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val currentHost = UrlUtils.extractHost(currentPageUrl)
    var newWhitelistHost by remember { mutableStateOf("") }
    var dohInput by remember(settings.customDohUrl) { mutableStateOf(settings.customDohUrl) }
    var proxyHostInput by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
    var proxyPortInput by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }
    var proxyUserInput by remember(settings.proxyUsername) { mutableStateOf(settings.proxyUsername) }
    var proxyPassInput by remember(settings.proxyPassword) { mutableStateOf(settings.proxyPassword) }
    var wgConfigInput by remember(settings.vpnConfigText) { mutableStateOf(settings.vpnConfigText) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Privacy & Network",
                subtitle = "Ad Block • DoH • Proxy • WireGuard",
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
                                    "${settings.totalBlockedAds} blocked • $bundledHostCount bundled hosts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.adBlockEnabled,
                                onCheckedChange = { enabled -> onUpdateSettings { it.copy(adBlockEnabled = enabled) } }
                            )
                        }
                        if (currentHost != null) {
                            val isWl = whitelist.any { it.host == currentHost }
                            OutlinedButton(
                                onClick = { if (isWl) onRemoveWhitelist(currentHost) else onAddWhitelist(currentHost) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isWl) "Re-enable blocker on $currentHost" else "Whitelist current site ($currentHost)")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newWhitelistHost,
                                onValueChange = { newWhitelistHost = it },
                                label = { Text("Whitelist domain") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                val h = newWhitelistHost.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore("/")
                                if (h.isNotBlank()) { onAddWhitelist(h); newWhitelistHost = "" }
                            }) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add whitelist domain")
                            }
                        }
                        whitelist.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(entry.host, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onRemoveWhitelist(entry.host) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove whitelist", modifier = Modifier.size(18.dp))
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Private DNS (DoH)", style = MaterialTheme.typography.titleMedium)
                                Text("Routed via in-app 127.0.0.1 proxy + ProxyController", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DnsMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.dnsMode == mode,
                                    onClick = { onUpdateSettings { it.copy(dnsMode = mode) } },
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
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(onClick = { onUpdateSettings { it.copy(customDohUrl = dohInput.trim()) } }) {
                                Text("Save DoH URL")
                            }
                        }
                    }
                }
            }

            // User Proxy (HTTP / HTTPS / SOCKS5)
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text("User Proxy", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProxyProtocol.entries.forEach { proto ->
                                FilterChip(
                                    selected = settings.proxyProtocol == proto,
                                    onClick = { onUpdateSettings { it.copy(proxyProtocol = proto) } },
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
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = proxyPassInput,
                                onValueChange = { proxyPassInput = it },
                                label = { Text("Password (optional)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = {
                                    onUpdateSettings {
                                        it.copy(
                                            proxyHost = proxyHostInput.trim(),
                                            proxyPort = proxyPortInput.toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
                                            proxyUsername = proxyUserInput,
                                            proxyPassword = proxyPassInput
                                        )
                                    }
                                }) { Text("Apply") }
                                OutlinedButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(
                                                proxyHost = proxyHostInput.trim(),
                                                proxyPort = proxyPortInput.toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
                                                proxyUsername = proxyUserInput,
                                                proxyPassword = proxyPassInput
                                            )
                                        }
                                        onTestProxy()
                                    },
                                    enabled = !proxyTesting
                                ) {
                                    if (proxyTesting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    else Text("Test Proxy")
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

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = when {
                                    vpnStatus.isRunning -> Icons.Rounded.CheckCircle
                                    vpnStatus.error != null -> Icons.Rounded.Warning
                                    else -> Icons.Outlined.Security
                                },
                                contentDescription = null,
                                tint = when {
                                    vpnStatus.isRunning -> NovaEmerald
                                    vpnStatus.error != null -> NovaDanger
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = buildString {
                                    append(vpnStatus.statusText)
                                    if (vpnStatus.isRunning) {
                                        append(" • ↓${UrlUtils.formatBytes(vpnStatus.rxBytes)} ↑${UrlUtils.formatBytes(vpnStatus.txBytes)}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        vpnStatus.error?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = NovaDanger)
                        }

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
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = { onUpdateSettings { it.copy(vpnConfigText = wgConfigInput) } }) {
                            Text("Save WireGuard config")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
