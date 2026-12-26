package com.python.Nova.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Javascript
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SyncDisabled
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Vrpano
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WebAssetOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.browser.UrlUtils
import com.python.Nova.browser.WebViewCapabilities
import com.python.Nova.model.PermDefault
import com.python.Nova.model.SiteContentType
import com.python.Nova.model.SiteDataStoreEntry
import com.python.Nova.model.SitePermType
import com.python.Nova.model.SiteRuleValue
import com.python.Nova.model.SiteSettingsState
import com.python.Nova.model.SupportLevel
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.NovaAmber
import com.python.Nova.ui.theme.NovaDanger
import com.python.Nova.ui.theme.NovaEmerald

@Composable
fun SiteSettingsScreen(
    state: SiteSettingsState,
    dataStoreEntries: List<SiteDataStoreEntry>,
    dataStoreLoading: Boolean,
    currentPageUrl: String,
    onSetPermDefault: (SitePermType, PermDefault) -> Unit,
    onSetSitePermRule: (host: String, SitePermType, SiteRuleValue) -> Unit,
    onResetAllPermRules: (SitePermType) -> Unit,
    onSetContentDefault: (SiteContentType, Boolean) -> Unit,
    onSetSiteContentOverride: (host: String, SiteContentType, Boolean?) -> Unit,
    onResetAllContentRules: (SiteContentType) -> Unit,
    onRefreshDataStore: () -> Unit,
    onDeleteSingleSiteData: (SiteDataStoreEntry) -> Unit,
    onDeleteAllSiteData: () -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val currentHost = remember(currentPageUrl) { UrlUtils.extractHost(currentPageUrl).orEmpty() }
    val totalExceptions = remember(state) {
        state.permissionRules.values.sumOf { it.size } + state.contentRules.values.sumOf { it.size }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 2) onRefreshDataStore()
    }

    Scaffold(
        topBar = {
            Column {
                SubScreenScaffoldHeader(
                    title = "Site settings",
                    subtitle = "$totalExceptions per-site rules • ${dataStoreEntries.size} stored sites",
                    onBack = onBack
                )
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.testTag("site_settings_tab_permissions"),
                        text = { Text("Permissions", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.testTag("site_settings_tab_content"),
                        text = { Text("Content", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        modifier = Modifier.testTag("site_settings_tab_data"),
                        text = { Text("Data store", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> PermissionsTabContent(
                modifier = Modifier.padding(padding),
                state = state,
                currentHost = currentHost,
                onSetPermDefault = onSetPermDefault,
                onSetSitePermRule = onSetSitePermRule,
                onResetAllPermRules = onResetAllPermRules
            )
            1 -> ContentTabContent(
                modifier = Modifier.padding(padding),
                state = state,
                currentHost = currentHost,
                onSetContentDefault = onSetContentDefault,
                onSetSiteContentOverride = onSetSiteContentOverride,
                onResetAllContentRules = onResetAllContentRules
            )
            2 -> DataStoreTabContent(
                modifier = Modifier.padding(padding),
                entries = dataStoreEntries,
                loading = dataStoreLoading,
                onRefresh = onRefreshDataStore,
                onDeleteOne = onDeleteSingleSiteData,
                onDeleteAll = onDeleteAllSiteData
            )
        }
    }
}

@Composable
private fun PermissionsTabContent(
    modifier: Modifier,
    state: SiteSettingsState,
    currentHost: String,
    onSetPermDefault: (SitePermType, PermDefault) -> Unit,
    onSetSitePermRule: (String, SitePermType, SiteRuleValue) -> Unit,
    onResetAllPermRules: (SitePermType) -> Unit
) {
    val supported = remember {
        SitePermType.entries.filter { WebViewCapabilities.permissionCapability(it).level != SupportLevel.UNSUPPORTED }
    }
    val unsupported = remember {
        SitePermType.entries.filter { WebViewCapabilities.permissionCapability(it).level == SupportLevel.UNSUPPORTED }
    }
    var expandedId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                "Supported by Android WebView (${supported.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 2.dp)
            )
            Text(
                "Sensitive permissions never auto-grant. Android OS permissions are requested only when a site asks and you tap Allow. Incognito choices are never saved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(supported, key = { it.id }) { perm ->
            val cap = remember(perm) { WebViewCapabilities.permissionCapability(perm) }
            val currentDefault = state.getPermDefault(perm)
            val sites = state.sitesForPerm(perm)
            val isExpanded = expandedId == perm.id

            PermissionSettingCard(
                perm = perm,
                icon = permIcon(perm),
                supportLevel = cap.level,
                reason = cap.reason,
                currentDefault = currentDefault,
                sites = sites,
                currentHost = currentHost,
                expanded = isExpanded,
                onToggleExpand = { expandedId = if (isExpanded) null else perm.id },
                onDefaultChange = { onSetPermDefault(perm, it) },
                onSetSite = { h, v -> onSetSitePermRule(h, perm, v) },
                onResetAll = { onResetAllPermRules(perm) }
            )
        }
        item {
            Spacer(Modifier.height(6.dp))
            Text(
                "Not supported by Android WebView (${unsupported.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        items(unsupported, key = { it.id }) { perm ->
            val cap = remember(perm) { WebViewCapabilities.permissionCapability(perm) }
            UnsupportedSettingRow(
                icon = permIcon(perm),
                title = perm.displayName,
                reason = cap.reason
            )
        }
    }
}

@Composable
private fun PermissionSettingCard(
    perm: SitePermType,
    icon: ImageVector,
    supportLevel: SupportLevel,
    reason: String,
    currentDefault: PermDefault,
    sites: Map<String, SiteRuleValue>,
    currentHost: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onDefaultChange: (PermDefault) -> Unit,
    onSetSite: (String, SiteRuleValue) -> Unit,
    onResetAll: () -> Unit
) {
    var hostInput by remember(currentHost) { mutableStateOf(currentHost) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("perm_row_${perm.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(perm.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        SupportBadge(supportLevel)
                    }
                    Text(
                        "Default: ${currentDefault.label} • ${sites.size} site rule${if (sites.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(thickness = 0.5.dp)
                    Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Default:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        if (perm.allowsAskDefault) {
                            FilterChip(
                                selected = currentDefault == PermDefault.ASK,
                                onClick = { onDefaultChange(PermDefault.ASK) },
                                label = { Text("Ask") }
                            )
                        }
                        FilterChip(
                            selected = currentDefault == PermDefault.BLOCK,
                            onClick = { onDefaultChange(PermDefault.BLOCK) },
                            label = { Text("Block") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("Add site (e.g. example.com)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (hostInput.isNotBlank()) {
                                    onSetSite(hostInput.trim(), SiteRuleValue.ALLOW)
                                    hostInput = ""
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Allow site")
                        }
                        OutlinedButton(
                            onClick = {
                                if (hostInput.isNotBlank()) {
                                    onSetSite(hostInput.trim(), SiteRuleValue.BLOCK)
                                    hostInput = ""
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Block site")
                        }
                    }

                    if (sites.isNotEmpty()) {
                        sites.forEach { (host, value) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    host,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FilterChip(
                                    selected = value == SiteRuleValue.ALLOW,
                                    onClick = { onSetSite(host, SiteRuleValue.ALLOW) },
                                    label = { Text("Allow") }
                                )
                                Spacer(Modifier.width(4.dp))
                                FilterChip(
                                    selected = value == SiteRuleValue.BLOCK,
                                    onClick = { onSetSite(host, SiteRuleValue.BLOCK) },
                                    label = { Text("Block") }
                                )
                                IconButton(onClick = { onSetSite(host, SiteRuleValue.DEFAULT) }) {
                                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset $host", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        TextButton(onClick = onResetAll) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset all ${perm.displayName.lowercase()} exceptions")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContentTabContent(
    modifier: Modifier,
    state: SiteSettingsState,
    currentHost: String,
    onSetContentDefault: (SiteContentType, Boolean) -> Unit,
    onSetSiteContentOverride: (String, SiteContentType, Boolean?) -> Unit,
    onResetAllContentRules: (SiteContentType) -> Unit
) {
    val supported = remember {
        SiteContentType.entries.filter { WebViewCapabilities.contentCapability(it).level != SupportLevel.UNSUPPORTED }
    }
    val unsupported = remember {
        SiteContentType.entries.filter { WebViewCapabilities.contentCapability(it).level == SupportLevel.UNSUPPORTED }
    }
    var expandedId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                "Content controls (${supported.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Toggle global defaults or add per-site Allow / Block exceptions. Changes apply immediately to active tabs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(supported, key = { it.id }) { content ->
            val cap = remember(content) { WebViewCapabilities.contentCapability(content) }
            val enabled = state.getContentDefault(content)
            val sites = state.sitesForContent(content)
            val isExpanded = expandedId == content.id

            ContentSettingCard(
                content = content,
                icon = contentIcon(content),
                supportLevel = cap.level,
                reason = cap.reason,
                globalEnabled = enabled,
                sites = sites,
                currentHost = currentHost,
                expanded = isExpanded,
                onToggleExpand = { expandedId = if (isExpanded) null else content.id },
                onGlobalToggle = { onSetContentDefault(content, it) },
                onSetSite = { h, v -> onSetSiteContentOverride(h, content, v) },
                onResetAll = { onResetAllContentRules(content) }
            )
        }
        if (unsupported.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Not supported by Android WebView (${unsupported.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(unsupported, key = { it.id }) { content ->
                val cap = remember(content) { WebViewCapabilities.contentCapability(content) }
                UnsupportedSettingRow(
                    icon = contentIcon(content),
                    title = content.displayName,
                    reason = cap.reason
                )
            }
        }
    }
}

@Composable
private fun ContentSettingCard(
    content: SiteContentType,
    icon: ImageVector,
    supportLevel: SupportLevel,
    reason: String,
    globalEnabled: Boolean,
    sites: Map<String, Boolean>,
    currentHost: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onGlobalToggle: (Boolean) -> Unit,
    onSetSite: (String, Boolean?) -> Unit,
    onResetAll: () -> Unit
) {
    var hostInput by remember(currentHost) { mutableStateOf(currentHost) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("content_row_${content.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(content.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        SupportBadge(supportLevel)
                    }
                    Text(
                        "${if (globalEnabled) "Allowed" else "Blocked"} globally • ${sites.size} exception${if (sites.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = globalEnabled,
                    onCheckedChange = onGlobalToggle,
                    modifier = Modifier.testTag("content_switch_${content.id}")
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(thickness = 0.5.dp)
                    Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Add site exception (e.g. example.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (hostInput.isNotBlank()) {
                                    onSetSite(hostInput.trim(), true)
                                    hostInput = ""
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Allow on site")
                        }
                        OutlinedButton(
                            onClick = {
                                if (hostInput.isNotBlank()) {
                                    onSetSite(hostInput.trim(), false)
                                    hostInput = ""
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Block on site")
                        }
                    }
                    if (sites.isNotEmpty()) {
                        sites.forEach { (host, allow) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    host,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FilterChip(
                                    selected = allow,
                                    onClick = { onSetSite(host, true) },
                                    label = { Text("Allow") }
                                )
                                Spacer(Modifier.width(4.dp))
                                FilterChip(
                                    selected = !allow,
                                    onClick = { onSetSite(host, false) },
                                    label = { Text("Block") }
                                )
                                IconButton(onClick = { onSetSite(host, null) }) {
                                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset $host", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        TextButton(onClick = onResetAll) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset all exceptions")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DataStoreTabContent(
    modifier: Modifier,
    entries: List<SiteDataStoreEntry>,
    loading: Boolean,
    onRefresh: () -> Unit,
    onDeleteOne: (SiteDataStoreEntry) -> Unit,
    onDeleteAll: () -> Unit
) {
    var pendingDeleteOne by remember { mutableStateOf<SiteDataStoreEntry?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val totalBytes = remember(entries) { entries.sumOf { it.displayBytes } }
    val deleteApiLabel = remember {
        if (WebViewCapabilities.supportsDeleteBrowsingData) "WebStorageCompat.deleteBrowsingDataForSite"
        else "WebStorage.deleteOrigin + CookieManager"
    }

    Column(modifier = modifier.fillMaxSize()) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${entries.size} sites • ${UrlUtils.formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Engine: $deleteApiLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh stored data")
                    }
                }
                Button(
                    onClick = { confirmDeleteAll = true },
                    enabled = entries.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = NovaDanger),
                    modifier = Modifier.fillMaxWidth().testTag("delete_all_site_data_button")
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete all site data")
                }
            }
        }

        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (entries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Outlined.CleaningServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Text("No stored site data found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(entries, key = { it.host }) { entry ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.host,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append(UrlUtils.formatBytes(entry.displayBytes))
                                        if (entry.hasWebStorage) append(" • WebStorage")
                                        else append(" • Tracked data")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteOne = entry },
                                modifier = Modifier.testTag("delete_site_data_${entry.host}")
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete data for ${entry.host}", tint = NovaDanger)
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteOne?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteOne = null },
            title = { Text("Delete site data?") },
            text = { Text("Remove cookies, cache, and stored site data (${UrlUtils.formatBytes(entry.displayBytes)}) for ${entry.host}?") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteOne = null
                        onDeleteOne(entry)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NovaDanger)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteOne = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Delete all site data?") },
            text = { Text("This clears cookies, WebStorage, and cached data for all ${entries.size} sites. Bookmarks, passwords, vault, and settings are kept.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteAll = false
                        onDeleteAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NovaDanger)
                ) {
                    Text("Delete all")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun UnsupportedSettingRow(
    icon: ImageVector,
    title: String,
    reason: String
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().alpha(0.68f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SupportBadge(SupportLevel.UNSUPPORTED)
                }
                Text(
                    reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SupportBadge(level: SupportLevel) {
    val (bg, fg) = when (level) {
        SupportLevel.FULL -> NovaEmerald.copy(alpha = 0.16f) to NovaEmerald
        SupportLevel.PARTIAL -> NovaAmber.copy(alpha = 0.18f) to NovaAmber
        SupportLevel.UNSUPPORTED -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = level.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun permIcon(type: SitePermType): ImageVector = when (type) {
    SitePermType.LOCATION -> Icons.Outlined.LocationOn
    SitePermType.CAMERA -> Icons.Outlined.CameraAlt
    SitePermType.MICROPHONE -> Icons.Outlined.Mic
    SitePermType.NOTIFICATIONS -> Icons.Outlined.NotificationsOff
    SitePermType.EMBEDDED_CONTENT -> Icons.Outlined.WebAssetOff
    SitePermType.MOTION_SENSORS -> Icons.Outlined.ScreenRotation
    SitePermType.NFC -> Icons.Outlined.Nfc
    SitePermType.USB -> Icons.Outlined.Usb
    SitePermType.SERIAL -> Icons.Outlined.Code
    SitePermType.HID -> Icons.Outlined.Devices
    SitePermType.FILE_EDITING -> Icons.Outlined.EditNote
    SitePermType.CLIPBOARD -> Icons.Outlined.ContentPaste
    SitePermType.VR -> Icons.Outlined.Vrpano
    SitePermType.AR -> Icons.Outlined.ViewInAr
    SitePermType.DEVICE_USE -> Icons.Outlined.WarningAmber
    SitePermType.LOCAL_NETWORK -> Icons.Outlined.Lan
    SitePermType.APPS_ON_DEVICE -> Icons.Outlined.OpenInNew
}

private fun contentIcon(type: SiteContentType): ImageVector = when (type) {
    SiteContentType.JAVASCRIPT -> Icons.Outlined.Javascript
    SiteContentType.THIRD_PARTY_COOKIES -> Icons.Outlined.Cookie
    SiteContentType.POPUPS_REDIRECTS -> Icons.Outlined.OpenInBrowser
    SiteContentType.SOUND -> Icons.Outlined.GraphicEq
    SiteContentType.INTRUSIVE_ADS -> Icons.Outlined.Block
    SiteContentType.ADULT_CONTENT -> Icons.Outlined.Shield
    SiteContentType.PROTECTED_CONTENT -> Icons.Outlined.Shield
    SiteContentType.AUTOMATIC_VERIFICATION -> Icons.Outlined.VerifiedUser
    SiteContentType.ON_DEVICE_SITE_DATA -> Icons.Outlined.Storage
    SiteContentType.DESKTOP_SITE -> Icons.Outlined.DesktopWindows
    SiteContentType.BACKGROUND_SYNC -> Icons.Outlined.SyncDisabled
}
