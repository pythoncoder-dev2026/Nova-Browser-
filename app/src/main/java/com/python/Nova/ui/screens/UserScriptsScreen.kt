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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.data.db.UserScriptEntity
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.NovaAmber

@Composable
fun UserScriptsScreen(
    scriptsEnabled: Boolean,
    scripts: List<UserScriptEntity>,
    onToggleGlobal: (Boolean) -> Unit,
    onAddScript: (name: String, pattern: String, code: String) -> Unit,
    onUpdateScript: (UserScriptEntity) -> Unit,
    onDeleteScript: (UserScriptEntity) -> Unit,
    onBack: () -> Unit
) {
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<UserScriptEntity?>(null) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "User Scripts",
                subtitle = "${scripts.count { it.enabled }} active • sandboxed JS",
                onBack = onBack,
                actions = {
                    Switch(
                        checked = scriptsEnabled,
                        onCheckedChange = onToggleGlobal,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showEditor = true },
                modifier = Modifier.navigationBarsPadding()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add user script")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NovaAmber.copy(alpha = 0.14f)),
                    border = BorderStroke(0.8.dp, NovaAmber.copy(alpha = 0.6f))
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = NovaAmber, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Security notice", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Only enable scripts you trust. Scripts run inside the web page sandbox with zero access to privileged Android native bridges.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (scripts.isEmpty()) {
                item {
                    Text(
                        "No user scripts added. Tap + to create a custom script with a URL match pattern such as https://*.example.com/*",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp)
                    )
                }
            }

            items(scripts, key = { it.id }) { script ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(script.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    script.matchPattern,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = script.enabled,
                                onCheckedChange = { onUpdateScript(script.copy(enabled = it)) }
                            )
                        }
                        Text(
                            script.scriptCode,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { editing = script; showEditor = true }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit script", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteScript(script) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete script", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
        var pattern by remember(editing) { mutableStateOf(editing?.matchPattern ?: "https://*/*") }
        var code by remember(editing) { mutableStateOf(editing?.scriptCode.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing == null) "New User Script" else "Edit User Script") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = pattern, onValueChange = { pattern = it }, label = { Text("URL Match Pattern") }, singleLine = true)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("JavaScript (no native bridge)") },
                        minLines = 5,
                        maxLines = 8
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && code.isNotBlank()) {
                        val existing = editing
                        if (existing == null) onAddScript(name.trim(), pattern.trim().ifBlank { "*://*/*" }, code)
                        else onUpdateScript(existing.copy(name = name.trim(), matchPattern = pattern.trim(), scriptCode = code))
                        showEditor = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
        )
    }
}
