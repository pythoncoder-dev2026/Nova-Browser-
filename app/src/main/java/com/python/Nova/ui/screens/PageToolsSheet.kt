package com.python.Nova.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.SwipeDown
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.python.Nova.model.BrowserTab
import com.python.Nova.model.DetectedMediaItem
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.ui.theme.LocalNovaStrings
import com.python.Nova.ui.theme.NovaDanger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageToolsSheet(
    activeTab: BrowserTab,
    isSpeaking: Boolean,
    autoScrollActive: Boolean,
    cookieBannerHidingEnabled: Boolean,
    detectedMedia: List<DetectedMediaItem>,
    desktopModeActive: Boolean = activeTab.isDesktopMode,
    desktopModeSource: String? = null,
    onDismiss: () -> Unit,
    onBookmark: () -> Unit,
    onPrivateBookmark: () -> Unit,
    onToggleDesktop: () -> Unit,
    onFindInPage: () -> Unit,
    onTextZoomChange: (Int) -> Unit,
    onReaderMode: () -> Unit,
    onReadAloud: () -> Unit,
    onSavePdf: () -> Unit,
    onOpenPdfViewer: () -> Unit,
    onSaveOffline: () -> Unit,
    onScreenshot: () -> Unit,
    onViewSource: () -> Unit,
    onQrScan: () -> Unit,
    onQrGenerate: () -> Unit,
    onVoiceSearch: () -> Unit,
    onShare: () -> Unit,
    onAddToHome: () -> Unit,
    onPiP: () -> Unit,
    // Turn 2 tools
    onStartElementPicker: () -> Unit,
    onToggleCookieBannerHiding: () -> Unit,
    onTranslateToHindi: () -> Unit,
    onTranslateToEnglish: () -> Unit,
    onShowOriginal: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onSplitScreen: () -> Unit,
    onVideoSpeedChange: (Float) -> Unit,
    onSkipMedia: (Int) -> Unit,
    onDownloadDetectedMedia: (DetectedMediaItem) -> Unit,
    onPanicClick: () -> Unit
) {
    val strings = LocalNovaStrings.current
    val isHome = activeTab.url == NOVA_HOME_URL

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.pageTools, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 4.dp))

            val tools = listOf(
                ToolItem("Bookmark", Icons.Outlined.BookmarkAdd, false, !isHome, onBookmark),
                ToolItem("Private\nBookmark", Icons.Outlined.Lock, false, !isHome, onPrivateBookmark),
                ToolItem(
                    label = when {
                        desktopModeActive && desktopModeSource != null && desktopModeSource != "ON" -> "Desktop\n($desktopModeSource)"
                        desktopModeActive -> "Desktop\nON"
                        else -> "Desktop\nOFF"
                    },
                    icon = Icons.Outlined.DesktopWindows,
                    active = desktopModeActive,
                    enabled = true,
                    action = onToggleDesktop
                ),
                ToolItem("Find in\nPage", Icons.Outlined.FindInPage, false, !isHome, onFindInPage),
                ToolItem("Element\nBlocker", Icons.Outlined.TouchApp, false, !isHome, onStartElementPicker),
                ToolItem("Cookie\nHider", Icons.Outlined.Cookie, cookieBannerHidingEnabled, true, onToggleCookieBannerHiding),
                ToolItem("Auto\nScroll", Icons.Outlined.SwipeDown, autoScrollActive, !isHome, onToggleAutoScroll),
                ToolItem("Split\nScreen", Icons.Outlined.Splitscreen, false, true, onSplitScreen),
                ToolItem("Reader\nMode", Icons.Outlined.MenuBook, false, !isHome, onReaderMode),
                ToolItem(if (isSpeaking) "Stop\nReading" else "Read\nAloud", Icons.Outlined.VolumeUp, isSpeaking, !isHome || isSpeaking, onReadAloud),
                ToolItem("Save as\nPDF", Icons.Outlined.PictureAsPdf, false, !isHome, onSavePdf),
                ToolItem("Open\nPDF", Icons.Outlined.PictureAsPdf, false, true, onOpenPdfViewer),
                ToolItem("Save\nOffline", Icons.Outlined.OfflinePin, false, !isHome, onSaveOffline),
                ToolItem("Full\nScreenshot", Icons.Outlined.Screenshot, false, !isHome, onScreenshot),
                ToolItem("View\nSource", Icons.Outlined.Code, false, !isHome, onViewSource),
                ToolItem("QR\nScanner", Icons.Outlined.QrCodeScanner, false, true, onQrScan),
                ToolItem("QR\nGenerator", Icons.Outlined.QrCode2, false, true, onQrGenerate),
                ToolItem("Voice\nSearch", Icons.Outlined.Mic, false, true, onVoiceSearch),
                ToolItem("Share\nPage", Icons.Outlined.Share, false, !isHome, onShare),
                ToolItem("Add to\nHome", Icons.Outlined.AddToHomeScreen, false, !isHome, onAddToHome),
                ToolItem("Picture\nin Picture", Icons.Outlined.PictureInPictureAlt, false, true, onPiP),
                ToolItem("Translate\n(हिन्दी)", Icons.Outlined.Translate, activeTab.isTranslated, !isHome, onTranslateToHindi),
                ToolItem("Translate\n(English)", Icons.Outlined.Translate, false, !isHome, onTranslateToEnglish),
                ToolItem("Panic\nWipe", Icons.Rounded.Warning, false, true, onPanicClick, danger = true)
            )

            tools.chunked(4).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { item ->
                        ToolTile(item, Modifier.weight(1f)) {
                            item.action()
                            val keepOpen = item.label.startsWith("Desktop\n") || item.label in setOf(
                                "Read\nAloud", "Stop\nReading", "Cookie\nHider"
                            )
                            if (!keepOpen) onDismiss()
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            if (activeTab.isTranslated) {
                OutlinedButton(
                    onClick = { onShowOriginal(); onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.showOriginal)
                }
            }

            // Detected direct media downloader section
            if (!isHome && detectedMedia.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Detected Media (${detectedMedia.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                detectedMedia.take(5).forEach { media ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${media.kind.uppercase()} • ${media.title}",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    media.blockedReason ?: media.url,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (media.blockedReason != null) NovaDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (media.blockedReason == null) {
                                IconButton(onClick = { onDownloadDetectedMedia(media); onDismiss() }) {
                                    Icon(Icons.Outlined.Download, contentDescription = "Download media")
                                }
                            }
                        }
                    }
                }
            }

            // Video playback speed & -10s/+10s controls
            if (!isHome) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.videoSpeed, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onSkipMedia(-10) }) {
                            Icon(Icons.Outlined.Replay10, contentDescription = "Rewind 10 seconds")
                        }
                        Text("${"%.2f".format(activeTab.videoSpeed)}x", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        IconButton(onClick = { onSkipMedia(10) }) {
                            Icon(Icons.Outlined.Forward10, contentDescription = "Forward 10 seconds")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f).forEach { spd ->
                            FilterChip(
                                selected = kotlin.math.abs(activeTab.videoSpeed - spd) < 0.05f,
                                onClick = { onVideoSpeedChange(spd) },
                                label = { Text("${if (spd % 1f == 0f) spd.toInt().toString() else spd}x") }
                            )
                        }
                    }
                    Slider(
                        value = activeTab.videoSpeed,
                        onValueChange = { onVideoSpeedChange(((it * 4).toInt() / 4f).coerceIn(0.5f, 3.0f)) },
                        valueRange = 0.5f..3.0f
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Text zoom slider
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Text Zoom", style = MaterialTheme.typography.titleSmall)
                    Text("${activeTab.textZoom}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = activeTab.textZoom.toFloat(),
                    onValueChange = { onTextZoomChange(it.toInt()) },
                    valueRange = 60f..200f,
                    steps = 13
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private data class ToolItem(
    val label: String,
    val icon: ImageVector,
    val active: Boolean,
    val enabled: Boolean,
    val action: () -> Unit,
    val danger: Boolean = false
)

@Composable
private fun ToolTile(item: ToolItem, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .height(78.dp)
            .clickable(enabled = item.enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = when {
            item.danger -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            item.active -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (item.active) 1.5.dp else 0.5.dp,
            color = when {
                item.danger -> NovaDanger.copy(alpha = 0.7f)
                item.active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label.replace("\n", " "),
                tint = when {
                    !item.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    item.danger -> NovaDanger
                    item.active -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = when {
                    !item.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    item.danger -> NovaDanger
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
