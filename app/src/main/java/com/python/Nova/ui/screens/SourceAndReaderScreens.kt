package com.python.Nova.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.python.Nova.BuildConfig
import com.python.Nova.R
import com.python.Nova.data.db.SitePermissionEntity
import com.python.Nova.model.ReaderContent
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.update.UpdateChecker
import kotlinx.coroutines.launch

@Composable
fun ReaderModeScreen(
    content: ReaderContent?,
    isSpeaking: Boolean,
    onToggleReadAloud: (String) -> Unit,
    onShare: (String) -> Unit,
    onBack: () -> Unit
) {
    var fontSize by remember { mutableFloatStateOf(17f) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Reader Mode",
                subtitle = content?.byline?.ifBlank { content.url },
                onBack = onBack,
                actions = {
                    if (content != null) {
                        IconButton(onClick = { onToggleReadAloud(content.paragraphs.joinToString(". ")) }) {
                            Icon(Icons.Outlined.VolumeUp, contentDescription = "Read aloud", tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(onClick = { onShare(content.url) }) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share link")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (content == null) {
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No article text extracted.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(content.title, style = MaterialTheme.typography.headlineSmall)
                if (content.byline.isNotBlank()) {
                    Text(content.byline, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("A", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = fontSize,
                        onValueChange = { fontSize = it },
                        valueRange = 14f..26f,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Text("A", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                content.paragraphs.forEach { p ->
                    Text(
                        text = p,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * 1.55f).sp
                        )
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun SourceViewerScreen(
    url: String,
    source: String,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Page Source",
                subtitle = url,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(source)) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy source")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = source.take(120_000),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            )
        }
    }
}

@Composable
fun SitePermissionsScreen(
    permissions: List<SitePermissionEntity>,
    onDelete: (SitePermissionEntity) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = "Site Permissions",
                subtitle = "${permissions.size} configured sites",
                onBack = onBack
            )
        }
    ) { padding ->
        if (permissions.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No saved per-site permissions yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(permissions, key = { it.host }) { item ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.host, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Cam: ${permLabel(item.cameraAllowed)} • Mic: ${permLabel(item.microphoneAllowed)} • Loc: ${permLabel(item.locationAllowed)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDelete(item) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Reset site permissions", modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun permLabel(v: Boolean?): String = when (v) {
    true -> "Allow"
    false -> "Block"
    null -> "Ask"
}

@Composable
fun AboutScreen(
    onBack: () -> Unit
) {
    Scaffold(
        topBar = { SubScreenScaffoldHeader(title = "About", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Image(
                painter = painterResource(R.drawable.nova_logo),
                contentDescription = "Nova Browser logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(108.dp)
                    .clip(RoundedCornerShape(28.dp))
            )
            Text("Nova Browser", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Version ${BuildConfig.VERSION_NAME} • ${BuildConfig.APPLICATION_ID}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Built for speed, privacy, and control", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Nova Browser collects zero analytics and never bypasses SSL/TLS errors. Network traffic routed through DoH, HTTP/HTTPS/SOCKS5 proxies, or app-scoped WireGuard VPN strictly fails closed without silently falling back to a direct connection.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Home page weather is powered by Open-Meteo. RSS feeds are fetched directly from your configured HTTPS sources.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (UpdateChecker.isEnabled) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                var checking by remember { mutableStateOf(false) }
                var downloading by remember { mutableStateOf(false) }
                var progress by remember { mutableIntStateOf(0) }
                var statusText by remember { mutableStateOf("") }
                var availableRelease by remember { mutableStateOf<UpdateChecker.ReleaseInfo?>(null) }

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Software updates", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Checks HTTPS releases from ${UpdateChecker.configuredRepo} and verifies package name, certificate, and version before install.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (statusText.isNotBlank()) {
                            Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (downloading) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                enabled = !checking && !downloading,
                                onClick = {
                                    checking = true
                                    statusText = "Checking GitHub Releases…"
                                    availableRelease = null
                                    scope.launch {
                                        UpdateChecker.checkLatestRelease()
                                            .onSuccess { rel ->
                                                availableRelease = rel
                                                statusText = "Release ${rel.tagName} found (${rel.apkName})."
                                            }
                                            .onFailure { err ->
                                                statusText = err.message ?: "Unable to check for updates."
                                            }
                                        checking = false
                                    }
                                }
                            ) {
                                Text(if (checking) "Checking…" else "Check for update")
                            }
                            availableRelease?.let { rel ->
                                Button(
                                    enabled = !downloading,
                                    onClick = {
                                        downloading = true
                                        progress = 0
                                        statusText = "Downloading & verifying ${rel.tagName}…"
                                        scope.launch {
                                            UpdateChecker.downloadAndVerifyApk(context, rel) { p ->
                                                progress = p
                                            }.onSuccess { apk ->
                                                statusText = "Signature verified. Launching installer…"
                                                UpdateChecker.installVerifiedApk(context, apk)
                                                    .onFailure { err -> statusText = err.message ?: "Installer could not start." }
                                            }.onFailure { err ->
                                                statusText = err.message ?: "Update verification failed."
                                            }
                                            downloading = false
                                        }
                                    }
                                ) {
                                    Text("Install")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "File access disabled • Sandboxed user scripts • Multi-profile incognito",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
