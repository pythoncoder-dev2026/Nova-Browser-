package com.python.Nova.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.python.Nova.browser.PageTranslator
import com.python.Nova.data.db.RssFeedEntity
import com.python.Nova.model.AppLanguage
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.SearchEngine
import com.python.Nova.model.ThemeMode
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.LocalNovaStrings
import com.python.Nova.ui.theme.NovaDanger
import kotlinx.coroutines.launch

@Composable
fun AllSettingsScreen(
    settings: NovaSettings,
    rssFeeds: List<RssFeedEntity>,
    onUpdateSettings: ((NovaSettings) -> NovaSettings) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onChangeWeatherCity: (String) -> Unit,
    onAddRssFeed: (name: String, url: String) -> Unit,
    onToggleRssFeed: (RssFeedEntity, Boolean) -> Unit,
    onDeleteRssFeed: (RssFeedEntity) -> Unit,
    onOpenDefaultBrowserSettings: () -> Unit,
    onOpenSitePermissions: () -> Unit,
    onOpenPasswords: () -> Unit,
    onOpenMediaVault: () -> Unit,
    onOpenElementBlocker: () -> Unit,
    onOpenDataUsage: () -> Unit,
    onOpenCustomToolbar: () -> Unit,
    onOpenGestures: () -> Unit,
    onOpenSplitScreen: () -> Unit,
    onPanicWipe: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearAllData: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    val scope = rememberCoroutineScope()
    var showAddRss by remember { mutableStateOf(false) }
    var showCityDialog by remember { mutableStateOf(false) }
    var showConfirmClear by remember { mutableStateOf(false) }
    var downloadedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsLoading by remember { mutableStateOf(false) }
    var modelsStatus by remember { mutableStateOf<String?>(null) }

    fun refreshModels() {
        scope.launch {
            modelsLoading = true
            modelsStatus = null
            PageTranslator.listDownloadedModels()
                .onSuccess { downloadedModels = it }
                .onFailure { modelsStatus = it.localizedMessage ?: "Could not load models" }
            modelsLoading = false
        }
    }

    LaunchedEffect(Unit) { refreshModels() }

    Scaffold(
        topBar = { SubScreenScaffoldHeader(title = strings.allSettings, onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // App Language (English & Hindi)
            item {
                SettingsCard(strings.languageLabel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.appLanguage == lang,
                                onClick = { onUpdateSettings { it.copy(appLanguage = lang) } },
                                label = { Text(lang.displayName) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("Default page translate target", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        FilterChip(
                            selected = settings.preferredTranslateTarget == "hi",
                            onClick = { onUpdateSettings { it.copy(preferredTranslateTarget = "hi") } },
                            label = { Text("हिन्दी") }
                        )
                        FilterChip(
                            selected = settings.preferredTranslateTarget == "en",
                            onClick = { onUpdateSettings { it.copy(preferredTranslateTarget = "en") } },
                            label = { Text("English") }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Downloaded translation models",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (modelsLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            IconButton(
                                onClick = { refreshModels() },
                                modifier = Modifier.testTag("refresh_translate_models")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh translation models")
                            }
                        }
                    }
                    if (!modelsStatus.isNullOrBlank()) {
                        Text(
                            modelsStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (downloadedModels.isEmpty() && !modelsLoading) {
                        Text(
                            "No language models downloaded. Models download automatically when you translate a page.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        downloadedModels.forEach { code ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "${PageTranslator.languageDisplayName(code)} ($code)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            modelsLoading = true
                                            PageTranslator.deleteDownloadedModel(code)
                                                .onFailure { modelsStatus = it.localizedMessage ?: "Delete failed" }
                                            refreshModels()
                                        }
                                    },
                                    modifier = Modifier.testTag("delete_translate_model_$code")
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Delete ${PageTranslator.languageDisplayName(code)} model",
                                        tint = NovaDanger
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Appearance & Display
            item {
                SettingsCard("Appearance & Display") {
                    Text("Theme", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.label.substringBefore(" ")) }
                            )
                        }
                    }
                    ToggleRow("Scheduled dark mode", "${"%02d".format(settings.scheduledDarkStartHour)}:00 – ${"%02d".format(settings.scheduledDarkEndHour)}:00", settings.scheduledDarkEnabled) { v ->
                        onUpdateSettings { it.copy(scheduledDarkEnabled = v) }
                    }
                    if (settings.scheduledDarkEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Start: ${"%02d".format(settings.scheduledDarkStartHour)}:00", style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = settings.scheduledDarkStartHour.toFloat(),
                                    onValueChange = { h -> onUpdateSettings { it.copy(scheduledDarkStartHour = h.toInt()) } },
                                    valueRange = 0f..23f
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("End: ${"%02d".format(settings.scheduledDarkEndHour)}:00", style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = settings.scheduledDarkEndHour.toFloat(),
                                    onValueChange = { h -> onUpdateSettings { it.copy(scheduledDarkEndHour = h.toInt()) } },
                                    valueRange = 0f..23f
                                )
                            }
                        }
                    }
                    ToggleRow("Force dark for websites", "Darkens light web pages automatically", settings.forceDarkWebsites) { v ->
                        onUpdateSettings { it.copy(forceDarkWebsites = v) }
                    }
                    ToggleRow("Blue light filter", "Warm amber overlay for night reading", settings.blueLightFilterEnabled) { v ->
                        onUpdateSettings { it.copy(blueLightFilterEnabled = v) }
                    }
                    if (settings.blueLightFilterEnabled) {
                        Slider(
                            value = settings.blueLightIntensity,
                            onValueChange = { f -> onUpdateSettings { it.copy(blueLightIntensity = f) } },
                            valueRange = 0.05f..0.6f
                        )
                    }
                    ToggleRow(
                        strings.oneHandedMode,
                        strings.oneHandedModeDesc,
                        settings.oneHandedMode
                    ) { v ->
                        onUpdateSettings { it.copy(oneHandedMode = v) }
                    }
                }
            }

            // Media & Fast Downloader
            item {
                SettingsCard("Media & Fast Downloader") {
                    ToggleRow("Background audio play", "Notification controls when website allows", settings.backgroundAudioEnabled) { v ->
                        onUpdateSettings { it.copy(backgroundAudioEnabled = v) }
                    }
                    ToggleRow("Wi-Fi only downloads", "Pause queued downloads on mobile data", settings.downloadsWifiOnly) { v ->
                        onUpdateSettings { it.copy(downloadsWifiOnly = v) }
                    }
                    Text("Parallel download parts: ${settings.maxParallelDownloads}", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = settings.maxParallelDownloads.toFloat(),
                        onValueChange = { p -> onUpdateSettings { it.copy(maxParallelDownloads = p.toInt().coerceIn(1, 4)) } },
                        valueRange = 1f..4f,
                        steps = 2
                    )
                    Text("Default video speed: ${"%.2f".format(settings.defaultVideoSpeed)}x", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = settings.defaultVideoSpeed,
                        onValueChange = { s -> onUpdateSettings { it.copy(defaultVideoSpeed = ((s * 4).toInt() / 4f).coerceIn(0.5f, 3.0f)) } },
                        valueRange = 0.5f..3.0f
                    )
                    Text("Auto scroll speed: ${"%.1f".format(settings.autoScrollSpeed)}x", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = settings.autoScrollSpeed,
                        onValueChange = { s -> onUpdateSettings { it.copy(autoScrollSpeed = s.coerceIn(0.5f, 8.0f)) } },
                        valueRange = 0.5f..8.0f
                    )
                }
            }

            // Productivity & RAM Saver
            item {
                SettingsCard("Productivity & RAM Saver") {
                    ToggleRow("RAM saver", "Sleep inactive tabs; never sleeps tabs playing audio", settings.ramSaverEnabled) { v ->
                        onUpdateSettings { it.copy(ramSaverEnabled = v) }
                    }
                    if (settings.ramSaverEnabled) {
                        Text("Sleep after ${settings.ramSaverTimeoutMinutes} min idle", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = settings.ramSaverTimeoutMinutes.toFloat(),
                            onValueChange = { m -> onUpdateSettings { it.copy(ramSaverTimeoutMinutes = m.toInt().coerceIn(2, 60)) } },
                            valueRange = 2f..60f
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenCustomToolbar, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Toolbar")
                        }
                        OutlinedButton(onClick = onOpenGestures, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Gesture, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Gestures")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenDataUsage, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.DataUsage, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Data usage")
                        }
                        OutlinedButton(onClick = onOpenSplitScreen, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Splitscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Split screen")
                        }
                    }
                }
            }

            // Search Engine
            item {
                SettingsCard("Search Engine") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        SearchEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = settings.searchEngine == engine,
                                onClick = { onUpdateSettings { it.copy(searchEngine = engine) } },
                                label = { Text(engine.displayName) }
                            )
                        }
                    }
                    OutlinedButton(onClick = onOpenDefaultBrowserSettings, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Set as Default Browser")
                    }
                }
            }

            // Blocking, Security, Passwords & Vault
            item {
                SettingsCard("Blocking & Security") {
                    ToggleRow("HTTPS-Only mode", "Warn before opening unencrypted HTTP sites", settings.httpsOnlyMode) { v ->
                        onUpdateSettings { it.copy(httpsOnlyMode = v) }
                    }
                    ToggleRow("Hide cookie consent banners", "Auto-hide common GDPR/cookie popups", settings.cookieBannerHidingEnabled) { v ->
                        onUpdateSettings { it.copy(cookieBannerHidingEnabled = v) }
                    }
                    ToggleRow("Block images (Data Saver)", "Saves mobile data and loads faster", settings.dataSaverBlockImages) { v ->
                        onUpdateSettings { it.copy(dataSaverBlockImages = v) }
                    }
                    ToggleRow("Stop autoplay media", "Requires tap before playing video/audio", settings.dataSaverStopAutoplay) { v ->
                        onUpdateSettings { it.copy(dataSaverStopAutoplay = v) }
                    }
                    ToggleRow("Block pop-up windows", "Prevents unrequested new tabs", settings.blockPopups) { v ->
                        onUpdateSettings { it.copy(blockPopups = v) }
                    }
                    ToggleRow("Block third-party cookies", "Reduces cross-site tracking", settings.blockThirdPartyCookies) { v ->
                        onUpdateSettings { it.copy(blockThirdPartyCookies = v) }
                    }
                    ToggleRow("JavaScript", "Disable for maximum privacy", settings.javaScriptEnabled) { v ->
                        onUpdateSettings { it.copy(javaScriptEnabled = v) }
                    }
                    ToggleRow("App lock (Biometrics)", "Require unlock when opening Nova", settings.appLockEnabled) { v ->
                        onUpdateSettings { it.copy(appLockEnabled = v) }
                    }
                    ToggleRow("Lock private bookmarks", "Require biometrics to open folder", settings.privateBookmarksLocked) { v ->
                        onUpdateSettings { it.copy(privateBookmarksLocked = v) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenPasswords, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Passwords")
                        }
                        OutlinedButton(onClick = onOpenMediaVault, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.FolderSpecial, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Media vault")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenElementBlocker, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Element rules")
                        }
                        OutlinedButton(onClick = onOpenSitePermissions, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Permissions")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { showConfirmClear = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear Data")
                        }
                        Button(
                            onClick = onPanicWipe,
                            colors = ButtonDefaults.buttonColors(containerColor = NovaDanger),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Panic")
                        }
                    }
                }
            }

            // Home Page & RSS
            item {
                SettingsCard("Home Page & RSS Feeds") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onPickWallpaper, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Wallpaper, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Wallpaper")
                        }
                        if (settings.homeWallpaperUri.isNotBlank()) {
                            TextButton(onClick = onClearWallpaper) { Text("Reset") }
                        }
                    }
                    ToggleRow("Show Weather (Open-Meteo)", settings.weatherCity, settings.weatherEnabled) { v ->
                        onUpdateSettings { it.copy(weatherEnabled = v) }
                    }
                    OutlinedButton(onClick = { showCityDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Change weather city")
                    }
                    ToggleRow("Show RSS News Feed", "${rssFeeds.count { it.enabled }} active feeds", settings.rssEnabled) { v ->
                        onUpdateSettings { it.copy(rssEnabled = v) }
                    }
                    rssFeeds.forEach { feed ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.RssFeed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(feed.name, style = MaterialTheme.typography.titleSmall)
                                Text(feed.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Switch(checked = feed.enabled, onCheckedChange = { onToggleRssFeed(feed, it) })
                            IconButton(onClick = { onDeleteRssFeed(feed) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete feed", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    OutlinedButton(onClick = { showAddRss = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add RSS Feed")
                    }
                }
            }

            // Backup & Restore + About
            item {
                SettingsCard("Backup, Restore & About") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export")
                        }
                        OutlinedButton(onClick = onImportBackup, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore")
                        }
                    }
                    Text(
                        "Exports bookmarks, settings, user agents, and scripts as JSON. Secrets (passwords, vault items, PIN hash, proxy passwords, WireGuard keys) are excluded.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("About Nova Browser")
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddRss) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAddRss = false },
            title = { Text("Add RSS Feed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Feed name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS RSS/Atom URL") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && url.startsWith("https://")) {
                        onAddRssFeed(name.trim(), url.trim())
                        showAddRss = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddRss = false }) { Text("Cancel") } }
        )
    }

    if (showCityDialog) {
        var city by remember { mutableStateOf(settings.weatherCity) }
        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            title = { Text("Weather City") },
            text = { OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = { if (city.isNotBlank()) onChangeWeatherCity(city.trim()); showCityDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCityDialog = false }) { Text("Cancel") } }
        )
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text("Clear browsing data?") },
            text = { Text("This wipes cookies, cache, site storage, browsing history, and saved site permissions.") },
            confirmButton = {
                Button(onClick = { onClearAllData(); showConfirmClear = false }) { Text("Clear All") }
            },
            dismissButton = { TextButton(onClick = { showConfirmClear = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
