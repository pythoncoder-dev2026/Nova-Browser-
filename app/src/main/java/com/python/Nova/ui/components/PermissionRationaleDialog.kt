package com.python.Nova.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.python.Nova.model.AppPermissionKind
import com.python.Nova.model.PermissionRationaleRequest

@Composable
fun PermissionRationaleDialog(
    request: PermissionRationaleRequest,
    isHindi: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = permissionIcon(request.kind),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = request.title(isHindi),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = request.message(isHindi),
                    style = MaterialTheme.typography.bodyMedium
                )
                val hint = request.settingsHint(isHindi)
                if (request.showDeniedGuide && hint.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (request.showDeniedGuide) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("rationale_open_settings_button")
                ) {
                    Text(if (isHindi) "सेटिंग्स खोलें" else "Open Settings")
                }
            } else {
                Button(
                    onClick = onAllow,
                    modifier = Modifier.testTag("rationale_allow_button")
                ) {
                    Text(if (isHindi) "अनुमति दें" else "Allow")
                }
            }
        },
        dismissButton = {
            if (request.showDeniedGuide) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("rationale_dismiss_button")
                ) {
                    Text(if (isHindi) "अभी नहीं" else "Not now")
                }
            } else {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("rationale_not_now_button")
                ) {
                    Text(if (isHindi) "अभी नहीं" else "Not now")
                }
            }
        }
    )
}

fun permissionIcon(kind: AppPermissionKind): ImageVector = when (kind) {
    AppPermissionKind.CAMERA -> Icons.Outlined.CameraAlt
    AppPermissionKind.MICROPHONE -> Icons.Outlined.Mic
    AppPermissionKind.LOCATION -> Icons.Outlined.LocationOn
    AppPermissionKind.NOTIFICATIONS -> Icons.Outlined.Notifications
    AppPermissionKind.PHOTOS_MEDIA -> Icons.Outlined.Apps
    AppPermissionKind.FILES_FOLDER -> Icons.Outlined.FolderOpen
    AppPermissionKind.BLUETOOTH_NEARBY -> Icons.Outlined.Biotech
    AppPermissionKind.LOCAL_NETWORK -> Icons.Outlined.Security
    AppPermissionKind.VPN -> Icons.Outlined.VpnLock
    AppPermissionKind.OVERLAY -> Icons.Outlined.PictureInPictureAlt
    AppPermissionKind.INSTALL_UPDATES -> Icons.Outlined.SystemUpdate
    AppPermissionKind.BIOMETRICS -> Icons.Outlined.Fingerprint
}
