package com.python.Nova.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.python.Nova.R
import com.python.Nova.browser.UrlUtils
import com.python.Nova.data.db.SpeedDialEntity
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.RssArticle
import com.python.Nova.model.WeatherState
import com.python.Nova.ui.theme.NovaAmber
import com.python.Nova.ui.theme.NovaCyan
import com.python.Nova.ui.theme.NovaIndigoDeep
import kotlin.math.abs

@Composable
fun HomeScreen(
    isIncognito: Boolean,
    settings: NovaSettings,
    speedDials: List<SpeedDialEntity>,
    weather: WeatherState,
    articles: List<RssArticle>,
    rssLoading: Boolean,
    onOpenUrl: (String) -> Unit,
    onFocusSearch: () -> Unit,
    onVoiceSearch: () -> Unit,
    onQrScan: () -> Unit,
    onAddSpeedDial: (title: String, url: String) -> Unit,
    onDeleteSpeedDial: (SpeedDialEntity) -> Unit,
    onRefreshHome: () -> Unit,
    onChangeCity: (String) -> Unit,
    onOpenRssSettings: () -> Unit,
    onOpenNetwork: () -> Unit
) {
    var showAddDial by remember { mutableStateOf(false) }
    var dialToRemove by remember { mutableStateOf<SpeedDialEntity?>(null) }
    var showCityDialog by remember { mutableStateOf(false) }
    val hasWallpaper = settings.homeWallpaperUri.isNotBlank() && !isIncognito

    Box(modifier = Modifier.fillMaxSize()) {
        if (hasWallpaper) {
            val context = LocalContext.current
            var wallpaperBitmap by remember(settings.homeWallpaperUri) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(settings.homeWallpaperUri) {
                wallpaperBitmap = withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = Uri.parse(settings.homeWallpaperUri)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            val src = ImageDecoder.createSource(context.contentResolver, uri)
                            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                                val maxDim = 1440
                                val w = info.size.width
                                val h = info.size.height
                                if (w > maxDim || h > maxDim) {
                                    val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
                                    decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                                }
                            }
                        } else {
                            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                        }
                    }.getOrNull()
                }
            }
            wallpaperBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Home wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (isIncognito) listOf(Color(0xFF14102E), MaterialTheme.colorScheme.background)
                            else listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = if (isIncognito) 24.dp else 36.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(if (isIncognito) 20.dp else 26.dp)
        ) {
            // Logo & identity hero
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.nova_app_logo),
                        contentDescription = "Nova Browser logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Text(
                        text = if (isIncognito) "Incognito Mode" else "Nova Browser",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (isIncognito) {
                        Text(
                            text = "History isn't saved. Tab storage clears when you close this tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        // Subtle status pill
                        Surface(
                            onClick = onOpenNetwork,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${settings.totalBlockedAds} trackers blocked • ${settings.searchEngine.displayName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Spacious rounded search pill (Incognito tabs only; removed in normal tabs for a clean home layout)
            if (isIncognito) {
                item {
                    Surface(
                        onClick = onFocusSearch,
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = if (hasWallpaper) 0.92f else 1f),
                    tonalElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("home_search_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 18.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isIncognito) Icons.Rounded.VisibilityOff else Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Search ${settings.searchEngine.displayName} or type URL",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = onVoiceSearch) {
                            Icon(Icons.Outlined.Mic, contentDescription = "Voice search", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onQrScan) {
                            Icon(Icons.Outlined.QrCodeScanner, contentDescription = "QR scan", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            }

            // Speed Dial grid (4 columns)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Speed Dial",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(onClick = { showAddDial = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    val rows = (speedDials + SpeedDialEntity(id = -1L, title = "Add", url = "")).chunked(4)
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { dial ->
                                if (dial.id == -1L) {
                                    SpeedDialTile(
                                        title = "Add site",
                                        initial = "+",
                                        isAddButton = true,
                                        modifier = Modifier.weight(1f),
                                        onClick = { showAddDial = true },
                                        onLongClick = {}
                                    )
                                } else {
                                    SpeedDialTile(
                                        title = dial.title,
                                        initial = dial.title.firstOrNull()?.uppercase() ?: "W",
                                        isAddButton = false,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onOpenUrl(dial.url) },
                                        onLongClick = { dialToRemove = dial }
                                    )
                                }
                            }
                            repeat(4 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Weather Card (Open-Meteo live)
            if (settings.weatherEnabled && !isIncognito) {
                item {
                    WeatherCard(
                        weather = weather,
                        onEditCity = { showCityDialog = true },
                        onRefresh = onRefreshHome
                    )
                }
            }

            // Editable RSS Feed Cards
            if (settings.rssEnabled && !isIncognito) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Newspaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Top Feeds", style = MaterialTheme.typography.titleMedium)
                        }
                        Row {
                            IconButton(onClick = onOpenRssSettings) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Manage RSS feeds", modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = onRefreshHome) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh feeds", modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }

                if (rssLoading && articles.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        }
                    }
                } else if (articles.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No articles loaded yet. Connect to the internet or edit your RSS feeds in Settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(articles.take(12), key = { "${it.source}-${it.link}" }) { article ->
                        Card(
                            onClick = { onOpenUrl(article.link) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = article.source.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (article.published.isNotBlank()) {
                                        Text(
                                            text = article.published,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = article.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (article.summary.isNotBlank()) {
                                    Text(
                                        text = article.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDial) {
        var title by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAddDial = false },
            title = { Text("Add Speed Dial") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clean = url.trim()
                    if (title.isNotBlank() && UrlUtils.isSafeNavigableUrl(clean)) {
                        onAddSpeedDial(title.trim(), clean)
                        showAddDial = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDial = false }) { Text("Cancel") }
            }
        )
    }

    dialToRemove?.let { dial ->
        AlertDialog(
            onDismissRequest = { dialToRemove = null },
            title = { Text("Remove ${dial.title}?") },
            text = { Text("Remove this shortcut from your Speed Dial?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteSpeedDial(dial)
                    dialToRemove = null
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { dialToRemove = null }) { Text("Cancel") }
            }
        )
    }

    if (showCityDialog) {
        var city by remember { mutableStateOf(settings.weatherCity) }
        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            title = { Text("Weather Location") },
            text = {
                OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    if (city.isNotBlank()) onChangeCity(city.trim())
                    showCityDialog = false
                }) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { showCityDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SpeedDialTile(
    title: String,
    initial: String,
    isAddButton: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = listOf(
        Color(0xFF0E7490), Color(0xFF6D28D9), Color(0xFFBE185D),
        Color(0xFF0F766E), Color(0xFF1D4ED8), Color(0xFFB45309)
    )
    val tileColor = palette[abs(title.hashCode()) % palette.size]
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isAddButton) MaterialTheme.colorScheme.surfaceContainerHigh
                    else tileColor.copy(alpha = 0.16f)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isAddButton) {
                Icon(Icons.Outlined.Add, contentDescription = "Add speed dial", tint = MaterialTheme.colorScheme.primary)
            } else {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleLarge,
                    color = tileColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun WeatherCard(
    weather: WeatherState,
    onEditCity: () -> Unit,
    onRefresh: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (weather.weatherCode in 0..1) Icons.Rounded.WbSunny else Icons.Outlined.Cloud,
                    contentDescription = weather.conditionLabel,
                    tint = if (weather.weatherCode in 0..1) NovaAmber else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = weather.city,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (weather.temperatureC != null) {
                        "${"%.0f".format(weather.temperatureC)}°C • ${weather.conditionLabel}"
                    } else {
                        weather.error ?: "Tap refresh to load Open-Meteo"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (weather.humidity != null && weather.windKmh != null) {
                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WaterDrop, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(3.dp))
                            Text("${weather.humidity}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Air, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(3.dp))
                            Text("${"%.0f".format(weather.windKmh)} km/h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            IconButton(onClick = onEditCity) {
                Icon(Icons.Outlined.Edit, contentDescription = "Change weather city", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onRefresh) {
                if (weather.isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, contentDescription = "Refresh weather", modifier = Modifier.size(18.dp))
            }
        }
    }
}
