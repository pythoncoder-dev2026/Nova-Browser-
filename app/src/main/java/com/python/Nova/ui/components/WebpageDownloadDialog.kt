package com.python.Nova.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.python.Nova.download.WebpageDownloadState
import com.python.Nova.download.WebpageFormat

@Composable
fun WebpageDownloadDialog(
    state: WebpageDownloadState,
    onFileNameChange: (String) -> Unit,
    onFormatSelect: (WebpageFormat) -> Unit,
    onToggleLazyScroll: (Boolean) -> Unit,
    onConfirmSave: () -> Unit,
    onConfirmIncognito: () -> Unit,
    onCancel: () -> Unit
) {
    if (!state.dialogVisible) return

    when {
        state.isSaving -> {
            AlertDialog(
                onDismissRequest = { /* Keep open until complete or cancelled */ },
                title = { Text("Saving webpage…") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            state.statusText.ifBlank { "Preparing page…" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0.03f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            "${(state.progress * 100).toInt().coerceIn(0, 100)}% • ${state.format.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.skippedResources > 0) {
                            Text(
                                "${state.skippedResources} failed resource(s) skipped",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("webpage_download_cancel")
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        state.isIncognitoConfirmPending -> {
            AlertDialog(
                onDismissRequest = onCancel,
                title = { Text("Save from Incognito?") },
                text = {
                    Text(
                        "Saving this page stores a permanent copy in Downloads and Offline Pages outside your private session. Continue?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onConfirmIncognito,
                        modifier = Modifier.testTag("webpage_download_incognito_confirm")
                    ) {
                        Text("Save anyway")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                }
            )
        }

        else -> {
            AlertDialog(
                onDismissRequest = onCancel,
                title = { Text("Download webpage") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = state.fileNameBase,
                            onValueChange = onFileNameChange,
                            label = { Text("File name") },
                            suffix = { Text(".${state.format.ext}") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("webpage_download_filename")
                        )

                        Text(
                            "Format",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        WebpageFormat.entries.forEach { fmt ->
                            val selected = state.format == fmt
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onFormatSelect(fmt) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selected, onClick = { onFormatSelect(fmt) })
                                    Spacer(Modifier.width(4.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(fmt.label, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            when (fmt) {
                                                WebpageFormat.MHT -> "Single-file archive using WebView saveWebArchive"
                                                WebpageFormat.PDF -> "Multi-page printable document"
                                                WebpageFormat.ZIP -> "HTML, images, CSS & scripts (50 MB max)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Load lazy images first", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Scrolls through the page before saving",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.waitForLazyImages,
                                onCheckedChange = onToggleLazyScroll
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = state.fileNameBase.isNotBlank(),
                        onClick = onConfirmSave,
                        modifier = Modifier.testTag("webpage_download_save")
                    ) {
                        Text("Download")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                }
            )
        }
    }
}
