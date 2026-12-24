package com.python.Nova.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.data.db.PasswordEntryEntity
import com.python.Nova.security.CryptoHelper
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.LocalNovaStrings
import com.python.Nova.ui.theme.NovaEmerald

@Composable
fun PasswordManagerScreen(
    isUnlocked: Boolean,
    passwords: List<PasswordEntryEntity>,
    currentPageUrl: String,
    isCurrentTabIncognito: Boolean,
    onRequestUnlock: () -> Unit,
    onSavePassword: (origin: String, username: String, password: String, title: String) -> Unit,
    onUpdatePassword: (entry: PasswordEntryEntity, username: String, newPassword: String, title: String) -> Unit,
    onDeletePassword: (PasswordEntryEntity) -> Unit,
    onAutofillEntry: (PasswordEntryEntity) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<PasswordEntryEntity?>(null) }
    var revealedIds by remember { mutableStateOf(setOf<Long>()) }

    val exactCurrentOrigin = remember(currentPageUrl) {
        CryptoHelper.extractExactHttpsOrigin(currentPageUrl)
    }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.passwords,
                subtitle = if (isUnlocked) "${passwords.size} Keystore-encrypted" else "Biometric lock active",
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (isUnlocked) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_password_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add password")
                }
            }
        }
    ) { innerPadding ->
        if (!isUnlocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(strings.passwords, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Passwords are encrypted with Android Keystore AES-256-GCM and autofilled only on the exact matching HTTPS origin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onRequestUnlock,
                        modifier = Modifier.testTag("unlock_passwords_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.unlock)
                    }
                }
            }
        } else {
            val filtered = remember(passwords, search) {
                if (search.isBlank()) passwords
                else passwords.filter {
                    it.origin.contains(search, ignoreCase = true) ||
                        it.username.contains(search, ignoreCase = true) ||
                        it.title.contains(search, ignoreCase = true)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search saved logins") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
                if (isCurrentTabIncognito) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = strings.neverSaveIncognitoNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("No saved passwords", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Sign in on any HTTPS site or tap + to add one manually.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            val isRevealed = entry.id in revealedIds
                            val exactMatch = exactCurrentOrigin != null && exactCurrentOrigin == entry.origin
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.VerifiedUser,
                                            contentDescription = "Exact HTTPS origin",
                                            tint = NovaEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title.ifBlank { entry.host },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = entry.origin,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (exactMatch) {
                                            OutlinedButton(
                                                onClick = { onAutofillEntry(entry) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Fill")
                                            }
                                        }
                                    }

                                    Text(
                                        text = "User: ${entry.username.ifBlank { "(none)" }}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    val displayPass = if (isRevealed) {
                                        CryptoHelper.decryptPassword(entry.encryptedPassword, entry.iv)
                                            .getOrDefault("Decryption failed")
                                    } else "••••••••••••"
                                    Text(
                                        text = displayPass,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = if (isRevealed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = {
                                            revealedIds = if (isRevealed) revealedIds - entry.id else revealedIds + entry.id
                                        }) {
                                            Icon(
                                                if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (isRevealed) "Hide password" else "Show password"
                                            )
                                        }
                                        IconButton(onClick = {
                                            val plain = CryptoHelper.decryptPassword(entry.encryptedPassword, entry.iv).getOrNull()
                                            if (plain != null) {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("Nova Password", plain))
                                                onMessage("Password copied to clipboard.")
                                            } else {
                                                onMessage("Unable to decrypt password.")
                                            }
                                        }) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy password")
                                        }
                                        IconButton(onClick = { editingEntry = entry }) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Edit password")
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(onClick = { onDeletePassword(entry) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete password", tint = MaterialTheme.colorScheme.error)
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

    if (showAddDialog) {
        PasswordEditDialog(
            title = "Add HTTPS password",
            initialOrigin = exactCurrentOrigin ?: "https://",
            initialUsername = "",
            initialPassword = "",
            initialLabel = "",
            originEditable = true,
            onDismiss = { showAddDialog = false },
            onSave = { origin, user, pass, label ->
                val normalized = CryptoHelper.extractExactHttpsOrigin(origin)
                if (normalized == null) {
                    onMessage("Only valid https:// origins are allowed.")
                } else {
                    onSavePassword(normalized, user, pass, label)
                    showAddDialog = false
                }
            }
        )
    }

    editingEntry?.let { entry ->
        val decrypted = remember(entry.id) {
            CryptoHelper.decryptPassword(entry.encryptedPassword, entry.iv).getOrDefault("")
        }
        PasswordEditDialog(
            title = "Edit password",
            initialOrigin = entry.origin,
            initialUsername = entry.username,
            initialPassword = decrypted,
            initialLabel = entry.title,
            originEditable = false,
            onDismiss = { editingEntry = null },
            onSave = { _, user, pass, label ->
                onUpdatePassword(entry, user, pass, label)
                editingEntry = null
            }
        )
    }
}

@Composable
private fun PasswordEditDialog(
    title: String,
    initialOrigin: String,
    initialUsername: String,
    initialPassword: String,
    initialLabel: String,
    originEditable: Boolean,
    onDismiss: () -> Unit,
    onSave: (origin: String, username: String, password: String, label: String) -> Unit
) {
    var origin by remember { mutableStateOf(initialOrigin) }
    var label by remember { mutableStateOf(initialLabel) }
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf(initialPassword) }
    var showPass by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = origin,
                    onValueChange = { origin = it },
                    enabled = originEditable,
                    label = { Text("HTTPS Origin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username / Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                if (showPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(origin.trim(), username.trim(), password, label.trim()) },
                enabled = password.isNotEmpty() && origin.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
