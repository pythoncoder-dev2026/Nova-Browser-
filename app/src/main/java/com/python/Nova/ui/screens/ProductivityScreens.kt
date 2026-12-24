package com.python.Nova.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.data.db.BlockedElementEntity
import com.python.Nova.data.db.SiteDataUsageEntity
import com.python.Nova.model.DEFAULT_TOOLBAR_BUTTONS
import com.python.Nova.model.GestureShortcutAction
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.ToolbarAction
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.LocalNovaStrings

@Composable
fun ElementBlockerScreen(
    rules: List<BlockedElementEntity>,
    currentHost: String,
    onStartPickerOnCurrentSite: () -> Unit,
    onDeleteRule: (BlockedElementEntity) -> Unit,
    onClearHost: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.elementBlocker,
                subtitle = "${rules.size} hidden rules saved",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tap any element to hide it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            "Elements you hide are saved per site and stay hidden across reloads. You can undo or remove rules here anytime.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = onStartPickerOnCurrentSite,
                            enabled = currentHost.isNotBlank()
                        ) {
                            Icon(Icons.Outlined.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (currentHost.isNotBlank()) "Pick element on $currentHost" else "Open a website first")
                        }
                    }
                }
            }
            if (rules.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("No blocked elements yet", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.host, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(rule.label.ifBlank { rule.cssSelector }, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    rule.cssSelector,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteRule(rule) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove rule", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                if (currentHost.isNotBlank() && rules.any { it.host.equals(currentHost, true) }) {
                    item {
                        OutlinedButton(
                            onClick = { onClearHost(currentHost) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Clear all rules for $currentHost")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DataUsageScreen(
    usage: List<SiteDataUsageEntity>,
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    val totalBytes = remember(usage) { usage.sumOf { it.bytesReceived + it.bytesSent } }
    val maxHostBytes = remember(usage) { usage.maxOfOrNull { it.bytesReceived + it.bytesSent }?.coerceAtLeast(1L) ?: 1L }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.dataUsage,
                subtitle = "Approx. ${formatBytes(totalBytes)} total",
                onBack = onBack,
                actions = {
                    if (usage.isNotEmpty()) {
                        IconButton(onClick = onClearAll) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Reset data usage")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (usage.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.DataUsage, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("No usage recorded yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Approximate transfer size is estimated per website as pages finish loading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Estimated total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(formatBytes(totalBytes), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("Across ${usage.size} site(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                items(usage, key = { it.host }) { item ->
                    val combined = item.bytesReceived + item.bytesSent
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.host, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(formatBytes(combined), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            LinearProgressIndicator(
                                progress = { (combined.toFloat() / maxHostBytes.toFloat()).coerceIn(0.02f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            )
                            Text("${item.requestCount} resource requests (approx.)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomToolbarScreen(
    currentButtons: List<ToolbarAction>,
    onSaveButtons: (List<ToolbarAction>) -> Unit,
    onResetDefault: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    val available = remember(currentButtons) {
        ToolbarAction.entries.filterNot { it in currentButtons }
    }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.customToolbar,
                subtitle = "${currentButtons.size} active buttons (max 6)",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onResetDefault) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = strings.resetDefault)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text("Active toolbar order", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            itemsIndexed(currentButtons, key = { idx, it -> "${it.name}_$idx" }) { index, action ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${index + 1}.", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(24.dp))
                        Text(action.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                val mutable = currentButtons.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index - 1, item)
                                onSaveButtons(mutable)
                            }
                        ) {
                            Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up")
                        }
                        IconButton(
                            enabled = index < currentButtons.lastIndex,
                            onClick = {
                                val mutable = currentButtons.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index + 1, item)
                                onSaveButtons(mutable)
                            }
                        ) {
                            Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down")
                        }
                        IconButton(
                            enabled = currentButtons.size > 1,
                            onClick = {
                                onSaveButtons(currentButtons.filterIndexed { i, _ -> i != index })
                            }
                        ) {
                            Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = "Remove button", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text("Available buttons", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            items(available, key = { it.name }) { action ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(action.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(
                            enabled = currentButtons.size < 6,
                            onClick = { onSaveButtons(currentButtons + action) }
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add ${action.label}")
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onSaveButtons(DEFAULT_TOOLBAR_BUTTONS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.resetDefault)
                }
            }
        }
    }
}

@Composable
fun GesturesSettingsScreen(
    settings: NovaSettings,
    onUpdateSettings: ((NovaSettings) -> NovaSettings) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.gesturesAndShortcuts,
                subtitle = "Edge swipes & quick shortcuts",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Gesture, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable edge swipe gestures", style = MaterialTheme.typography.titleSmall)
                            Text("Swipe inward from left/right screen edges while browsing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.swipeBackForwardEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(swipeBackForwardEnabled = v) } }
                        )
                    }
                }
            }
            item {
                GestureActionPickerCard(
                    title = "Swipe from left edge",
                    current = settings.gestureLeftAction,
                    onSelect = { act -> onUpdateSettings { it.copy(gestureLeftAction = act) } }
                )
            }
            item {
                GestureActionPickerCard(
                    title = "Swipe from right edge",
                    current = settings.gestureRightAction,
                    onSelect = { act -> onUpdateSettings { it.copy(gestureRightAction = act) } }
                )
            }
            item {
                GestureActionPickerCard(
                    title = "Long-press toolbar home button",
                    current = settings.gestureLongPressAction,
                    onSelect = { act -> onUpdateSettings { it.copy(gestureLongPressAction = act) } }
                )
            }
        }
    }
}

@Composable
private fun GestureActionPickerCard(
    title: String,
    current: GestureShortcutAction,
    onSelect: (GestureShortcutAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(current.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Box {
                OutlinedButton(onClick = { expanded = true }) { Text("Change") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    GestureShortcutAction.entries.forEach { act ->
                        DropdownMenuItem(
                            text = { Text(act.label) },
                            onClick = {
                                onSelect(act)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.2f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
