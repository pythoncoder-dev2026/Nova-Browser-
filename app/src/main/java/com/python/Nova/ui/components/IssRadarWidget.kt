package com.python.Nova.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.python.Nova.iss.IssRadarMapConstants
import com.python.Nova.logging.DevLogger
import com.python.Nova.model.IssRadarState
import com.python.Nova.network.WidgetsDataClient
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.NovaAmber
import com.python.Nova.ui.theme.NovaCyan
import com.python.Nova.ui.theme.NovaDanger
import com.python.Nova.ui.theme.NovaEmerald
import com.python.Nova.ui.theme.NovaViolet
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private data class ReferenceLocation(
    val lat: Double,
    val lon: Double,
    val label: String,
    val isDeviceGps: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IssRadarWidgetCard(
    state: IssRadarState,
    cityName: String,
    cityLat: Double,
    cityLon: Double,
    isOnline: Boolean,
    isOnHomeScreen: Boolean,
    isCardVisible: Boolean,
    onPollTick: () -> Unit,
    onManualRefresh: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                isResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var followIss by remember { mutableStateOf(true) }
    var showFullScreen by remember { mutableStateOf(false) }
    var deviceLocation by remember { mutableStateOf<ReferenceLocation?>(null) }
    var locationNotice by remember { mutableStateOf<String?>(null) }
    var mapRef by remember { mutableStateOf<WebView?>(null) }
    val isDark = isSystemInDarkTheme()

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fetchDeviceCoarseLocation(context) { loc ->
                if (loc != null) {
                    deviceLocation = ReferenceLocation(
                        lat = loc.latitude,
                        lon = loc.longitude,
                        label = "My location",
                        isDeviceGps = true
                    )
                    locationNotice = null
                } else {
                    locationNotice = "Device location unavailable — showing distance from $cityName."
                }
            }
        } else {
            locationNotice = "Location permission denied — showing distance from $cityName."
        }
    }

    val requestUseMyLocation = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            fetchDeviceCoarseLocation(context) { loc ->
                if (loc != null) {
                    deviceLocation = ReferenceLocation(
                        lat = loc.latitude,
                        lon = loc.longitude,
                        label = "My location",
                        isDeviceGps = true
                    )
                    locationNotice = null
                } else {
                    locationNotice = "Device location unavailable — showing distance from $cityName."
                }
            }
        } else {
            locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    val activeRef = deviceLocation ?: ReferenceLocation(
        lat = cityLat,
        lon = cityLon,
        label = cityName.ifBlank { "My city" },
        isDeviceGps = false
    )

    // Poll every 5 seconds strictly while the widget (or its full-screen view) is visible and app is resumed.
    val shouldPoll = isResumed && ((isOnHomeScreen && isCardVisible) || showFullScreen)
    LaunchedEffect(shouldPoll) {
        if (!shouldPoll) return@LaunchedEffect
        while (true) {
            onPollTick()
            delay(5_000L)
        }
    }

    val distanceKm = remember(state.hasData, state.latitude, state.longitude, activeRef.lat, activeRef.lon) {
        if (!state.hasData) null
        else WidgetsDataClient.haversineDistanceKm(
            state.latitude,
            state.longitude,
            activeRef.lat,
            activeRef.lon
        )
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_iss_radar_widget")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.hasData && state.visibility == "daylight") NovaAmber.copy(alpha = 0.16f)
                            else NovaViolet.copy(alpha = 0.18f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = if (state.hasData && state.visibility == "daylight") NovaAmber else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "ISS Radar",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (state.hasData) {
                            VisibilityBadge(visibility = state.visibility)
                        }
                    }
                    Text(
                        text = formatStatusSubtitle(state, isOnline),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!isOnline || state.error != null) NovaDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showFullScreen = true },
                    modifier = Modifier.testTag("iss_fullscreen_button")
                ) {
                    Icon(
                        Icons.Outlined.Fullscreen,
                        contentDescription = "Open ISS Radar full screen",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onManualRefresh,
                    modifier = Modifier.testTag("iss_refresh_button")
                ) {
                    if (state.isLoading && !state.hasData) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = "Refresh ISS position",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Leaflet World Map (inline preview — non-dragging so LazyColumn scroll stays buttery smooth!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDark) Color(0xFF0B1220) else Color(0xFFDCE8F5))
            ) {
                IssLeafletMapView(
                    state = state,
                    refLocation = activeRef,
                    followIss = followIss,
                    isDark = isDark,
                    interactive = false,
                    onWebViewReady = { mapRef = it },
                    onOpenUrl = onOpenUrl,
                    modifier = Modifier.fillMaxSize()
                )
                // Tapping the inline preview opens full-screen interactive map without hijacking vertical scroll.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(bottom = 22.dp)
                        .clickable { showFullScreen = true }
                )
                // Compact zoom controls overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { mapRef?.evaluateJavascript("window.NovaIss && window.NovaIss.zoomIn();", null) },
                        modifier = Modifier.testTag("iss_zoom_in_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalIconButton(
                        onClick = { mapRef?.evaluateJavascript("window.NovaIss && window.NovaIss.zoomOut();", null) },
                        modifier = Modifier.testTag("iss_zoom_out_button")
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                    }
                }
                if (!state.hasData && (!isOnline || state.error != null)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.WifiOff, contentDescription = null, tint = NovaDanger, modifier = Modifier.size(18.dp))
                            Text(
                                text = state.error ?: "Offline — unable to fetch live ISS data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Telemetry grid (real data only)
            if (state.hasData) {
                IssTelemetryGrid(
                    state = state,
                    distanceKm = distanceKm,
                    referenceLabel = activeRef.label
                )
            } else if (!state.isLoading) {
                Text(
                    text = state.error ?: "Waiting for live telemetry from api.wheretheiss.at…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            locationNotice?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Controls bar
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = followIss,
                    onClick = {
                        followIss = !followIss
                        mapRef?.evaluateJavascript("window.NovaIss && window.NovaIss.setFollow($followIss);", null)
                    },
                    label = { Text("Follow ISS") },
                    leadingIcon = {
                        Icon(Icons.Outlined.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("iss_follow_toggle")
                )
                if (activeRef.isDeviceGps) {
                    OutlinedButton(
                        onClick = {
                            deviceLocation = null
                            locationNotice = null
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("iss_use_city_button")
                    ) {
                        Icon(Icons.Outlined.LocationCity, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use $cityName", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    OutlinedButton(
                        onClick = requestUseMyLocation,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("iss_use_my_location_button")
                    ) {
                        Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use my location")
                    }
                }
                FilledTonalButton(
                    onClick = { showFullScreen = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("iss_open_fullscreen_cta")
                ) {
                    Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Full screen")
                }
            }
        }
    }

    if (showFullScreen) {
        IssRadarFullScreenDialog(
            state = state,
            refLocation = activeRef,
            cityName = cityName,
            distanceKm = distanceKm,
            followIss = followIss,
            isOnline = isOnline,
            isDark = isDark,
            locationNotice = locationNotice,
            onToggleFollow = { followIss = !followIss },
            onUseMyLocation = requestUseMyLocation,
            onUseCity = {
                deviceLocation = null
                locationNotice = null
            },
            onRefresh = onManualRefresh,
            onOpenUrl = { url ->
                showFullScreen = false
                onOpenUrl(url)
            },
            onDismiss = { showFullScreen = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IssRadarFullScreenDialog(
    state: IssRadarState,
    refLocation: ReferenceLocation,
    cityName: String,
    distanceKm: Double?,
    followIss: Boolean,
    isOnline: Boolean,
    isDark: Boolean,
    locationNotice: String?,
    onToggleFollow: () -> Unit,
    onUseMyLocation: () -> Unit,
    onUseCity: () -> Unit,
    onRefresh: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var fullMapRef by remember { mutableStateOf<WebView?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("iss_fullscreen_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("iss_fullscreen_close")) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close full screen ISS Radar")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "ISS Radar",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (state.hasData) VisibilityBadge(visibility = state.visibility)
                        }
                        Text(
                            formatStatusSubtitle(state, isOnline),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!isOnline || state.error != null) NovaDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        if (state.isLoading && !state.hasData) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh ISS position")
                        }
                    }
                }

                // Full interactive Leaflet map
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(if (isDark) Color(0xFF0B1220) else Color(0xFFDCE8F5))
                ) {
                    IssLeafletMapView(
                        state = state,
                        refLocation = refLocation,
                        followIss = followIss,
                        isDark = isDark,
                        interactive = true,
                        onWebViewReady = {
                            fullMapRef = it
                            it.evaluateJavascript("window.NovaIss && window.NovaIss.invalidate();", null)
                        },
                        onOpenUrl = onOpenUrl,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { fullMapRef?.evaluateJavascript("window.NovaIss && window.NovaIss.zoomIn();", null) }
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Zoom in")
                        }
                        FilledTonalIconButton(
                            onClick = { fullMapRef?.evaluateJavascript("window.NovaIss && window.NovaIss.zoomOut();", null) }
                        ) {
                            Icon(Icons.Outlined.Remove, contentDescription = "Zoom out")
                        }
                    }
                    // Legend pill
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendItem(color = NovaCyan, label = "Recent")
                            LegendItem(color = NovaAmber, label = "Predicted")
                            LegendItem(color = NovaEmerald, label = refLocation.label)
                        }
                    }
                }

                // Bottom telemetry + controls sheet
                Surface(
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.hasData) {
                            IssTelemetryGrid(
                                state = state,
                                distanceKm = distanceKm,
                                referenceLabel = refLocation.label
                            )
                        } else {
                            Text(
                                text = state.error ?: "Waiting for live telemetry from api.wheretheiss.at…",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.error != null) NovaDanger else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        locationNotice?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = followIss,
                                onClick = {
                                    onToggleFollow()
                                    val next = !followIss
                                    fullMapRef?.evaluateJavascript("window.NovaIss && window.NovaIss.setFollow($next);", null)
                                },
                                label = { Text("Follow ISS") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                            if (refLocation.isDeviceGps) {
                                OutlinedButton(onClick = onUseCity) {
                                    Icon(Icons.Outlined.LocationCity, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Use $cityName")
                                }
                            } else {
                                OutlinedButton(onClick = onUseMyLocation) {
                                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Use my location")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun VisibilityBadge(visibility: String) {
    val isDay = visibility == "daylight"
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isDay) NovaAmber.copy(alpha = 0.16f) else NovaViolet.copy(alpha = 0.2f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isDay) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                contentDescription = null,
                tint = if (isDay) NovaAmber else NovaViolet,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (isDay) "Daylight" else "Eclipse",
                style = MaterialTheme.typography.labelSmall,
                color = if (isDay) NovaAmber else NovaViolet,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun IssTelemetryGrid(
    state: IssRadarState,
    distanceKm: Double?,
    referenceLabel: String
) {
    val latStr = formatCoord(state.latitude, "N", "S")
    val lonStr = formatCoord(state.longitude, "E", "W")
    val altStr = String.format(Locale.US, "%.1f km", state.altitudeKm)
    val speedStr = String.format(Locale.US, "%,.0f km/h", state.velocityKmh)
    val distStr = distanceKm?.let { String.format(Locale.US, "%,.0f km", it) } ?: "—"
    val footprintStr = if (state.footprintKm > 0.0) String.format(Locale.US, "%,.0f km Ø", state.footprintKm) else "—"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TelemetryCell("Latitude", latStr, Modifier.weight(1f))
            TelemetryCell("Longitude", lonStr, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TelemetryCell("Altitude", altStr, Modifier.weight(1f))
            TelemetryCell("Speed", speedStr, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TelemetryCell("From $referenceLabel", distStr, Modifier.weight(1f))
            TelemetryCell("Visibility footprint", footprintStr, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TelemetryCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun IssLeafletMapView(
    state: IssRadarState,
    refLocation: ReferenceLocation,
    followIss: Boolean,
    isDark: Boolean,
    interactive: Boolean,
    onWebViewReady: (WebView) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val assetLoader = remember(context) { IssRadarMapConstants.createAssetLoader(context) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }

    fun pushStateToMap(wv: WebView) {
        wv.evaluateJavascript("window.NovaIss && window.NovaIss.setTheme($isDark);", null)
        wv.evaluateJavascript("window.NovaIss && window.NovaIss.setInteractive($interactive);", null)
        wv.evaluateJavascript("window.NovaIss && window.NovaIss.setFollow($followIss);", null)
        val safeLabel = JSONObject.quote(refLocation.label)
        wv.evaluateJavascript(
            "window.NovaIss && window.NovaIss.setUserLocation(${refLocation.lat}, ${refLocation.lon}, $safeLabel);",
            null
        )
        if (state.hasData) {
            val payload = JSONObject().apply {
                put("lat", state.latitude)
                put("lon", state.longitude)
                put("visibility", state.visibility.ifBlank { "eclipsed" })
                put("footprintKm", state.footprintKm)
                put("recent", JSONArray().apply {
                    state.recentPath.forEach { pt ->
                        put(JSONArray().put(pt.latitude).put(pt.longitude))
                    }
                })
                put("predicted", JSONArray().apply {
                    state.predictedPath.forEach { pt ->
                        put(JSONArray().put(pt.latitude).put(pt.longitude))
                    }
                })
            }.toString()
            wv.evaluateJavascript("window.NovaIss && window.NovaIss.updateIss($payload);", null)
        }
    }

    LaunchedEffect(
        pageLoaded,
        state.latitude,
        state.longitude,
        state.visibility,
        state.footprintKm,
        state.recentPath,
        state.predictedPath,
        followIss,
        isDark,
        interactive,
        refLocation.lat,
        refLocation.lon,
        refLocation.label
    ) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (pageLoaded) pushStateToMap(wv)
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(if (isDark) AndroidColor.parseColor("#0a1428") else AndroidColor.parseColor("#cfe3f6"))
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                // Force JS, DOM storage, and image loading for this internal page regardless of
                // Site Settings, ad blocker, data saver, or "block images".
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    loadsImagesAutomatically = true
                    blockNetworkImage = false
                    blockNetworkLoads = false
                    allowFileAccess = false
                    allowContentAccess = false
                    useWideViewPort = false
                    loadWithOverviewMode = false
                    setSupportZoom(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = "NovaBrowser/1.0 (com.python.Nova; ISS Radar)"
                }
                addOnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                    if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                        (v as? WebView)?.evaluateJavascript("window.NovaIss && window.NovaIss.invalidate();", null)
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        val msg = consoleMessage ?: return false
                        val formatted = "${msg.message()} (${msg.sourceId()}:${msg.lineNumber()})"
                        when (msg.messageLevel()) {
                            ConsoleMessage.MessageLevel.ERROR -> DevLogger.error("IssRadarMap", formatted)
                            ConsoleMessage.MessageLevel.WARNING -> DevLogger.warn("IssRadarMap", formatted)
                            else -> Unit
                        }
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest
                    ): WebResourceResponse {
                        return IssRadarMapConstants.interceptRequest(assetLoader, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest
                    ): Boolean {
                        val url = request.url ?: return true
                        if (IssRadarMapConstants.isMapOrigin(url)) return false
                        // Open OpenStreetMap attribution links cleanly in a normal browser tab.
                        if (url.scheme.equals("https", ignoreCase = true) || url.scheme.equals("http", ignoreCase = true)) {
                            onOpenUrl(url.toString())
                        }
                        return true
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        DevLogger.error(
                            "IssRadarMap",
                            "WebView error (${error?.errorCode}): ${error?.description} for ${request?.url}"
                        )
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        super.onReceivedHttpError(view, request, errorResponse)
                        if ((errorResponse?.statusCode ?: 0) >= 400) {
                            DevLogger.warn(
                                "IssRadarMap",
                                "HTTP ${errorResponse?.statusCode} for ${request?.url}"
                            )
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        pageLoaded = true
                        view?.let { wv ->
                            pushStateToMap(wv)
                            wv.postDelayed({
                                wv.evaluateJavascript("window.NovaIss && window.NovaIss.invalidate();", null)
                            }, 180L)
                        }
                    }
                }
                loadUrl(IssRadarMapConstants.MAP_URL)
                webViewRef = this
                onWebViewReady(this)
            }
        },
        update = { wv ->
            wv.setBackgroundColor(if (isDark) AndroidColor.parseColor("#0a1428") else AndroidColor.parseColor("#cfe3f6"))
        },
        modifier = modifier
    )

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                webChromeClient = null
                webViewClient = WebViewClient()
                destroy()
            }
            webViewRef = null
        }
    }
}

private fun formatCoord(value: Double, posHemisphere: String, negHemisphere: String): String {
    val dir = if (value >= 0.0) posHemisphere else negHemisphere
    return String.format(Locale.US, "%.4f° %s", abs(value), dir)
}

private fun formatStatusSubtitle(state: IssRadarState, isOnline: Boolean): String {
    val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val updated = if (state.updatedAtMillis > 0L) "Updated ${timeFmt.format(Date(state.updatedAtMillis))}" else null
    return when {
        !isOnline && !state.hasData -> "Offline • No live ISS data"
        !isOnline && updated != null -> "Offline • Last: $updated"
        state.error != null && updated != null -> "${state.error} • Last: $updated"
        state.error != null -> state.error
        state.isLoading && !state.hasData -> "Connecting to api.wheretheiss.at…"
        updated != null -> "Live • $updated • every 5s"
        else -> "Live orbital tracking (no API key)"
    }
}

@SuppressLint("MissingPermission")
private fun fetchDeviceCoarseLocation(context: Context, onResult: (Location?) -> Unit) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null) {
        onResult(null)
        return
    }
    val hasCoarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasCoarse) {
        onResult(null)
        return
    }
    val bestLastKnown = listOf(
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
        LocationManager.GPS_PROVIDER
    ).mapNotNull { provider ->
        runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
    }.maxByOrNull { it.time }

    if (bestLastKnown != null) {
        onResult(bestLastKnown)
        return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) {
            onResult(null)
            return
        }
        val signal = CancellationSignal()
        runCatching {
            lm.getCurrentLocation(
                provider,
                signal,
                ContextCompat.getMainExecutor(context)
            ) { loc -> onResult(loc) }
        }.onFailure { onResult(null) }
    } else {
        onResult(null)
    }
}
