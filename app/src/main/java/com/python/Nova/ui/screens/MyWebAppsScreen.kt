package com.python.Nova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Html
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.python.Nova.browser.UrlUtils
import com.python.Nova.model.WEB_APP_ICON_COLORS
import com.python.Nova.model.WEB_APP_ICON_EMOJIS
import com.python.Nova.model.WebAppEntry
import com.python.Nova.model.WebAppFileInfo
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.NovaDanger
import kotlinx.coroutines.launch

@Composable
fun MyWebAppsScreen(
    apps: List<WebAppEntry>,
    pendingDraft: WebAppEntry?,
    isHindi: Boolean,
    onImportHtmlClick: () -> Unit,
    onImportZipClick: () -> Unit,
    onCreateFromPastedHtml: (html: String, name: String, iconEmoji: String, iconColorArgb: Long, runImmediately: Boolean) -> Unit,
    onSaveDraft: (draft: WebAppEntry, name: String, iconEmoji: String, iconColorArgb: Long, runAfterSave: Boolean) -> Unit,
    onRunDraftWithoutSaving: (WebAppEntry) -> Unit,
    onDiscardDraft: (WebAppEntry) -> Unit,
    onRunApp: (WebAppEntry) -> Unit,
    onRenameApp: (WebAppEntry, String, String, Long) -> Unit,
    onDuplicateApp: (WebAppEntry) -> Unit,
    onReplaceAppHtml: (WebAppEntry) -> Unit,
    onReplaceAppZip: (WebAppEntry) -> Unit,
    onExportAppZip: (WebAppEntry) -> Unit,
    onAddToSpeedDial: (WebAppEntry) -> Unit,
    onAddToHomeScreen: (WebAppEntry) -> Unit,
    onDeleteApp: (WebAppEntry) -> Unit,
    onListFiles: suspend (String) -> List<WebAppFileInfo>,
    onReadFile: suspend (String, String) -> Result<String>,
    onSaveFile: suspend (String, String, String) -> Result<WebAppEntry>,
    onBack: () -> Unit
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<WebAppEntry?>(null) }
    var renamingApp by remember { mutableStateOf<WebAppEntry?>(null) }
    var deletingApp by remember { mutableStateOf<WebAppEntry?>(null) }
    var replacingApp by remember { mutableStateOf<WebAppEntry?>(null) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = if (isHindi) "मेरे वेब ऐप्स" else "My Web Apps",
                subtitle = if (isHindi) {
                    "${apps.size} सहेजे गए • ऑफ़लाइन व सुरक्षित अलग origin"
                } else {
                    "${apps.size} saved • Offline & isolated HTTPS origins"
                },
                onBack = onBack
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
            // Import bar: .html file, .zip site, or paste HTML code
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isHindi) "नया वेब ऐप जोड़ें" else "Import Web App",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ImportActionButton(
                                icon = Icons.Outlined.Html,
                                label = if (isHindi) ".html फ़ाइल" else ".html file",
                                onClick = onImportHtmlClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("webapp_import_html")
                            )
                            ImportActionButton(
                                icon = Icons.Outlined.FolderZip,
                                label = if (isHindi) ".zip साइट" else ".zip site",
                                onClick = onImportZipClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("webapp_import_zip")
                            )
                            ImportActionButton(
                                icon = Icons.Outlined.Code,
                                label = if (isHindi) "HTML पेस्ट" else "Paste HTML",
                                onClick = { showPasteDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("webapp_paste_html")
                            )
                        }
                        Text(
                            text = if (isHindi) {
                                "हर ऐप अपने अलग HTTPS पते (https://<id>.webapps.invalid/) पर चलता है ताकि स्थानीय फ़ाइलें ऑफ़लाइन चलें और डेटा एक-दूसरे से अलग रहे।"
                            } else {
                                "Each app runs on its own isolated HTTPS origin (https://<id>.webapps.invalid/) so local files work offline, localStorage stays private, and no JS bridge or file access is exposed."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (apps.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                text = if (isHindi) "अभी कोई वेब ऐप सहेजा नहीं गया" else "No saved web apps yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isHindi) {
                                    ".html, .zip वेबसाइट इम्पोर्ट करें या HTML कोड पेस्ट करके तुरंत चलाएं या सहेजें।"
                                } else {
                                    "Import an .html file, a .zip website (with index.html, CSS, JS, images), or paste HTML code to run and save it."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(apps, key = { it.id }) { app ->
                    WebAppCard(
                        app = app,
                        isHindi = isHindi,
                        onRun = { onRunApp(app) },
                        onRename = { renamingApp = app },
                        onEditCode = { editingApp = app },
                        onReplace = { replacingApp = app },
                        onDuplicate = { onDuplicateApp(app) },
                        onExport = { onExportAppZip(app) },
                        onAddSpeedDial = { onAddToSpeedDial(app) },
                        onAddHomeScreen = { onAddToHomeScreen(app) },
                        onDelete = { deletingApp = app }
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // Draft Save / Run dialog after importing .html or .zip
    pendingDraft?.let { draft ->
        SaveDraftDialog(
            draft = draft,
            isHindi = isHindi,
            onRunOnly = { onRunDraftWithoutSaving(draft) },
            onSave = { name, emoji, color, runAfter ->
                onSaveDraft(draft, name, emoji, color, runAfter)
            },
            onCancel = { onDiscardDraft(draft) }
        )
    }

    // Paste HTML dialog (supports both Run & Save)
    if (showPasteDialog) {
        PasteHtmlDialog(
            isHindi = isHindi,
            onRun = { html, name, emoji, color ->
                showPasteDialog = false
                onCreateFromPastedHtml(html, name, emoji, color, true)
            },
            onSave = { html, name, emoji, color ->
                showPasteDialog = false
                onCreateFromPastedHtml(html, name, emoji, color, false)
            },
            onDismiss = { showPasteDialog = false }
        )
    }

    // Rename & Icon dialog
    renamingApp?.let { app ->
        RenameIconDialog(
            app = app,
            isHindi = isHindi,
            onSave = { name, emoji, color ->
                onRenameApp(app, name, emoji, color)
                renamingApp = null
            },
            onDismiss = { renamingApp = null }
        )
    }

    // Replace file chooser dialog
    replacingApp?.let { app ->
        AlertDialog(
            onDismissRequest = { replacingApp = null },
            title = { Text(if (isHindi) "फ़ाइल बदलें" else "Replace app files") },
            text = {
                Text(
                    if (isHindi) {
                        "\"${app.name}\" की फ़ाइलें नई .html या .zip फ़ाइल से बदलें। इसका Origin और सहेजा गया डेटा सुरक्षित रहेगा।"
                    } else {
                        "Replace the files for \"${app.name}\" using a new .html file or .zip archive. Its isolated origin and localStorage remain intact."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = app
                    replacingApp = null
                    onReplaceAppZip(target)
                }) {
                    Text(".zip")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { replacingApp = null }) {
                        Text(if (isHindi) "रद्द करें" else "Cancel")
                    }
                    OutlinedButton(onClick = {
                        val target = app
                        replacingApp = null
                        onReplaceAppHtml(target)
                    }) {
                        Text(".html")
                    }
                }
            }
        )
    }

    // Delete confirmation dialog
    deletingApp?.let { app ->
        AlertDialog(
            onDismissRequest = { deletingApp = null },
            icon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = NovaDanger) },
            title = { Text(if (isHindi) "वेब ऐप हटाएं?" else "Delete web app?") },
            text = {
                Text(
                    if (isHindi) {
                        "\"${app.name}\" की सभी फ़ाइलें, localStorage, कुकीज़ और साइट अनुमतियाँ हमेशा के लिए हट जाएंगी।"
                    } else {
                        "This permanently deletes \"${app.name}\", all its files, localStorage, cookies, IndexedDB data, and saved permissions for ${app.host}."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = app
                        deletingApp = null
                        onDeleteApp(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NovaDanger)
                ) {
                    Text(if (isHindi) "हटाएं" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingApp = null }) {
                    Text(if (isHindi) "रद्द करें" else "Cancel")
                }
            }
        )
    }

    // Built-in multi-file Code Editor dialog
    editingApp?.let { app ->
        WebAppCodeEditorDialog(
            app = app,
            isHindi = isHindi,
            onListFiles = onListFiles,
            onReadFile = onReadFile,
            onSaveFile = onSaveFile,
            onRun = {
                editingApp = null
                onRunApp(app)
            },
            onDismiss = { editingApp = null }
        )
    }
}

@Composable
private fun ImportActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WebAppCard(
    app: WebAppEntry,
    isHindi: Boolean,
    onRun: () -> Unit,
    onRename: () -> Unit,
    onEditCode: () -> Unit,
    onReplace: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onAddSpeedDial: () -> Unit,
    onAddHomeScreen: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("webapp_card_${app.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onRun)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(app.iconColorArgb)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = app.iconEmoji, fontSize = 24.sp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.host,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${app.fileCount} ${if (app.fileCount == 1) "file" else "files"} • ${UrlUtils.formatBytes(app.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRun,
                modifier = Modifier.testTag("webapp_run_${app.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = if (isHindi) "चलाएं" else "Run",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("webapp_menu_${app.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = if (isHindi) "विकल्प" else "More options"
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "चलाएं" else "Run") },
                        leadingIcon = { Icon(Icons.Outlined.PlayArrow, null) },
                        onClick = { menuExpanded = false; onRun() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "नाम / आइकन बदलें" else "Rename & icon") },
                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "कोड संपादित करें" else "Edit code") },
                        leadingIcon = { Icon(Icons.Outlined.Code, null) },
                        onClick = { menuExpanded = false; onEditCode() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "फ़ाइल बदलें" else "Replace file") },
                        leadingIcon = { Icon(Icons.Outlined.SwapHoriz, null) },
                        onClick = { menuExpanded = false; onReplace() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "डुप्लिकेट करें" else "Duplicate") },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                        onClick = { menuExpanded = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "ZIP एक्सपोर्ट करें" else "Export (.zip)") },
                        leadingIcon = { Icon(Icons.Outlined.FileUpload, null) },
                        onClick = { menuExpanded = false; onExport() }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "स्पीड डायल में जोड़ें" else "Add to speed dial") },
                        leadingIcon = { Icon(Icons.Outlined.Speed, null) },
                        onClick = { menuExpanded = false; onAddSpeedDial() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "होम स्क्रीन पर जोड़ें" else "Add to phone home screen") },
                        leadingIcon = { Icon(Icons.Outlined.AddToHomeScreen, null) },
                        onClick = { menuExpanded = false; onAddHomeScreen() }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(if (isHindi) "हटाएं" else "Delete", color = NovaDanger) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = NovaDanger) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun IconPickerRow(
    selectedEmoji: String,
    selectedColorArgb: Long,
    onEmojiSelect: (String) -> Unit,
    onColorSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WEB_APP_ICON_EMOJIS.forEach { emoji ->
                val selected = emoji == selectedEmoji
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) Color(selectedColorArgb).copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            width = if (selected) 2.dp else 0.dp,
                            color = if (selected) Color(selectedColorArgb) else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onEmojiSelect(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(emoji, fontSize = 20.sp)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WEB_APP_ICON_COLORS.forEach { argb ->
                val selected = argb == selectedColorArgb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 2.5.dp else 0.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                            shape = CircleShape
                        )
                        .clickable { onColorSelect(argb) }
                )
            }
        }
    }
}

@Composable
private fun SaveDraftDialog(
    draft: WebAppEntry,
    isHindi: Boolean,
    onRunOnly: () -> Unit,
    onSave: (name: String, emoji: String, color: Long, runAfter: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember(draft.id) { mutableStateOf(draft.name) }
    var emoji by remember(draft.id) { mutableStateOf(draft.iconEmoji) }
    var colorArgb by remember(draft.id) { mutableLongStateOf(draft.iconColorArgb) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (isHindi) "वेब ऐप सहेजें या चलाएं" else "Save or Run Web App") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${draft.fileCount} ${if (draft.fileCount == 1) "file" else "files"} • ${UrlUtils.formatBytes(draft.totalBytes)} • ${draft.entryFile}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text(if (isHindi) "ऐप का नाम" else "App name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IconPickerRow(
                    selectedEmoji = emoji,
                    selectedColorArgb = colorArgb,
                    onEmojiSelect = { emoji = it },
                    onColorSelect = { colorArgb = it }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name.ifBlank { draft.name }, emoji, colorArgb, true) }) {
                Text(if (isHindi) "सहेजें व चलाएं" else "Save & Run")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCancel) {
                    Text(if (isHindi) "रद्द करें" else "Cancel")
                }
                OutlinedButton(onClick = onRunOnly) {
                    Text(if (isHindi) "चलाएं" else "Run")
                }
                TextButton(onClick = { onSave(name.ifBlank { draft.name }, emoji, colorArgb, false) }) {
                    Text(if (isHindi) "सहेजें" else "Save")
                }
            }
        }
    )
}

@Composable
private fun PasteHtmlDialog(
    isHindi: Boolean,
    onRun: (html: String, name: String, emoji: String, color: Long) -> Unit,
    onSave: (html: String, name: String, emoji: String, color: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("My HTML App") }
    var emoji by remember { mutableStateOf("⚡") }
    var colorArgb by remember { mutableLongStateOf(WEB_APP_ICON_COLORS.first()) }
    var code by remember {
        mutableStateOf(
            """<!doctype html>
<html>
<head>
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <title>Hello Nova</title>
  <style>body{font-family:sans-serif;padding:24px}</style>
</head>
<body>
  <h1>Hello from My Web App</h1>
  <p>Works offline with isolated localStorage.</p>
</body>
</html>"""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "HTML कोड पेस्ट करें" else "Paste HTML Code") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text(if (isHindi) "ऐप का नाम" else "App name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IconPickerRow(
                    selectedEmoji = emoji,
                    selectedColorArgb = colorArgb,
                    onEmojiSelect = { emoji = it },
                    onColorSelect = { colorArgb = it }
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("HTML") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 300.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(code, name, emoji, colorArgb) },
                enabled = code.isNotBlank()
            ) {
                Text(if (isHindi) "सहेजें" else "Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(if (isHindi) "रद्द करें" else "Cancel")
                }
                OutlinedButton(
                    onClick = { onRun(code, name, emoji, colorArgb) },
                    enabled = code.isNotBlank()
                ) {
                    Text(if (isHindi) "चलाएं" else "Run")
                }
            }
        }
    )
}

@Composable
private fun RenameIconDialog(
    app: WebAppEntry,
    isHindi: Boolean,
    onSave: (String, String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(app.id) { mutableStateOf(app.name) }
    var emoji by remember(app.id) { mutableStateOf(app.iconEmoji) }
    var colorArgb by remember(app.id) { mutableLongStateOf(app.iconColorArgb) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "नाम और आइकन बदलें" else "Rename & Icon") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text(if (isHindi) "ऐप का नाम" else "App name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IconPickerRow(
                    selectedEmoji = emoji,
                    selectedColorArgb = colorArgb,
                    onEmojiSelect = { emoji = it },
                    onColorSelect = { colorArgb = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim(), emoji, colorArgb) },
                enabled = name.isNotBlank()
            ) {
                Text(if (isHindi) "सहेजें" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "रद्द करें" else "Cancel")
            }
        }
    )
}

@Composable
private fun WebAppCodeEditorDialog(
    app: WebAppEntry,
    isHindi: Boolean,
    onListFiles: suspend (String) -> List<WebAppFileInfo>,
    onReadFile: suspend (String, String) -> Result<String>,
    onSaveFile: suspend (String, String, String) -> Result<WebAppEntry>,
    onRun: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var files by remember(app.id) { mutableStateOf<List<WebAppFileInfo>>(emptyList()) }
    var selectedPath by remember(app.id) { mutableStateOf(app.entryFile.ifBlank { "index.html" }) }
    var code by remember(app.id) { mutableStateOf("") }
    var status by remember(app.id) { mutableStateOf<String?>(null) }
    var saving by remember(app.id) { mutableStateOf(false) }

    LaunchedEffect(app.id) {
        val loaded = onListFiles(app.id).filter { it.isEditableText }
        files = loaded
        val first = loaded.firstOrNull { it.relativePath.equals(app.entryFile, ignoreCase = true) }?.relativePath
            ?: loaded.firstOrNull()?.relativePath
            ?: app.entryFile.ifBlank { "index.html" }
        selectedPath = first
        onReadFile(app.id, first)
            .onSuccess { code = it }
            .onFailure { status = it.message }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${app.iconEmoji} ${app.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (files.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        files.forEach { f ->
                            FilterChip(
                                selected = f.relativePath == selectedPath,
                                onClick = {
                                    selectedPath = f.relativePath
                                    status = null
                                    scope.launch {
                                        onReadFile(app.id, f.relativePath)
                                            .onSuccess { code = it }
                                            .onFailure { status = it.message }
                                    }
                                },
                                label = { Text(f.relativePath, maxLines = 1) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = selectedPath,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 340.dp)
                )
                if (!status.isNullOrBlank()) {
                    Text(
                        text = status!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        onSaveFile(app.id, selectedPath, code)
                            .onSuccess { status = if (isHindi) "सहेजा गया।" else "Saved." }
                            .onFailure { status = it.message ?: "Save failed." }
                        saving = false
                    }
                }
            ) {
                Text(if (isHindi) "सहेजें" else "Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(if (isHindi) "बंद करें" else "Close")
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        onSaveFile(app.id, selectedPath, code)
                        onRun()
                    }
                }) {
                    Text(if (isHindi) "सहेजें व चलाएं" else "Run")
                }
            }
        }
    )
}
