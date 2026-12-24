package com.python.Nova.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.browser.UrlUtils
import com.python.Nova.data.db.SiteUserAgentEntity
import com.python.Nova.data.db.UserAgentEntity
import com.python.Nova.model.UserAgentPreset
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily

@Composable
fun UserAgentsScreen(
    globalUserAgentId: String,
    currentPageUrl: String,
    customUserAgents: List<UserAgentEntity>,
    siteRules: List<SiteUserAgentEntity>,
    onApplyGlobal: (id: String, label: String) -> Unit,
    onApplySite: (host: String, id: String, uaString: String, label: String) -> Unit,
    onDeleteSiteRule: (host: String) -> Unit,
    onAddCustom: (name: String, ua: String) -> Unit,
    onUpdateCustom: (UserAgentEntity) -> Unit,
    onDeleteCustom: (UserAgentEntity) -> Unit,
    onResetDefault: () -> Unit,
    onBack: () -> Unit
) {
    val currentHost = UrlUtils.extractHost(currentPageUrl)
    var showAddEdit by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<UserAgentEntity?>(null) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "User Agent",
                subtitle = if (currentHost != null) "Current site: $currentHost" else "Global & per-site rules",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onResetDefault) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset to default")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showAddEdit = true },
                modifier = Modifier.navigationBarsPadding()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add custom user agent")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Text("Presets", style = MaterialTheme.typography.titleMedium) }
            items(UserAgentPreset.entries, key = { it.id }) { preset ->
                val selected = globalUserAgentId == preset.id
                Card(
                    onClick = { onApplyGlobal(preset.id, preset.displayName) },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(preset.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (preset.userAgent.isNotBlank()) {
                            Text(
                                preset.userAgent,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text("System WebView default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (currentHost != null) {
                            OutlinedButton(
                                onClick = { onApplySite(currentHost, preset.id, preset.userAgent, preset.displayName) },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Use only on $currentHost", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (customUserAgents.isNotEmpty()) {
                item { Text("Custom User Agents", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
                items(customUserAgents, key = { it.id }) { ua ->
                    val cid = "custom_${ua.id}"
                    val selected = globalUserAgentId == cid
                    Card(
                        onClick = { onApplyGlobal(cid, ua.name) },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ua.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                IconButton(onClick = { editing = ua; showAddEdit = true }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit UA", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteCustom(ua) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete UA", modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(
                                ua.userAgent,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentHost != null) {
                                OutlinedButton(
                                    onClick = { onApplySite(currentHost, cid, ua.userAgent, ua.name) },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("Use only on $currentHost")
                                }
                            }
                        }
                    }
                }
            }

            if (siteRules.isNotEmpty()) {
                item { Text("Per-Site Overrides", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
                items(siteRules, key = { it.host }) { rule ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.host, style = MaterialTheme.typography.titleSmall)
                                Text(rule.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteSiteRule(rule.host) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove site rule", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddEdit) {
        var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
        var ua by remember(editing) { mutableStateOf(editing?.userAgent.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showAddEdit = false },
            title = { Text(if (editing == null) "Add Custom User Agent" else "Edit User Agent") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = ua, onValueChange = { ua = it }, label = { Text("User-Agent string") }, minLines = 3, maxLines = 5)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && ua.isNotBlank()) {
                        val existing = editing
                        if (existing == null) onAddCustom(name.trim(), ua.trim())
                        else onUpdateCustom(existing.copy(name = name.trim(), userAgent = ua.trim()))
                        showAddEdit = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddEdit = false }) { Text("Cancel") } }
        )
    }
}
