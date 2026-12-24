package com.python.Nova.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.python.Nova.browser.UrlUtils
import com.python.Nova.logging.DevLogger
import com.python.Nova.logging.DevLogger.LogLevel
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.NovaAmber
import com.python.Nova.ui.theme.NovaDanger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DeveloperLogsScreen(
    loggingEnabled: Boolean,
    onToggleLogging: (Boolean) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var entries by remember { mutableStateOf<List<DevLogger.LogEntry>>(emptyList()) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLevel by remember { mutableStateOf<LogLevel?>(null) }
    val deviceHeader = remember { DevLogger.getDeviceHeader(context) }

    fun reloadLogs() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { DevLogger.readEntries(context) }
            val bytes = withContext(Dispatchers.IO) { DevLogger.getTotalLogBytes(context) }
            entries = loaded
            totalBytes = bytes
        }
    }

    LaunchedEffect(loggingEnabled) { reloadLogs() }

    val filteredEntries by remember {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            entries.filter { entry ->
                val levelMatch = selectedLevel == null || entry.level == selectedLevel
                val queryMatch = q.isEmpty() ||
                    entry.message.lowercase().contains(q) ||
                    entry.tag.lowercase().contains(q) ||
                    entry.timestamp.lowercase().contains(q)
                levelMatch && queryMatch
            }
        }
    }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Developer Logs",
                subtitle = "Local only • never uploaded",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { reloadLogs() },
                        modifier = Modifier.testTag("dev_logs_refresh")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh logs")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            // Enable/Disable toggle card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable file logging", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Off by default • ${UrlUtils.formatBytes(totalBytes)} / 1.0 MB used • No incognito or secrets",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = loggingEnabled,
                        onCheckedChange = { enabled ->
                            DevLogger.setEnabled(context, enabled)
                            onToggleLogging(enabled)
                            reloadLogs()
                        },
                        modifier = Modifier.testTag("dev_logs_toggle")
                    )
                }
            }

            // Device & WebView info header
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = deviceHeader,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search tag, message, domain…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dev_logs_search")
            )

            // Level filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedLevel == null,
                    onClick = { selectedLevel = null },
                    label = { Text("ALL (${entries.size})") }
                )
                LogLevel.entries.forEach { level ->
                    val count = entries.count { it.level == level }
                    FilterChip(
                        selected = selectedLevel == level,
                        onClick = { selectedLevel = if (selectedLevel == level) null else level },
                        label = { Text("${level.label} ($count)") }
                    )
                }
            }

            // Action buttons: Copy, Share as .txt, Clear
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val text = withContext(Dispatchers.IO) {
                                DevLogger.buildExportText(context, filteredEntries)
                            }
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Nova Developer Logs", text))
                            }
                            onMessage("Copied ${filteredEntries.size} log entries")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dev_logs_copy")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching {
                                val file = withContext(Dispatchers.IO) {
                                    DevLogger.writeShareableLogFile(context, filteredEntries)
                                }
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "Nova Browser Developer Logs")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share logs as text file"))
                            }.onFailure { err ->
                                onMessage("Share failed: ${err.message ?: "error"}")
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dev_logs_share")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { DevLogger.clearLogs(context) }
                            reloadLogs()
                            onMessage("Logs cleared")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dev_logs_clear")
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = NovaDanger,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", color = NovaDanger)
                }
            }

            // Log list
            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (!loggingEnabled) {
                            "Logging is disabled. Toggle the switch above to start recording."
                        } else {
                            "No matching log entries yet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredEntries) { entry ->
                        val levelColor = when (entry.level) {
                            LogLevel.CRASH -> NovaDanger
                            LogLevel.ERROR -> MaterialTheme.colorScheme.error
                            LogLevel.WARN -> NovaAmber
                            LogLevel.INFO -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.level.label,
                                        color = levelColor,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "[${entry.tag}]",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = entry.timestamp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .horizontalScroll(rememberScrollState())
                                        .padding(8.dp)
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = entry.message,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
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
    }
}
