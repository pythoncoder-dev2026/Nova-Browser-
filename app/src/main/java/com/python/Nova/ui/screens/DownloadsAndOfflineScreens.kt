package com.python.Nova.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.browser.UrlUtils
import com.python.Nova.data.db.DownloadEntity
import com.python.Nova.data.db.OfflinePageEntity
import com.python.Nova.download.FastDownloadService
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.LocalNovaStrings
import java.io.File

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    speedMap: Map<Long, Long>,
    wifiOnly: Boolean,
    onToggleWifiOnly: (Boolean) -> Unit,
    onEnqueueUrl: (String) -> Unit,
    onPauseDownload: (DownloadEntity) -> Unit,
    onResumeDownload: (DownloadEntity) -> Unit,
    onCancelDownload: (DownloadEntity) -> Unit,
    onMoveToVault: (DownloadEntity) -> Unit,
    onOpenPdf: (File, String) -> Unit,
    onShareDownload: (File, String) -> Unit,
    onDelete: (DownloadEntity) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    var showAddUrl by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.downloads,
                subtitle = "${downloads.size} items • Multi-part engine",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddUrl = true }) {
                        Icon(Icons.Outlined.AddLink, contentDescription = "Add direct media or file URL")
                    }
                    if (downloads.isNotEmpty()) {
                        IconButton(onClick = onClearAll) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear download history")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wi-Fi only downloads", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Direct MP4/MP3/files only. YouTube & DRM are blocked.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = wifiOnly, onCheckedChange = onToggleWifiOnly)
                }
            }

            if (downloads.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("No downloads yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Tap the link icon above to download a direct URL.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(downloads, key = { it.id }) { item ->
                        val localFile = item.localPath.takeIf { it.isNotBlank() }?.let { File(it) }
                        val exists = localFile?.exists() == true
                        val speed = speedMap[item.id] ?: 0L
                        val progress = if (item.bytesTotal > 0L) (item.downloadedBytes.toFloat() / item.bytesTotal.toFloat()).coerceIn(0f, 1f) else 0f
                        val isActive = item.status == "Downloading" || item.status == "Queued" || item.status == "Waiting for Wi-Fi"
                        val isPaused = item.isPaused || item.status == "Paused" || item.status == "Failed"
                        val isPdf = item.mimeType.contains("pdf", ignoreCase = true) || item.fileName.endsWith(".pdf", ignoreCase = true)

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val partsBadge = if (item.partCount > 1) " • ${item.partCount} parts" else ""
                                        val speedBadge = if (speed > 0L && item.status == "Downloading") " • ${UrlUtils.formatBytes(speed)}/s" else ""
                                        val sizeStr = if (item.bytesTotal > 0L) {
                                            " • ${UrlUtils.formatBytes(item.downloadedBytes.coerceAtMost(item.bytesTotal))} / ${UrlUtils.formatBytes(item.bytesTotal)}"
                                        } else if (item.downloadedBytes > 0L) {
                                            " • ${UrlUtils.formatBytes(item.downloadedBytes)}"
                                        } else ""
                                        Text(
                                            "${item.status}$sizeStr$partsBadge$speedBadge",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (item.status == "Blocked" || item.status == "Failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (item.partCount > 1 && item.status == "Downloading") {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                "FAST",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                if (isActive || (item.status == "Paused" && item.bytesTotal > 0L)) {
                                    if (item.bytesTotal > 0L) {
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                                        )
                                    }
                                }

                                if (item.errorMessage.isNotBlank()) {
                                    Text(
                                        item.errorMessage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isActive && item.status != "Waiting for Wi-Fi") {
                                        IconButton(onClick = { onPauseDownload(item) }) {
                                            Icon(Icons.Outlined.Pause, contentDescription = "Pause download")
                                        }
                                        IconButton(onClick = { onCancelDownload(item) }) {
                                            Icon(Icons.Outlined.Cancel, contentDescription = "Cancel download")
                                        }
                                    } else if (isPaused && item.status != "Blocked") {
                                        IconButton(onClick = { onResumeDownload(item) }) {
                                            Icon(Icons.Outlined.PlayArrow, contentDescription = "Resume download")
                                        }
                                    }
                                    if (exists && localFile != null) {
                                        if (isPdf) {
                                            IconButton(onClick = { onOpenPdf(localFile, item.fileName) }) {
                                                Icon(Icons.Outlined.PictureAsPdf, contentDescription = "Open in PDF Viewer")
                                            }
                                        }
                                        IconButton(onClick = { onMoveToVault(item) }) {
                                            Icon(Icons.Outlined.FolderSpecial, contentDescription = "Move to Media Vault")
                                        }
                                        IconButton(onClick = { onShareDownload(localFile, item.mimeType) }) {
                                            Icon(Icons.Outlined.Share, contentDescription = "Share file", modifier = Modifier.size(19.dp))
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { onDelete(item) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Remove", modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddUrl) {
        var urlInput by remember { mutableStateOf("https://") }
        var errorText by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAddUrl = false },
            title = { Text("Direct file / media download") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it; errorText = null },
                        label = { Text("Direct HTTPS URL (MP4, MP3, PDF, ZIP...)") },
                        singleLine = true,
                        isError = errorText != null,
                        supportingText = errorText?.let { m -> { Text(m) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "YouTube downloads and DRM-protected streams are blocked by policy.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = urlInput.trim()
                    val blocked = FastDownloadService.getBlockedMediaReason(trimmed)
                    when {
                        !trimmed.startsWith("http://") && !trimmed.startsWith("https://") ->
                            errorText = "Enter a valid HTTP/HTTPS URL."
                        blocked != null -> errorText = blocked
                        else -> {
                            onEnqueueUrl(trimmed)
                            showAddUrl = false
                        }
                    }
                }) { Text("Download") }
            },
            dismissButton = { TextButton(onClick = { showAddUrl = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun OfflinePagesScreen(
    pages: List<OfflinePageEntity>,
    onOpenPage: (OfflinePageEntity) -> Unit,
    onSharePage: (OfflinePageEntity) -> Unit = {},
    onDeletePage: (OfflinePageEntity) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Offline Pages",
                subtitle = "${pages.size} saved web pages",
                onBack = onBack
            )
        }
    ) { padding ->
        if (pages.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.OfflinePin, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("No offline pages saved", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Open Menu → Download webpage to save any page.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(pages, key = { it.id }) { page ->
                    val formatLabel = com.python.Nova.download.WebpageDownloader.detectFormat(page.filePath).ext.uppercase()
                    Card(
                        onClick = { onOpenPage(page) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.OfflinePin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        page.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = formatLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    "${UrlUtils.displayHost(page.url)} • ${UrlUtils.formatBytes(page.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onSharePage(page) },
                                modifier = Modifier.testTag("offline_share_${page.id}")
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = "Share offline page", modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = { onDeletePage(page) },
                                modifier = Modifier.testTag("offline_delete_${page.id}")
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete offline page", modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
