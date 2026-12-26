package com.python.Nova.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.R
import com.python.Nova.browser.UrlUtils
import com.python.Nova.data.db.TabGroupEntity
import com.python.Nova.model.BrowserTab
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.ui.components.SubScreenScaffoldHeader

@Composable
fun TabSwitcherScreen(
    tabs: List<BrowserTab>,
    activeTabId: String,
    groups: List<TabGroupEntity>,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (isIncognito: Boolean, groupId: Long?) -> Unit,
    onCloseAllIncognito: () -> Unit,
    onCreateGroup: (String, Long) -> Unit,
    onAssignGroup: (tabId: String, groupId: Long?) -> Unit,
    onBack: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf<String>("ALL") }
    var showCreateGroup by remember { mutableStateOf(false) }

    val filtered = when {
        selectedFilter == "ALL" -> tabs.filter { !it.isIncognito }
        selectedFilter == "INCOGNITO" -> tabs.filter { it.isIncognito }
        else -> {
            val gid = selectedFilter.removePrefix("GRP_").toLongOrNull()
            tabs.filter { it.groupId == gid }
        }
    }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Tabs (${tabs.size})",
                subtitle = "${tabs.count { it.isIncognito }} incognito",
                onBack = onBack,
                actions = {
                    if (selectedFilter == "INCOGNITO" && tabs.any { it.isIncognito }) {
                        IconButton(onClick = onCloseAllIncognito) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Close all incognito tabs")
                        }
                    }
                    IconButton(onClick = { showCreateGroup = true }) {
                        Icon(Icons.Outlined.CreateNewFolder, contentDescription = "New tab group")
                    }
                    IconButton(onClick = { onNewTab(true, null) }) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = "New incognito tab")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val gid = selectedFilter.removePrefix("GRP_").toLongOrNull()
                    onNewTab(selectedFilter == "INCOGNITO", gid)
                },
                modifier = Modifier.navigationBarsPadding().testTag("new_tab_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New tab")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == "ALL",
                        onClick = { selectedFilter = "ALL" },
                        label = { Text("Normal (${tabs.count { !it.isIncognito }})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "INCOGNITO",
                        onClick = { selectedFilter = "INCOGNITO" },
                        label = { Text("Incognito (${tabs.count { it.isIncognito }})") },
                        leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                items(groups, key = { it.id }) { g ->
                    FilterChip(
                        selected = selectedFilter == "GRP_${g.id}",
                        onClick = { selectedFilter = "GRP_${g.id}" },
                        label = { Text(g.name) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (selectedFilter == "INCOGNITO") "No incognito tabs open" else "No tabs in this group",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { tab ->
                        val isActive = tab.id == activeTabId
                        Card(
                            onClick = { onSelectTab(tab.id) },
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(
                                width = if (isActive) 2.dp else 0.8.dp,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Title row with close button
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 0.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (tab.isIncognito) Icons.Rounded.VisibilityOff else Icons.Outlined.Public,
                                        contentDescription = null,
                                        tint = if (tab.isIncognito) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = tab.title.ifBlank { UrlUtils.displayHost(tab.url) },
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onCloseTab(tab.id) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close tab", modifier = Modifier.size(18.dp))
                                    }
                                }
                                // Preview area
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.9f)
                                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.background),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        tab.preview != null -> Image(
                                            bitmap = tab.preview.asImageBitmap(),
                                            contentDescription = tab.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        tab.url == NOVA_HOME_URL -> Image(
                                            painter = painterResource(R.drawable.nova_app_logo),
                                            contentDescription = "New Tab",
                                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                        )
                                        else -> Text(
                                            text = UrlUtils.displayHost(tab.url),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                    if (tab.isSleeping) {
                                        androidx.compose.material3.Surface(
                                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                                        ) {
                                            Text(
                                                text = "Sleeping • Tap to restore",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (tab.isPlayingAudio) {
                                        androidx.compose.material3.Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                                        ) {
                                            Text(
                                                text = "♪ Playing audio",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (groups.isNotEmpty()) {
                                    val assigned = groups.firstOrNull { it.id == tab.groupId }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val nextGroup = if (assigned == null) groups.first().id else {
                                                    val idx = groups.indexOfFirst { it.id == assigned.id }
                                                    if (idx + 1 < groups.size) groups[idx + 1].id else null
                                                }
                                                onAssignGroup(tab.id, nextGroup)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = assigned?.name ?: "Assign group",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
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

    if (showCreateGroup) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateGroup = false },
            title = { Text("New Tab Group") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Group name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) onCreateGroup(name.trim(), 0xFF38D4F5)
                    showCreateGroup = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroup = false }) { Text("Cancel") }
            }
        )
    }
}
