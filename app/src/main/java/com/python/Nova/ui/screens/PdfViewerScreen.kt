package com.python.Nova.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.python.Nova.model.PdfViewerState
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.LocalNovaStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Built-in native PDF Viewer powered by Android's PdfRenderer.
 * Supports pinch & button zoom, page indicator & slider navigation, file picker, and sharing.
 */
@Composable
fun PdfViewerScreen(
    state: PdfViewerState,
    onPickPdfClick: () -> Unit,
    onShareFile: (File) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    val context = LocalContext.current
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pfd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var shareableFile by remember { mutableStateOf<File?>(null) }

    DisposableEffect(state.filePath, state.contentUri) {
        isLoading = !state.filePath.isNullOrBlank() || !state.contentUri.isNullOrBlank()
        errorMsg = null
        val opened = runCatching {
            val descriptor = when {
                !state.filePath.isNullOrBlank() -> {
                    val f = File(state.filePath)
                    shareableFile = f
                    ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                }
                !state.contentUri.isNullOrBlank() -> {
                    val uri = Uri.parse(state.contentUri)
                    // Also copy to cache for sharing safely
                    val cacheCopy = File(context.cacheDir, "nova_pdf_view.pdf")
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        cacheCopy.outputStream().use { out -> inp.copyTo(out) }
                    }
                    shareableFile = cacheCopy
                    context.contentResolver.openFileDescriptor(uri, "r")
                }
                else -> null
            }
            if (descriptor != null) {
                val r = PdfRenderer(descriptor)
                pfd = descriptor
                renderer = r
                pageCount = r.pageCount
                currentPage = 0
            }
        }.onFailure {
            errorMsg = "Could not open PDF: ${it.message}"
        }
        if (opened.isFailure || (state.filePath.isNullOrBlank() && state.contentUri.isNullOrBlank())) {
            isLoading = false
        }
        onDispose {
            bitmap?.recycle()
            bitmap = null
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            renderer = null
            pfd = null
            pageCount = 0
        }
    }

    LaunchedEffect(renderer, currentPage) {
        val r = renderer ?: return@LaunchedEffect
        if (pageCount <= 0) return@LaunchedEffect
        isLoading = true
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                r.openPage(currentPage.coerceIn(0, pageCount - 1)).use { page ->
                    val targetW = (page.width * 2).coerceIn(600, 1800)
                    val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }.getOrNull()
        }
        bitmap?.recycle()
        bitmap = rendered
        isLoading = false
    }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = state.title.ifBlank { strings.pdfViewer },
                subtitle = if (pageCount > 0) "Page ${currentPage + 1} / $pageCount" else null,
                onBack = onBack,
                actions = {
                    IconButton(onClick = onPickPdfClick) {
                        Icon(Icons.Outlined.FileOpen, contentDescription = "Open PDF file")
                    }
                    shareableFile?.let { file ->
                        IconButton(onClick = { onShareFile(file) }) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share PDF")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (pageCount > 0) {
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        if (pageCount > 1) {
                            Slider(
                                value = currentPage.toFloat(),
                                onValueChange = { currentPage = it.toInt().coerceIn(0, pageCount - 1) },
                                valueRange = 0f..(pageCount - 1).toFloat(),
                                steps = (pageCount - 2).coerceAtLeast(0),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (currentPage > 0) currentPage-- },
                                    enabled = currentPage > 0
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous page")
                                }
                                Text(
                                    "${currentPage + 1} / $pageCount",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                IconButton(
                                    onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                    enabled = currentPage < pageCount - 1
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next page")
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(0.75f) }) {
                                    Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out")
                                }
                                Text("${(zoom * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                                IconButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(4f) }) {
                                    Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in")
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMsg != null -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                        Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        Button(onClick = onPickPdfClick) { Text("Pick another PDF") }
                    }
                }
                pageCount == 0 && !isLoading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(28.dp)) {
                        Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(strings.pdfViewer, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Open any PDF from your device or tap a PDF download to read it with zoom and page controls.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = onPickPdfClick) { Text("Open PDF file") }
                    }
                }
                isLoading && bitmap == null -> CircularProgressIndicator()
                bitmap != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, _, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(0.75f, 4f)
                                }
                            }
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Surface(
                            color = Color.White,
                            shadowElevation = 4.dp,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .padding(12.dp)
                                .fillMaxWidth()
                                .graphicsLayer(
                                    scaleX = zoom,
                                    scaleY = zoom
                                )
                        ) {
                            Image(
                                bitmap = bitmap!!.asImageBitmap(),
                                contentDescription = "PDF page ${currentPage + 1}",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
