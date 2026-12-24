package com.python.Nova.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Output
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.data.db.VaultItemEntity
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.LocalNovaStrings
import java.text.DateFormat
import java.util.Date

@Composable
fun MediaVaultScreen(
    isUnlocked: Boolean,
    hasPinSet: Boolean,
    items: List<VaultItemEntity>,
    onBiometricUnlock: () -> Unit,
    onVerifyPin: (String) -> Boolean,
    onSetPin: (String) -> Unit,
    onImportFileClick: () -> Unit,
    onExportItem: (VaultItemEntity) -> Unit,
    onOpenPdfItem: (VaultItemEntity) -> Unit,
    onDeleteItem: (VaultItemEntity) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var showSetPinDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.mediaVault,
                subtitle = if (isUnlocked) "${items.size} encrypted files" else "Hidden AES-256-GCM folder",
                onBack = onBack,
                actions = {
                    if (isUnlocked) {
                        IconButton(onClick = { showSetPinDialog = true }) {
                            Icon(Icons.Outlined.Password, contentDescription = "Set or change vault PIN")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (isUnlocked) {
                FloatingActionButton(
                    onClick = onImportFileClick,
                    modifier = Modifier.testTag("vault_import_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Import file into vault")
                }
            }
        }
    ) { innerPadding ->
        if (!isUnlocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(strings.mediaVault, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Files moved into the vault are encrypted with Android Keystore AES-256-GCM and stored inside Nova's hidden internal directory.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (hasPinSet) {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                if (it.length <= 8 && it.all(Char::isDigit)) {
                                    pinInput = it
                                    pinError = null
                                }
                            },
                            label = { Text("Enter Vault PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            isError = pinError != null,
                            supportingText = pinError?.let { msg -> { Text(msg) } },
                            modifier = Modifier.fillMaxWidth(0.75f)
                        )
                        Button(
                            onClick = {
                                if (!onVerifyPin(pinInput)) {
                                    pinError = "Incorrect PIN"
                                } else {
                                    pinInput = ""
                                }
                            },
                            enabled = pinInput.length >= 4
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Unlock with PIN")
                        }
                    }

                    OutlinedButton(
                        onClick = onBiometricUnlock,
                        modifier = Modifier.testTag("vault_biometric_unlock")
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with Biometrics")
                    }
                }
            }
        } else if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.FolderSpecial, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Your vault is empty", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap + to encrypt a file from your device, or use \"Move to Vault\" on any completed item in Downloads.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(onClick = { showSetPinDialog = true }) {
                        Text(if (hasPinSet) "Change Vault PIN" else "Set Vault PIN")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val isPdf = item.mimeType.contains("pdf", ignoreCase = true) ||
                        item.originalFileName.endsWith(".pdf", ignoreCase = true)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.originalFileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${formatVaultSize(item.originalSizeBytes)} • ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.addedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isPdf) {
                                IconButton(onClick = { onOpenPdfItem(item) }) {
                                    Icon(Icons.Outlined.FileOpen, contentDescription = "Open encrypted PDF")
                                }
                            }
                            IconButton(onClick = { onExportItem(item) }) {
                                Icon(Icons.Outlined.Output, contentDescription = "Decrypt and export")
                            }
                            IconButton(onClick = { onDeleteItem(item) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete from vault", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSetPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showSetPinDialog = false },
            title = { Text(if (hasPinSet) "Change Vault PIN" else "Set Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { newPin = it; err = null } },
                        label = { Text("New PIN (4-8 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { confirmPin = it; err = null } },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = err != null,
                        supportingText = err?.let { m -> { Text(m) } }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        newPin.length < 4 -> err = "PIN must be at least 4 digits."
                        newPin != confirmPin -> err = "PINs do not match."
                        else -> {
                            onSetPin(newPin)
                            showSetPinDialog = false
                        }
                    }
                }) { Text("Save PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showSetPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun formatVaultSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
