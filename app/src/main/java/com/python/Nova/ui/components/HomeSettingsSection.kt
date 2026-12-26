package com.python.Nova.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.data.db.RssFeedEntity
import com.python.Nova.model.FeedDiscoveryResult
import com.python.Nova.model.HomeWidgetType
import com.python.Nova.model.RssConnectionState
import com.python.Nova.ui.theme.NovaDanger
import com.python.Nova.ui.theme.NovaEmerald
import kotlinx.coroutines.launch

@Composable
fun RssStatusDotRow(
    status: RssConnectionState,
    modifier: Modifier = Modifier
) {
    val (dotColor, labelText, textColor) = when (status) {
        is RssConnectionState.Connected -> Triple(
            NovaEmerald,
            "Connected",
            NovaEmerald
        )
        is RssConnectionState.Connecting -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            "Connecting…",
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        is RssConnectionState.Failed -> Triple(
            NovaDanger,
            status.reason,
            NovaDanger
        )
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = labelText,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun RssFeedListRow(
    feed: RssFeedEntity,
    status: RssConnectionState?,
    onTest: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    Icons.Outlined.RssFeed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(feed.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        feed.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onTest,
                    modifier = Modifier.testTag("test_rss_feed_${feed.id}")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Test feed", modifier = Modifier.size(18.dp))
                }
                Switch(checked = feed.enabled, onCheckedChange = onToggle)
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_rss_feed_${feed.id}")
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete feed", modifier = Modifier.size(18.dp))
                }
            }
            if (feed.enabled && status != null) {
                RssStatusDotRow(status = status, modifier = Modifier.padding(start = 26.dp, end = 8.dp))
            }
        }
    }
}

@Composable
fun AddRssFeedDialog(
    onDiscoverAndAdd: suspend (name: String, url: String) -> Result<FeedDiscoveryResult>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<RssConnectionState?>(null) }

    AlertDialog(
        onDismissRequest = { if (!testing) onDismiss() },
        title = { Text("Add RSS or Atom Feed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Paste a website URL or direct RSS/Atom link (HTTP or HTTPS). Hindi feeds are supported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        if (status is RssConnectionState.Failed) status = null
                    },
                    label = { Text("Website or feed URL") },
                    placeholder = { Text("example.com or https://site.com/rss") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("add_rss_url_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Feed name (optional)") },
                    placeholder = { Text("Auto-detected if left blank") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("add_rss_name_input")
                )
                status?.let { st ->
                    RssStatusDotRow(status = st, modifier = Modifier.padding(top = 2.dp))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !testing && url.isNotBlank(),
                onClick = {
                    scope.launch {
                        testing = true
                        status = RssConnectionState.Connecting
                        val res = onDiscoverAndAdd(name.trim(), url.trim())
                        testing = false
                        res.onSuccess {
                            status = RssConnectionState.Connected
                            onDismiss()
                        }.onFailure { err ->
                            status = RssConnectionState.Failed(err.message ?: "Connection failed")
                        }
                    }
                },
                modifier = Modifier.testTag("confirm_add_rss_button")
            ) {
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Connecting…")
                } else {
                    Text("Connect & Add")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !testing, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeWidgetsManagerSection(
    activeWidgets: List<HomeWidgetType>,
    onUpdateWidgets: (List<HomeWidgetType>) -> Unit
) {
    val availableToAdd = HomeWidgetType.entries.filter { it !in activeWidgets }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text(
            text = "Add widgets",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Choose and reorder widgets shown on the home page.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (activeWidgets.isEmpty()) {
            Text(
                text = "No widgets on home page. Tap a widget below to add it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            activeWidgets.forEachIndexed { index, widget ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${index + 1}. ${widget.displayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                val next = activeWidgets.toMutableList()
                                val item = next.removeAt(index)
                                next.add(index - 1, item)
                                onUpdateWidgets(next)
                            },
                            modifier = Modifier.testTag("widget_up_${widget.name}")
                        ) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "Move ${widget.displayName} up",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            enabled = index < activeWidgets.lastIndex,
                            onClick = {
                                val next = activeWidgets.toMutableList()
                                val item = next.removeAt(index)
                                next.add(index + 1, item)
                                onUpdateWidgets(next)
                            },
                            modifier = Modifier.testTag("widget_down_${widget.name}")
                        ) {
                            Icon(
                                Icons.Rounded.ArrowDownward,
                                contentDescription = "Move ${widget.displayName} down",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onUpdateWidgets(activeWidgets.filterNot { it == widget })
                            },
                            modifier = Modifier.testTag("widget_remove_${widget.name}")
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Remove ${widget.displayName}",
                                modifier = Modifier.size(18.dp),
                                tint = NovaDanger
                            )
                        }
                    }
                }
            }
        }

        if (availableToAdd.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                availableToAdd.forEach { widget ->
                    OutlinedButton(
                        onClick = { onUpdateWidgets(activeWidgets + widget) },
                        modifier = Modifier.testTag("widget_add_${widget.name}")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(widget.displayName)
                    }
                }
            }
        }
    }
}
