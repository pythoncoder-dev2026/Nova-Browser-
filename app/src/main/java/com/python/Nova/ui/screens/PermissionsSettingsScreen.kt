package com.python.Nova.ui.screens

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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.model.AppPermissionItemState
import com.python.Nova.model.AppPermissionKind
import com.python.Nova.model.AppPermissionStatus
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.components.permissionIcon
import com.python.Nova.ui.theme.NovaDanger
import com.python.Nova.ui.theme.NovaEmerald

@Composable
fun PermissionsSettingsScreen(
    items: List<AppPermissionItemState>,
    isHindi: Boolean,
    onRefresh: () -> Unit,
    onRequestPermission: (AppPermissionKind) -> Unit,
    onOpenSystemSettings: (AppPermissionKind) -> Unit,
    onOpenSiteSettings: () -> Unit,
    onPickDownloadFolder: () -> Unit,
    onResetDownloadFolder: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = if (isHindi) "अनुमतियाँ" else "Permissions",
                subtitle = if (isHindi) "वास्तविक Android अनुमति स्थिति" else "Live Android permission status",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("permissions_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = if (isHindi) "स्थिति ताज़ा करें" else "Refresh status"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = if (isHindi) {
                                "Nova Browser कोई भी अनुमति चुपचाप या ऐप खुलते ही नहीं मांगता। हर अनुमति की वास्तविक स्थिति यहाँ दिखाई जाती है और आप उसे कभी भी बदल या हटा सकते हैं।"
                            } else {
                                "Nova Browser never asks for permissions silently or on app start. Every row reflects the live Android status and lets you allow, manage, or revoke access."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            items(items, key = { it.kind.name }) { item ->
                PermissionStatusCard(
                    item = item,
                    isHindi = isHindi,
                    onRequest = { onRequestPermission(item.kind) },
                    onOpenSystemSettings = { onOpenSystemSettings(item.kind) },
                    onOpenSiteSettings = onOpenSiteSettings,
                    onPickFolder = onPickDownloadFolder,
                    onResetFolder = onResetDownloadFolder
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    item: AppPermissionItemState,
    isHindi: Boolean,
    onRequest: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onOpenSiteSettings: () -> Unit,
    onPickFolder: () -> Unit,
    onResetFolder: () -> Unit
) {
    val (statusText, statusColor) = when (item.status) {
        AppPermissionStatus.GRANTED -> (if (isHindi) "अनुमत" else "Granted") to NovaEmerald
        AppPermissionStatus.DENIED -> (if (isHindi) "अस्वीकृत" else "Denied") to NovaDanger
        AppPermissionStatus.PERMANENTLY_DENIED -> (if (isHindi) "सेटिंग्स में बंद" else "Blocked in Settings") to NovaDanger
        AppPermissionStatus.NOT_REQUESTED -> (if (isHindi) "अभी नहीं पूछा" else "Not requested") to MaterialTheme.colorScheme.onSurfaceVariant
        AppPermissionStatus.ZERO_PERMISSION -> (if (isHindi) "बिना अनुमति" else "Zero-permission") to MaterialTheme.colorScheme.primary
        AppPermissionStatus.NOT_USED -> (if (isHindi) "उपयोग नहीं" else "Not used") to MaterialTheme.colorScheme.onSurfaceVariant
        AppPermissionStatus.UNAVAILABLE -> (if (isHindi) "उपलब्ध नहीं" else "Unavailable") to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("perm_card_${item.kind.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = permissionIcon(item.kind),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title(isHindi),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.detail.isNotBlank()) {
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusBadge(text = statusText, color = statusColor)
            }

            Text(
                text = item.summary(isHindi),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Action row tailored to each permission's real Android control path
            when {
                item.isFolderPicker -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onPickFolder,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isHindi) "फ़ोल्डर चुनें" else "Choose folder", maxLines = 1)
                        }
                        if (item.status == AppPermissionStatus.GRANTED || item.status == AppPermissionStatus.DENIED) {
                            TextButton(onClick = onResetFolder) {
                                Text(if (isHindi) "हटाएं" else "Revoke")
                            }
                        }
                    }
                }
                item.opensSiteSettings -> {
                    OutlinedButton(
                        onClick = onOpenSiteSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "साइट सेटिंग्स में प्रबंधित करें" else "Manage in Site settings")
                    }
                }
                item.status == AppPermissionStatus.NOT_USED || item.status == AppPermissionStatus.ZERO_PERMISSION -> {
                    // No Android permission to grant or revoke.
                }
                item.status == AppPermissionStatus.GRANTED && item.opensSystemSettings -> {
                    OutlinedButton(
                        onClick = onOpenSystemSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (item.kind == AppPermissionKind.BIOMETRICS) {
                                if (isHindi) "बायोमेट्रिक सेटिंग्स" else "Biometric settings"
                            } else {
                                if (isHindi) "प्रबंधित करें / हटाएं" else "Manage / Revoke"
                            }
                        )
                    }
                }
                item.canRequestDirectly &&
                    (item.status == AppPermissionStatus.NOT_REQUESTED || item.status == AppPermissionStatus.DENIED) -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onRequest,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isHindi) "अनुमति दें" else "Allow")
                        }
                        OutlinedButton(
                            onClick = onOpenSystemSettings,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isHindi) "सेटिंग्स" else "Settings")
                        }
                    }
                }
                item.opensSystemSettings -> {
                    Button(
                        onClick = onOpenSystemSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (item.kind == AppPermissionKind.VPN) {
                                if (isHindi) "अनुमति दें / प्रबंधित करें" else "Allow / Manage"
                            } else {
                                if (isHindi) "Android सेटिंग्स खोलें" else "Open Android Settings"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
