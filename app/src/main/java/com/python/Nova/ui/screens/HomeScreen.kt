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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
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
import com.python.Nova.data.db.FixedSpeedDials
import com.python.Nova.data.db.SpeedDialEntity
import com.python.Nova.model.FlightRadarState
import com.python.Nova.model.HomeWidgetType
import com.python.Nova.model.IssRadarState
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.RssArticle
import com.python.Nova.model.StocksState
import com.python.Nova.model.WeatherState
import com.python.Nova.network.FaviconCache
import com.python.Nova.ui.components.FlightRadarWidgetCard
import com.python.Nova.ui.components.IssRadarWidgetCard
import com.python.Nova.ui.components.StocksWidgetCard
import com.python.Nova.ui.components.WorldClockWidgetCard
import com.python.Nova.ui.theme.LocalNovaStrings
import com.python.Nova.ui.theme.NovaAmber
import com.python.Nova.ui.theme.NovaCyan
import com.python.Nova.ui.theme.NovaDanger
import com.python.Nova.ui.theme.NovaEmerald
import com.python.Nova.ui.theme.NovaIndigoDeep
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    onUpdateSpeedDial: (SpeedDialEntity) -> Unit = {},
    onMoveSpeedDial: (SpeedDialEntity, Int) -> Unit = { _, _ -> },
    onDeleteSpeedDial: (SpeedDialEntity) -> Unit,
    onRefreshHome: () -> Unit,
    onChangeCity: (String) -> Unit,
    onOpenRssSettings: () -> Unit,
    onOpenNetwork: () -> Unit,
    onUpdateNotes: (String) -> Unit = {},
    isOnline: Boolean = true,
    flightRadarState: FlightRadarState = FlightRadarState(),
    indiaStocksState: StocksState = StocksState(),
    usStocksState: StocksState = StocksState(),
    issRadarState: IssRadarState = IssRadarState(),
    isOnHomeScreen: Boolean = true,
    onPollIss: () -> Unit = {},
    onRefreshIss: () -> Unit = {},
    onRefreshWidgets: () -> Unit = {},
    onLogoClick: () -> Unit = {}
) {
    var showAddDial by remember { mutableStateOf(false) }
    var dialMenuTarget by remember { mutableStateOf<SpeedDialEntity?>(null) }
    var dialToEdit by remember { mutableStateOf<SpeedDialEntity?>(null) }
    var dialToRemove by remember { mutableStateOf<SpeedDialEntity?>(null) }
    var showCityDialog by remember { mutableStateOf(false) }
    val hasWallpaper = settings.homeWallpaperUri.isNotBlank() && !isIncognito
    val listState = rememberLazyListState()
    val isIssCardVisible by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.any { it.key == "widget_iss_radar" }
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                val imeVisible = ViewCompat.getRootWindowInsets(view)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                if (imeVisible) {
                    dismissKeyboard()
                }
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { dismissKeyboard() }
    ) {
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
            state = listState,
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
                        contentDescription = "Nova Browser logo. Tap to play video",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onLogoClick)
                            .testTag("home_logo_video_trigger")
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
                        val strings = LocalNovaStrings.current
                        // Live internet status dot directly below "Nova Browser"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.testTag("home_internet_status")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isOnline) NovaEmerald else NovaDanger)
                            )
                            Text(
                                text = if (isOnline) strings.onlineLabel else strings.offlineLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (isOnline) NovaEmerald else NovaDanger
                            )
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

            // Ordered widgets configured in Settings -> Home Page & RSS Feeds
            val orderedWidgets = if (isIncognito || settings.performanceMode) {
                listOf(HomeWidgetType.SPEED_DIAL)
            } else {
                settings.homeWidgets()
            }
            orderedWidgets.forEach { widgetType ->
                when (widgetType) {
                    HomeWidgetType.CLOCK_DATE -> item(key = "widget_clock_date") {
                        ClockDateWidgetCard(isOnHomeScreen = isOnHomeScreen)
                    }
                    HomeWidgetType.WORLD_CLOCK -> item(key = "widget_world_clock") {
                        WorldClockWidgetCard(zonesRaw = settings.worldClockZones)
                    }
                    HomeWidgetType.FLIGHT_RADAR_INDIA -> item(key = "widget_flight_radar_india") {
                        FlightRadarWidgetCard(
                            state = flightRadarState,
                            onRefresh = onRefreshWidgets,
                            onOpenUrl = onOpenUrl
                        )
                    }
                    HomeWidgetType.STOCKS_INDIA -> item(key = "widget_stocks_india") {
                        StocksWidgetCard(
                            title = "India Stocks",
                            state = indiaStocksState,
                            officialLinks = listOf(
                                "NSE India" to "https://www.nseindia.com",
                                "BSE India" to "https://www.bseindia.com"
                            ),
                            onRefresh = onRefreshWidgets,
                            onOpenUrl = onOpenUrl,
                            onOpenSettings = onOpenRssSettings
                        )
                    }
                    HomeWidgetType.STOCKS_US -> item(key = "widget_stocks_us") {
                        StocksWidgetCard(
                            title = "US Stocks",
                            state = usStocksState,
                            officialLinks = listOf(
                                "Yahoo Finance" to "https://finance.yahoo.com",
                                "NASDAQ" to "https://www.nasdaq.com"
                            ),
                            onRefresh = onRefreshWidgets,
                            onOpenUrl = onOpenUrl,
                            onOpenSettings = onOpenRssSettings
                        )
                    }
                    HomeWidgetType.ISS_RADAR -> item(key = "widget_iss_radar") {
                        IssRadarWidgetCard(
                            state = issRadarState,
                            cityName = settings.weatherCity,
                            cityLat = settings.weatherLat,
                            cityLon = settings.weatherLon,
                            isOnline = isOnline,
                            isOnHomeScreen = isOnHomeScreen,
                            isCardVisible = isIssCardVisible,
                            onPollTick = onPollIss,
                            onManualRefresh = onRefreshIss,
                            onOpenUrl = onOpenUrl
                        )
                    }
                    HomeWidgetType.NOTES -> item(key = "widget_notes") {
                        NotesWidgetCard(
                            savedText = settings.homeNotesText,
                            onSaveText = onUpdateNotes
                        )
                    }
                    HomeWidgetType.SPEED_DIAL -> item(key = "widget_speed_dial") {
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
                                                url = "",
                                                initial = "+",
                                                isAddButton = true,
                                                modifier = Modifier.weight(1f),
                                                onClick = { showAddDial = true },
                                                onLongClick = {}
                                            )
                                        } else {
                                            val isFixed = FixedSpeedDials.isFixedDial(dial)
                                            SpeedDialTile(
                                                title = dial.title,
                                                url = dial.url,
                                                initial = dial.title.firstOrNull()?.uppercase() ?: "W",
                                                isAddButton = false,
                                                isFixed = isFixed,
                                                modifier = Modifier.weight(1f),
                                                onClick = { onOpenUrl(dial.url) },
                                                onLongClick = {
                                                    // Fixed sites cannot be deleted, edited, or moved.
                                                    if (!isFixed) dialMenuTarget = dial
                                                }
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
                    HomeWidgetType.WEATHER -> if (settings.weatherEnabled && !isIncognito) {
                        item(key = "widget_weather") {
                            WeatherCard(
                                weather = weather,
                                onEditCity = { showCityDialog = true },
                                onRefresh = onRefreshHome
                            )
                        }
                    }
                    HomeWidgetType.RSS -> if (settings.rssEnabled && !isIncognito) {
                        item(key = "widget_rss_header") {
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
                            item(key = "widget_rss_loading") {
                                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                }
                            }
                        } else if (articles.isEmpty()) {
                            item(key = "widget_rss_empty") {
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
                            items(articles.take(12), key = { "rss-${it.source}-${it.link}" }) { article ->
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
        }
    }

    if (showAddDial) {
        var title by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var addError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAddDial = false },
            title = { Text("Add Speed Dial") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; addError = null },
                        label = { Text("Name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it; addError = null },
                        label = { Text("URL") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth()
                    )
                    addError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = NovaDanger)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clean = url.trim()
                    when {
                        title.isBlank() -> addError = "Enter a site name."
                        !UrlUtils.isSafeNavigableUrl(clean) -> addError = "Enter a valid http/https URL."
                        FixedSpeedDials.isFixedUrl(clean) -> addError = "Google, GitHub, Cloudflare, and Archive are already pinned."
                        else -> {
                            onAddSpeedDial(title.trim(), clean)
                            showAddDial = false
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDial = false }) { Text("Cancel") }
            }
        )
    }

    dialMenuTarget?.let { dial ->
        if (!FixedSpeedDials.isFixedDial(dial)) {
            val customList = speedDials.filterNot { FixedSpeedDials.isFixedDial(it) }
            val customIdx = customList.indexOfFirst { it.id == dial.id }
            val canMoveEarlier = customIdx > 0
            val canMoveLater = customIdx in 0 until customList.lastIndex
            AlertDialog(
                onDismissRequest = { dialMenuTarget = null },
                title = { Text(dial.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            dial.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (canMoveEarlier || canMoveLater) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onMoveSpeedDial(dial, -1)
                                        dialMenuTarget = null
                                    },
                                    enabled = canMoveEarlier,
                                    modifier = Modifier.weight(1f).testTag("speed_dial_move_left")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Earlier")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onMoveSpeedDial(dial, 1)
                                        dialMenuTarget = null
                                    },
                                    enabled = canMoveLater,
                                    modifier = Modifier.weight(1f).testTag("speed_dial_move_right")
                                ) {
                                    Text("Later")
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                dialMenuTarget = null
                                dialToEdit = dial
                            },
                            modifier = Modifier.fillMaxWidth().testTag("speed_dial_edit")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit")
                        }
                        OutlinedButton(
                            onClick = {
                                dialMenuTarget = null
                                dialToRemove = dial
                            },
                            modifier = Modifier.fillMaxWidth().testTag("speed_dial_delete")
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = NovaDanger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Remove", color = NovaDanger)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialMenuTarget = null }) { Text("Close") }
                }
            )
        } else {
            dialMenuTarget = null
        }
    }

    dialToEdit?.let { dial ->
        if (!FixedSpeedDials.isFixedDial(dial)) {
            var editTitle by remember(dial.id) { mutableStateOf(dial.title) }
            var editUrl by remember(dial.id) { mutableStateOf(dial.url) }
            var editError by remember { mutableStateOf<String?>(null) }
            AlertDialog(
                onDismissRequest = { dialToEdit = null },
                title = { Text("Edit Speed Dial") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = editTitle,
                            onValueChange = { editTitle = it; editError = null },
                            label = { Text("Name") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editUrl,
                            onValueChange = { editUrl = it; editError = null },
                            label = { Text("URL") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth()
                        )
                        editError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = NovaDanger)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val clean = editUrl.trim()
                        when {
                            editTitle.isBlank() -> editError = "Enter a site name."
                            !UrlUtils.isSafeNavigableUrl(clean) -> editError = "Enter a valid http/https URL."
                            FixedSpeedDials.isFixedUrl(clean) -> editError = "Google, GitHub, Cloudflare, and Archive are pinned."
                            else -> {
                                onUpdateSpeedDial(dial.copy(title = editTitle.trim(), url = clean))
                                dialToEdit = null
                            }
                        }
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { dialToEdit = null }) { Text("Cancel") }
                }
            )
        } else {
            dialToEdit = null
        }
    }

    dialToRemove?.let { dial ->
        if (!FixedSpeedDials.isFixedDial(dial)) {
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
        } else {
            dialToRemove = null
        }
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
    url: String,
    initial: String,
    isAddButton: Boolean,
    isFixed: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    var favicon by remember(url) {
        mutableStateOf(if (!isAddButton && url.isNotBlank()) FaviconCache.getMemoryCached(url) else null)
    }
    LaunchedEffect(url, isAddButton) {
        if (!isAddButton && url.isNotBlank() && favicon == null) {
            favicon = FaviconCache.load(context, url)
        }
    }

    val palette = listOf(
        Color(0xFF0E7490), Color(0xFF6D28D9), Color(0xFFBE185D),
        Color(0xFF0F766E), Color(0xFF1D4ED8), Color(0xFFB45309)
    )
    val tileColor = palette[abs(title.hashCode()) % palette.size]
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (isFixed) null else onLongClick
            )
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    when {
                        isAddButton -> MaterialTheme.colorScheme.surfaceContainerHigh
                        favicon != null -> MaterialTheme.colorScheme.surfaceContainerHigh
                        else -> tileColor.copy(alpha = 0.16f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            val loadedIcon = favicon
            when {
                isAddButton -> Icon(Icons.Outlined.Add, contentDescription = "Add speed dial", tint = MaterialTheme.colorScheme.primary)
                loadedIcon != null -> Image(
                    bitmap = loadedIcon.asImageBitmap(),
                    contentDescription = if (isFixed) "$title (pinned)" else "$title icon",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                else -> Text(
                    text = initial,
                    style = MaterialTheme.typography.titleLarge,
                    color = tileColor,
                    fontWeight = FontWeight.Bold
                )
            }
            if (isFixed && !isAddButton) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "Pinned site",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(8.dp)
                    )
                }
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

@Composable
private fun ClockDateWidgetCard(isOnHomeScreen: Boolean = true) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isOnHomeScreen) {
        if (!isOnHomeScreen) return@LaunchedEffect
        now = System.currentTimeMillis()
        while (true) {
            val msToNextMinute = (60_000L - (System.currentTimeMillis() % 60_000L)).coerceAtLeast(1_000L)
            delay(msToNextMinute)
            now = System.currentTimeMillis()
        }
    }
    val locale = remember { Locale.getDefault() }
    val timeText = remember(now, locale) {
        SimpleDateFormat("hh:mm a", locale).format(Date(now))
    }
    val dateText = remember(now, locale) {
        SimpleDateFormat("EEEE, d MMMM yyyy", locale).format(Date(now))
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("home_clock_widget")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = dateText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NotesWidgetCard(
    savedText: String,
    onSaveText: (String) -> Unit
) {
    var isNoteFocused by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf(TextFieldValue(savedText, TextRange(savedText.length))) }
    LaunchedEffect(savedText) {
        if (!isNoteFocused && noteDraft.text != savedText) {
            noteDraft = TextFieldValue(savedText, TextRange(savedText.length))
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("home_notes_widget")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Notes",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedTextField(
                value = noteDraft,
                onValueChange = { updated ->
                    noteDraft = updated
                    onSaveText(updated.text)
                },
                placeholder = { Text("Write a quick note…") },
                minLines = 2,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isNoteFocused = it.isFocused }
                    .testTag("home_notes_input")
            )
        }
    }
}
