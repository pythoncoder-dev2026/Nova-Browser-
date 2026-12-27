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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Notifications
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import com.python.Nova.browser.PageTranslator
import com.python.Nova.data.db.RssFeedEntity
import com.python.Nova.download.DownloadStorageHelper
import com.python.Nova.model.AddressBarPosition
import com.python.Nova.model.AppLanguage
import com.python.Nova.model.FeedDiscoveryResult
import com.python.Nova.model.HomeWidgetType
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.RssConnectionState
import com.python.Nova.model.SearchEngine
import com.python.Nova.model.ThemeMode
import com.python.Nova.ui.components.AddRssFeedDialog
import com.python.Nova.ui.components.HomeWidgetsManagerSection
import com.python.Nova.ui.components.RssFeedListRow
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.LocalNovaStrings
import com.python.Nova.ui.theme.NovaDanger
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AllSettingsScreen(
    settings: NovaSettings,
    rssFeeds: List<RssFeedEntity>,
    rssStatuses: Map<Long, RssConnectionState> = emptyMap(),
    onUpdateSettings: ((NovaSettings) -> NovaSettings) -> Unit,
    onAppLockToggled: (Boolean) -> Unit = { v -> onUpdateSettings { it.copy(appLockEnabled = v) } },
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onChangeWeatherCity: (String) -> Unit,
    onDiscoverAndAddRssFeed: suspend (name: String, url: String) -> Result<FeedDiscoveryResult>,
    onTestRssFeed: (RssFeedEntity) -> Unit,
    onToggleRssFeed: (RssFeedEntity, Boolean) -> Unit,
    onDeleteRssFeed: (RssFeedEntity) -> Unit,
    onUpdateHomeWidgets: (List<HomeWidgetType>) -> Unit,
    onUpdateWidgetConfig: (
        stocksApiKey: String?,
        indianStockSymbols: String?,
        usStockSymbols: String?,
        trainApiKey: String?,
        trainNumberInput: String?,
        worldClockZones: String?
    ) -> Unit = { _, _, _, _, _, _ -> },
    onOpenDefaultBrowserSettings: () -> Unit,
    onOpenSitePermissions: () -> Unit,
    onOpenPermissions: () -> Unit = {},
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
    onPickDownloadFolder: () -> Unit = {},
    onResetDownloadFolder: () -> Unit = {},
    downloadFolderAccessible: Boolean = true,
    notificationPermissionGranted: Boolean = true,
    onToggleNotificationsMaster: (Boolean) -> Unit = { v -> onUpdateSettings { it.copy(notificationsEnabled = v) } },
    onOpenNotificationSystemSettings: () -> Unit = {},
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    val context = LocalContext.current
    val isHindiUi = settings.appLanguage == AppLanguage.HINDI
    val scope = rememberCoroutineScope()
    var showAddRss by remember { mutableStateOf(false) }
    var showCityDialog by remember { mutableStateOf(false) }
    var showConfirmClear by remember { mutableStateOf(false) }
    var downloadedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsLoading by remember { mutableStateOf(false) }
    var downloadingModelCode by remember { mutableStateOf<String?>(null) }
    var deletingModelCode by remember { mutableStateOf<String?>(null) }
    var downloadElapsedSeconds by remember { mutableIntStateOf(0) }
    var modelsError by remember { mutableStateOf<String?>(null) }
    var modelsInfo by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(downloadingModelCode) {
        if (downloadingModelCode != null) {
            downloadElapsedSeconds = 0
            while (true) {
                delay(1000L)
                downloadElapsedSeconds += 1
            }
        } else {
            downloadElapsedSeconds = 0
        }
    }

    suspend fun reloadModelsList() {
        modelsLoading = true
        PageTranslator.listDownloadedModels(context)
            .onSuccess { downloadedModels = it }
            .onFailure { err ->
                modelsError = PageTranslator.friendlyErrorMessage(err, isHindi = isHindiUi)
            }
        modelsLoading = false
    }

    fun refreshModels(clearMessages: Boolean = true) {
        scope.launch {
            if (clearMessages) {
                modelsError = null
                modelsInfo = null
            }
            reloadModelsList()
        }
    }

    fun startDownloadModel(code: String) {
        if (downloadingModelCode != null || deletingModelCode != null) return
        scope.launch {
            downloadingModelCode = code
            modelsError = null
            modelsInfo = null
            PageTranslator.downloadModel(
                context = context,
                langCode = code,
                wifiOnly = settings.translateModelsWifiOnly
            ).onSuccess {
                val label = PageTranslator.languageDisplayName(code)
                modelsInfo = if (isHindiUi) "$label मॉडल डाउनलोड हो गया।" else "$label model downloaded."
                reloadModelsList()
            }.onFailure { err ->
                modelsError = PageTranslator.friendlyErrorMessage(err, isHindi = isHindiUi)
            }
            downloadingModelCode = null
        }
    }

    fun startDeleteModel(code: String) {
        if (downloadingModelCode != null || deletingModelCode != null) return
        scope.launch {
            deletingModelCode = code
            modelsError = null
            modelsInfo = null
            PageTranslator.deleteDownloadedModel(context, code)
                .onSuccess {
                    val label = PageTranslator.languageDisplayName(code)
                    modelsInfo = if (isHindiUi) "$label मॉडल हटा दिया गया।" else "$label model deleted."
                    reloadModelsList()
                }
                .onFailure { err ->
                    modelsError = PageTranslator.friendlyErrorMessage(err, isHindi = isHindiUi)
                }
            deletingModelCode = null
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
                            if (isHindiUi) "डाउनलोड किए गए अनुवाद मॉडल" else "Downloaded translation models",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (modelsLoading && downloadingModelCode == null && deletingModelCode == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(
                                onClick = { refreshModels() },
                                enabled = downloadingModelCode == null && deletingModelCode == null,
                                modifier = Modifier.testTag("refresh_translate_models")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh translation models")
                            }
                        }
                    }
                    ToggleRow(
                        title = if (isHindiUi) "केवल Wi-Fi पर डाउनलोड करें" else "Wi-Fi only",
                        subtitle = if (isHindiUi) {
                            "मॉडल (~30 MB) केवल Wi-Fi से जुड़े होने पर डाउनलोड होंगे"
                        } else {
                            "Download language models (~30 MB) only when connected to Wi-Fi"
                        },
                        checked = settings.translateModelsWifiOnly,
                        modifier = Modifier.testTag("translate_models_wifi_only_toggle"),
                        onChange = { v -> onUpdateSettings { it.copy(translateModelsWifiOnly = v) } }
                    )
                    if (downloadingModelCode != null) {
                        val activeName = PageTranslator.languageDisplayName(downloadingModelCode!!)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                if (isHindiUi) {
                                    "$activeName मॉडल डाउनलोड हो रहा है (~30 MB)… ${downloadElapsedSeconds}s"
                                } else {
                                    "Downloading $activeName model (~30 MB)… ${downloadElapsedSeconds}s"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("translate_model_download_progress")
                            )
                        }
                    }
                    if (!modelsError.isNullOrBlank()) {
                        Text(
                            modelsError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("translate_models_error")
                        )
                    } else if (!modelsInfo.isNullOrBlank()) {
                        Text(
                            modelsInfo!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("translate_models_info")
                        )
                    }
                    val modelBusy = downloadingModelCode != null || deletingModelCode != null
                    val coreCodes = PageTranslator.CORE_MODEL_LANGUAGES
                    val extraDownloaded = downloadedModels.filterNot { it in coreCodes }
                    val displayCodes = coreCodes + extraDownloaded
                    displayCodes.forEach { code ->
                        val isDownloaded = code in downloadedModels
                        val isDownloadingThis = downloadingModelCode == code
                        val isDeletingThis = deletingModelCode == code
                        val label = PageTranslator.languageDisplayLabel(code)
                        val name = PageTranslator.languageDisplayName(code)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Outlined.CheckCircle else Icons.Outlined.Translate,
                                contentDescription = null,
                                tint = if (isDownloaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "$label ($code)",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    when {
                                        isDownloadingThis -> if (isHindiUi) "डाउनलोड हो रहा है…" else "Downloading…"
                                        isDeletingThis -> if (isHindiUi) "हटाया जा रहा है…" else "Deleting…"
                                        isDownloaded -> if (isHindiUi) "डाउनलोड किया गया • ऑफ़लाइन उपलब्ध" else "Downloaded • Available offline"
                                        else -> if (isHindiUi) "डाउनलोड नहीं किया गया • ~30 MB" else "Not downloaded • ~30 MB"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isDownloadingThis || isDeletingThis) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .size(22.dp),
                                    strokeWidth = 2.dp
                                )
                            } else if (isDownloaded) {
                                IconButton(
                                    onClick = { startDeleteModel(code) },
                                    enabled = !modelBusy && !modelsLoading,
                                    modifier = Modifier.testTag("delete_translate_model_$code")
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Delete $name model",
                                        tint = if (!modelBusy && !modelsLoading) NovaDanger else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { startDownloadModel(code) },
                                    enabled = !modelBusy && !modelsLoading,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("download_translate_model_$code")
                                ) {
                                    Icon(
                                        Icons.Outlined.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isHindiUi) "डाउनलोड" else "Download")
                                }
                            }
                        }
                    }
                    Text(
                        if (isHindiUi) {
                            "मॉडल आपके फ़ोन में निजी रूप से सहेजे जाते हैं। अन्य भाषाएँ पेज अनुवाद करते समय अपने-आप डाउनलोड हो जाती हैं।"
                        } else {
                            "Models are stored privately on your device for offline translation. Other languages download automatically when you translate a page."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    Text("Address bar position", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AddressBarPosition.entries.forEach { pos ->
                            FilterChip(
                                selected = settings.addressBarPosition == pos,
                                onClick = { onUpdateSettings { it.copy(addressBarPosition = pos) } },
                                label = { Text(pos.label) },
                                modifier = Modifier.testTag(
                                    if (pos == AddressBarPosition.TOP) "address_bar_pos_top" else "address_bar_pos_bottom"
                                )
                            )
                        }
                    }
                    Text(
                        if (settings.oneHandedMode) {
                            "One-handed mode is currently using Bottom. Turning it off restores ${settings.addressBarPosition.label}."
                        } else {
                            "Moves the address bar, tab button, and navigation buttons together."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Download location", style = MaterialTheme.typography.titleSmall)
                    Text(
                        settings.downloadFolderLabel.ifBlank { DownloadStorageHelper.DEFAULT_FOLDER_LABEL },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (!downloadFolderAccessible && settings.downloadFolderUri.isNotBlank()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (!downloadFolderAccessible && settings.downloadFolderUri.isNotBlank()) {
                        Text(
                            "Folder was deleted or access was lost. Downloads will fall back to ${DownloadStorageHelper.DEFAULT_FOLDER_LABEL}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onPickDownloadFolder,
                            modifier = Modifier.weight(1f).testTag("pick_download_folder_button")
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Choose folder")
                        }
                        if (settings.downloadFolderUri.isNotBlank()) {
                            TextButton(
                                onClick = onResetDownloadFolder,
                                modifier = Modifier.testTag("reset_download_folder_button")
                            ) {
                                Text("Reset to default")
                            }
                        }
                    }
                }
            }

            // Notifications
            item {
                SettingsCard("Notifications") {
                    ToggleRow(
                        title = "Enable notifications",
                        subtitle = "Master switch for Nova Browser notifications",
                        checked = settings.notificationsEnabled,
                        modifier = Modifier.testTag("notif_master_switch")
                    ) { enabled ->
                        onToggleNotificationsMaster(enabled)
                    }
                    if (settings.notificationsEnabled && !notificationPermissionGranted) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        Icons.Outlined.Notifications,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        "Notifications are blocked in Android system settings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenNotificationSystemSettings,
                                    modifier = Modifier.fillMaxWidth().testTag("open_notif_settings_button")
                                ) {
                                    Text("Open system settings")
                                }
                            }
                        }
                    }
                    ToggleRow(
                        title = "Download progress",
                        subtitle = "Show live percentage while downloading",
                        checked = settings.notifyDownloadProgress,
                        enabled = settings.notificationsEnabled,
                        modifier = Modifier.testTag("notif_download_progress_switch")
                    ) { v ->
                        onUpdateSettings { it.copy(notifyDownloadProgress = v) }
                    }
                    ToggleRow(
                        title = "Download complete",
                        subtitle = "Alert when a download finishes or fails",
                        checked = settings.notifyDownloadComplete,
                        enabled = settings.notificationsEnabled,
                        modifier = Modifier.testTag("notif_download_complete_switch")
                    ) { v ->
                        onUpdateSettings { it.copy(notifyDownloadComplete = v) }
                    }
                    ToggleRow(
                        title = "Other alerts",
                        subtitle = "Webpage saves, screenshots, and exports",
                        checked = settings.notifyOtherAlerts,
                        enabled = settings.notificationsEnabled,
                        modifier = Modifier.testTag("notif_other_alerts_switch")
                    ) { v ->
                        onUpdateSettings { it.copy(notifyOtherAlerts = v) }
                    }
                    Text(
                        "When turned off, downloads still work. Android requires a minimal ongoing notification only while foreground services run (downloads, background audio, VPN, floating window).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    ToggleRow("App lock (Biometrics)", "Locks again only after your phone screen locks", settings.appLockEnabled) { v ->
                        onAppLockToggled(v)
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
                        OutlinedButton(
                            onClick = onOpenSitePermissions,
                            modifier = Modifier.weight(1f).testTag("open_site_settings_button")
                        ) {
                            Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Site settings", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        modifier = Modifier.fillMaxWidth().testTag("open_app_permissions_button")
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.permissions, maxLines = 1)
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
                        RssFeedListRow(
                            feed = feed,
                            status = rssStatuses[feed.id],
                            onTest = { onTestRssFeed(feed) },
                            onToggle = { onToggleRssFeed(feed, it) },
                            onDelete = { onDeleteRssFeed(feed) }
                        )
                    }
                    OutlinedButton(onClick = { showAddRss = true }, modifier = Modifier.fillMaxWidth().testTag("open_add_rss_dialog")) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add RSS Feed")
                    }
                    HomeWidgetsManagerSection(
                        activeWidgets = settings.homeWidgets(),
                        onUpdateWidgets = onUpdateHomeWidgets
                    )
                    WidgetDataConfigSection(
                        settings = settings,
                        onSave = onUpdateWidgetConfig
                    )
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
        AddRssFeedDialog(
            onDiscoverAndAdd = onDiscoverAndAddRssFeed,
            onDismiss = { showAddRss = false }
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
private fun WidgetDataConfigSection(
    settings: NovaSettings,
    onSave: (
        stocksApiKey: String?,
        indianStockSymbols: String?,
        usStockSymbols: String?,
        trainApiKey: String?,
        trainNumberInput: String?,
        worldClockZones: String?
    ) -> Unit
) {
    var zonesInput by remember(settings.worldClockZones) { mutableStateOf(settings.worldClockZones) }
    var stocksKeyInput by remember(settings.stocksApiKey) { mutableStateOf(settings.stocksApiKey) }
    var indiaSymbolsInput by remember(settings.indianStockSymbols) { mutableStateOf(settings.indianStockSymbols) }
    var usSymbolsInput by remember(settings.usStockSymbols) { mutableStateOf(settings.usStockSymbols) }
    var trainKeyInput by remember(settings.trainApiKey) { mutableStateOf(settings.trainApiKey) }
    var trainNoInput by remember(settings.trainNumberInput) { mutableStateOf(settings.trainNumberInput) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text("Widget data sources", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            "Nova never shows fake data. Flight Radar uses OpenSky live airspace. For Stocks and Indian Train Status, enter your own API keys or use the official links on each widget.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = zonesInput,
            onValueChange = { zonesInput = it },
            label = { Text("World clock zones (comma separated)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = stocksKeyInput,
            onValueChange = { stocksKeyInput = it },
            label = { Text("Alpha Vantage API key (India & US Stocks)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = indiaSymbolsInput,
            onValueChange = { indiaSymbolsInput = it },
            label = { Text("India stock symbols (e.g. RELIANCE.BSE,TCS.BSE)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = usSymbolsInput,
            onValueChange = { usSymbolsInput = it },
            label = { Text("US stock symbols (e.g. AAPL,GOOGL,MSFT)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = trainKeyInput,
            onValueChange = { trainKeyInput = it },
            label = { Text("RapidAPI key (Indian Train Status)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = trainNoInput,
            onValueChange = { trainNoInput = it.filter(Char::isDigit).take(5) },
            label = { Text("5-digit Indian train number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onSave(
                    stocksKeyInput.trim(),
                    indiaSymbolsInput.trim(),
                    usSymbolsInput.trim(),
                    trainKeyInput.trim(),
                    trainNoInput.trim(),
                    zonesInput.trim()
                )
            },
            modifier = Modifier.fillMaxWidth().testTag("save_widget_config_button")
        ) {
            Text("Save & Refresh Widgets")
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            modifier = modifier
        )
    }
}
