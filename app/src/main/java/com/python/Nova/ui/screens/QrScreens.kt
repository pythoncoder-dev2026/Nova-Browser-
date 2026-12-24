package com.python.Nova.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.python.Nova.browser.QrUtils
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import java.io.File
import java.io.FileOutputStream

/**
 * QR Scanner powered by Google Code Scanner (play-services-code-scanner).
 * Zero camera permission required and zero bundled CameraX/ML Kit barcode binaries.
 */
@Composable
fun QrScannerScreen(
    onResult: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var scanning by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Tap Scan QR to launch Google Code Scanner.") }

    val startScan: () -> Unit = {
        scanning = true
        statusText = "Opening scanner…"
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(context, options)
            .startScan()
            .addOnSuccessListener { barcode ->
                scanning = false
                val value = barcode.rawValue?.trim().orEmpty()
                if (value.isNotBlank()) {
                    onResult(value)
                } else {
                    statusText = "No readable content found in that QR code."
                }
            }
            .addOnCanceledListener {
                scanning = false
                statusText = "Scan cancelled. Tap Scan QR to try again."
            }
            .addOnFailureListener { err ->
                scanning = false
                statusText = err.message ?: "Google Code Scanner is unavailable on this device."
            }
    }

    LaunchedEffect(Unit) {
        startScan()
    }

    Scaffold(
        topBar = { SubScreenScaffoldHeader(title = "QR Scanner", subtitle = "Google Code Scanner", onBack = onBack) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (scanning) {
                    CircularProgressIndicator()
                } else {
                    Icon(
                        Icons.Outlined.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(60.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text("Scan QR code", style = MaterialTheme.typography.titleMedium)
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack) { Text("Back") }
                    Button(enabled = !scanning, onClick = startScan) {
                        Text(if (scanning) "Scanning…" else "Scan QR")
                    }
                }
            }
        }
    }
}

@Composable
fun QrGeneratorScreen(
    initialContent: String,
    onShareBitmapFile: (File) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var text by remember(initialContent) { mutableStateOf(initialContent.ifBlank { "https://nova.browser" }) }
    val bitmap = remember(text) { QrUtils.generateQrBitmap(text, 720) }

    Scaffold(
        topBar = { SubScreenScaffoldHeader(title = "QR Generator", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("URL or text") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            if (bitmap != null) {
                Box(
                    modifier = Modifier
                        .size(250.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(bitmap = bitmap.asImageBitmap(), contentDescription = "Generated QR Code", modifier = Modifier.fillMaxSize())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = {
                        runCatching {
                            val file = File(context.cacheDir, "nova_qr.png")
                            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            onShareBitmapFile(file)
                        }
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share QR")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
