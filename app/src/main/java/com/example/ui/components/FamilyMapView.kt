package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.FamilyMemberStatus
import com.example.data.MemberStatusLabel
import com.example.data.SafeZone
import com.example.service.DeviceTelemetry
import com.example.ui.theme.LocalEloStatusColors
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val DEFAULT_LAT = -23.5505
private const val DEFAULT_LNG = -46.6333

private const val ZONES_POLY_SOURCE_ID = "elo_zones_poly_source"
private const val ZONES_LABEL_SOURCE_ID = "elo_zones_label_source"
private const val CONNECTORS_SOURCE_ID = "elo_connectors_source"
private const val MEMBERS_SOURCE_ID = "elo_members_source"

private const val ZONES_FILL_LAYER_ID = "elo_zones_fill_layer"
private const val ZONES_LINE_LAYER_ID = "elo_zones_line_layer"
private const val ZONES_LABEL_LAYER_ID = "elo_zones_label_layer"
private const val CONNECTORS_LAYER_ID = "elo_connectors_layer"
private const val MEMBERS_HALO_LAYER_ID = "elo_members_halo_layer"
private const val MEMBERS_CIRCLE_LAYER_ID = "elo_members_circle_layer"
private const val MEMBERS_INITIAL_LAYER_ID = "elo_members_initial_layer"
private const val MEMBERS_NAME_LAYER_ID = "elo_members_name_layer"

private const val PROP_USER_ID = "userId"
private const val PROP_INITIAL = "initial"
private const val PROP_NAME = "name"
private const val PROP_COLOR = "color"
private const val PROP_RADIUS = "radius"
private const val PROP_HALO_RADIUS = "haloRadius"

internal enum class FamilyMapStyle(
    val label: String,
    val styleUri: String
) {
    LIBERTY(
        label = "Ruas",
        styleUri = "https://tiles.openfreemap.org/styles/liberty"
    ),
    BRIGHT(
        label = "Claro",
        styleUri = "https://tiles.openfreemap.org/styles/bright"
    )
}

internal object FamilyMapInitializer {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            MapLibre.getInstance(context.applicationContext)
            initialized = true
        }
    }
}

private data class MapOverlaySnapshot(
    val zonesPoly: FeatureCollection,
    val zonesLabel: FeatureCollection,
    val connectors: FeatureCollection,
    val members: FeatureCollection
)

/**
 * Interactive vector map powered by MapLibre Native (OpenGL ES + TextureView)
 * and OpenFreeMap free vector styles (no API key required, automatic SQLite offline cache).
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun FamilyMapView(
    members: List<FamilyMemberStatus>,
    safeZones: List<SafeZone>,
    currentUserId: String,
    selectedMemberId: String?,
    fallbackLat: Double,
    fallbackLng: Double,
    isOnline: Boolean,
    onMemberTapped: (FamilyMemberStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val statusColors = LocalEloStatusColors.current
    val currentOnMemberTapped by rememberUpdatedState(onMemberTapped)

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val primaryHex = remember(primaryColor) { colorToHex(primaryColor.toArgb()) }
    val surfaceHex = remember(surfaceColor) { colorToHex(surfaceColor.toArgb()) }
    val onSurfaceHex = remember(onSurfaceColor) { colorToHex(onSurfaceColor.toArgb()) }
    val liveHex = remember(statusColors.live) { colorToHex(statusColors.live.toArgb()) }
    val offlineHex = remember(statusColors.offline) { colorToHex(statusColors.offline.toArgb()) }
    val sosHex = remember(statusColors.sos) { colorToHex(statusColors.sos.toArgb()) }

    remember(context) {
        FamilyMapInitializer.ensureInitialized(context)
    }

    val validMembers = remember(members) {
        members.filter { !(it.latitude == 0.0 && it.longitude == 0.0) }
    }
    val currentValidMembers by rememberUpdatedState(validMembers)

    val validZones = remember(safeZones) {
        safeZones.filter { !(it.latitude == 0.0 && it.longitude == 0.0) }
    }
    val hasAnyRealCoords = validMembers.isNotEmpty() ||
        validZones.isNotEmpty() ||
        !(fallbackLat == 0.0 && fallbackLng == 0.0)

    val anchorLatLng = remember(validMembers, validZones, fallbackLat, fallbackLng) {
        val lat = when {
            validMembers.isNotEmpty() -> validMembers.map { it.latitude }.average()
            validZones.isNotEmpty() -> validZones.map { it.latitude }.average()
            fallbackLat != 0.0 -> fallbackLat
            else -> DEFAULT_LAT
        }
        val lng = when {
            validMembers.isNotEmpty() -> validMembers.map { it.longitude }.average()
            validZones.isNotEmpty() -> validZones.map { it.longitude }.average()
            fallbackLng != 0.0 -> fallbackLng
            else -> DEFAULT_LNG
        }
        LatLng(lat, lng)
    }

    val overlaySnapshot = remember(
        validMembers,
        validZones,
        currentUserId,
        selectedMemberId,
        isOnline,
        anchorLatLng,
        primaryHex,
        liveHex,
        offlineHex,
        sosHex
    ) {
        buildOverlaySnapshot(
            members = validMembers,
            safeZones = validZones,
            currentUserId = currentUserId,
            selectedMemberId = selectedMemberId,
            isOnline = isOnline,
            anchorLatLng = anchorLatLng,
            primaryHex = primaryHex,
            liveHex = liveHex,
            offlineHex = offlineHex,
            sosHex = sosHex
        )
    }
    val currentOverlaySnapshot by rememberUpdatedState(overlaySnapshot)

    var activeStyle by remember { mutableStateOf(FamilyMapStyle.LIBERTY) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyleRef by remember { mutableStateOf<Style?>(null) }
    var isLoadingStyle by remember { mutableStateOf(true) }
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }
    var autoTriedFallback by remember { mutableStateOf(false) }
    var hasAutoCentered by remember { mutableStateOf(false) }

    fun fitCameraToContent(map: MapLibreMap, animate: Boolean) {
        val points = buildList {
            validMembers.forEach { add(LatLng(it.latitude, it.longitude)) }
            validZones.forEach { add(LatLng(it.latitude, it.longitude)) }
        }
        val hasSpread = points.size >= 2 && (
            points.maxOf { it.latitude } - points.minOf { it.latitude } > 0.0005 ||
                points.maxOf { it.longitude } - points.minOf { it.longitude } > 0.0005
            )
        val update = when {
            hasSpread -> {
                val bounds = LatLngBounds.Builder().apply {
                    points.forEach { include(it) }
                }.build()
                CameraUpdateFactory.newLatLngBounds(bounds, 72)
            }
            points.isNotEmpty() -> {
                CameraUpdateFactory.newLatLngZoom(points.first(), 15.0)
            }
            else -> {
                CameraUpdateFactory.newLatLngZoom(anchorLatLng, if (hasAnyRealCoords) 14.5 else 12.5)
            }
        }
        if (animate) {
            map.animateCamera(update, 450)
        } else {
            map.moveCamera(update)
        }
    }

    fun installOrUpdateLayers(style: Style, snapshot: MapOverlaySnapshot) {
        val zonesPolySource = style.getSourceAs<GeoJsonSource>(ZONES_POLY_SOURCE_ID)
        if (zonesPolySource != null) {
            zonesPolySource.setGeoJson(snapshot.zonesPoly)
            style.getSourceAs<GeoJsonSource>(ZONES_LABEL_SOURCE_ID)?.setGeoJson(snapshot.zonesLabel)
            style.getSourceAs<GeoJsonSource>(CONNECTORS_SOURCE_ID)?.setGeoJson(snapshot.connectors)
            style.getSourceAs<GeoJsonSource>(MEMBERS_SOURCE_ID)?.setGeoJson(snapshot.members)
            return
        }

        style.addSource(GeoJsonSource(ZONES_POLY_SOURCE_ID, snapshot.zonesPoly))
        style.addSource(GeoJsonSource(ZONES_LABEL_SOURCE_ID, snapshot.zonesLabel))
        style.addSource(GeoJsonSource(CONNECTORS_SOURCE_ID, snapshot.connectors))
        style.addSource(GeoJsonSource(MEMBERS_SOURCE_ID, snapshot.members))

        style.addLayer(
            FillLayer(ZONES_FILL_LAYER_ID, ZONES_POLY_SOURCE_ID).withProperties(
                PropertyFactory.fillColor(primaryHex),
                PropertyFactory.fillOpacity(0.14f)
            )
        )
        style.addLayer(
            LineLayer(ZONES_LINE_LAYER_ID, ZONES_POLY_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(primaryHex),
                PropertyFactory.lineWidth(2.2f)
            )
        )
        style.addLayer(
            SymbolLayer(ZONES_LABEL_LAYER_ID, ZONES_LABEL_SOURCE_ID).withProperties(
                PropertyFactory.textField(Expression.get(PROP_NAME)),
                PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                PropertyFactory.textSize(11.5f),
                PropertyFactory.textColor(primaryHex),
                PropertyFactory.textHaloColor(surfaceHex),
                PropertyFactory.textHaloWidth(2.0f),
                PropertyFactory.textAllowOverlap(true),
                PropertyFactory.textIgnorePlacement(true)
            )
        )
        style.addLayer(
            LineLayer(CONNECTORS_LAYER_ID, CONNECTORS_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(primaryHex),
                PropertyFactory.lineOpacity(0.5f),
                PropertyFactory.lineWidth(2.4f)
            )
        )
        style.addLayer(
            CircleLayer(MEMBERS_HALO_LAYER_ID, MEMBERS_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(Expression.get(PROP_HALO_RADIUS)),
                PropertyFactory.circleColor(Expression.get(PROP_COLOR)),
                PropertyFactory.circleOpacity(0.24f),
                PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP)
            )
        )
        style.addLayer(
            CircleLayer(MEMBERS_CIRCLE_LAYER_ID, MEMBERS_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(Expression.get(PROP_RADIUS)),
                PropertyFactory.circleColor(Expression.get(PROP_COLOR)),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor(surfaceHex),
                PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP)
            )
        )
        style.addLayer(
            SymbolLayer(MEMBERS_INITIAL_LAYER_ID, MEMBERS_SOURCE_ID).withProperties(
                PropertyFactory.textField(Expression.get(PROP_INITIAL)),
                PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                PropertyFactory.textSize(13.5f),
                PropertyFactory.textColor("#FFFFFF"),
                PropertyFactory.textAllowOverlap(true),
                PropertyFactory.textIgnorePlacement(true)
            )
        )
        style.addLayer(
            SymbolLayer(MEMBERS_NAME_LAYER_ID, MEMBERS_SOURCE_ID).withProperties(
                PropertyFactory.textField(Expression.get(PROP_NAME)),
                PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                PropertyFactory.textSize(12f),
                PropertyFactory.textColor(onSurfaceHex),
                PropertyFactory.textHaloColor(surfaceHex),
                PropertyFactory.textHaloWidth(2.2f),
                PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                PropertyFactory.textOffset(arrayOf(0f, 1.8f)),
                PropertyFactory.textAllowOverlap(true),
                PropertyFactory.textIgnorePlacement(true)
            )
        )
    }

    fun loadStyle(map: MapLibreMap, targetStyle: FamilyMapStyle) {
        isLoadingStyle = true
        loadErrorMessage = null
        loadedStyleRef = null
        map.setStyle(Style.Builder().fromUri(targetStyle.styleUri)) { loaded ->
            loadedStyleRef = loaded
            isLoadingStyle = false
            loadErrorMessage = null
            installOrUpdateLayers(loaded, currentOverlaySnapshot)
        }
    }

    // Update GeoJSON sources whenever data changes
    LaunchedEffect(overlaySnapshot, loadedStyleRef) {
        val style = loadedStyleRef ?: return@LaunchedEffect
        installOrUpdateLayers(style, overlaySnapshot)
    }

    // Re-center once when real coordinates first become available
    LaunchedEffect(hasAnyRealCoords, validMembers.size, validZones.size, mapRef) {
        val map = mapRef ?: return@LaunchedEffect
        if (hasAnyRealCoords && !hasAutoCentered) {
            fitCameraToContent(map, animate = false)
            hasAutoCentered = true
        }
    }

    // Forward lifecycle events to MapLibre MapView
    DisposableEffect(lifecycleOwner, mapViewRef) {
        val mv = mapViewRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mv?.onStart()
                Lifecycle.Event.ON_RESUME -> mv?.onResume()
                Lifecycle.Event.ON_PAUSE -> mv?.onPause()
                Lifecycle.Event.ON_STOP -> mv?.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(modifier = modifier.clip(RoundedCornerShape(24.dp))) {
        AndroidView(
            factory = { ctx ->
                val options = MapLibreMapOptions.createFromAttributes(ctx)
                    .textureMode(true)
                    .attributionEnabled(false)
                    .logoEnabled(false)
                    .compassEnabled(false)
                    .camera(
                        CameraPosition.Builder()
                            .target(anchorLatLng)
                            .zoom(if (hasAnyRealCoords) 14.5 else 12.5)
                            .build()
                    )
                MapView(ctx, options).apply {
                    clipToOutline = true
                    onCreate(null)
                    onStart()
                    onResume()
                    // Allow panning inside MapScreen verticalScroll
                    setOnTouchListener { v, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                v.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                        false
                    }
                    addOnDidFailLoadingMapListener { error ->
                        if (loadedStyleRef == null) {
                            isLoadingStyle = false
                            if (activeStyle == FamilyMapStyle.LIBERTY && !autoTriedFallback) {
                                autoTriedFallback = true
                                activeStyle = FamilyMapStyle.BRIGHT
                                mapRef?.let { loadStyle(it, FamilyMapStyle.BRIGHT) }
                            } else {
                                loadErrorMessage = error?.takeIf { it.isNotBlank() }
                                    ?: "Falha ao carregar o mapa"
                            }
                        }
                    }
                    addOnDidFinishLoadingStyleListener {
                        isLoadingStyle = false
                        loadErrorMessage = null
                    }
                    getMapAsync { map ->
                        mapRef = map
                        map.uiSettings.isRotateGesturesEnabled = false
                        map.uiSettings.isTiltGesturesEnabled = false
                        map.setMinZoomPreference(2.0)
                        map.setMaxZoomPreference(19.0)
                        map.addOnMapClickListener { clickedLatLng ->
                            val screenPoint = map.projection.toScreenLocation(clickedLatLng)
                            val features = map.queryRenderedFeatures(
                                screenPoint,
                                MEMBERS_CIRCLE_LAYER_ID,
                                MEMBERS_INITIAL_LAYER_ID
                            )
                            val userId = features.firstOrNull()
                                ?.takeIf { it.hasProperty(PROP_USER_ID) }
                                ?.getStringProperty(PROP_USER_ID)
                            val tapped = currentValidMembers.firstOrNull { it.userId == userId }
                            if (tapped != null) {
                                currentOnMemberTapped(tapped)
                                true
                            } else {
                                false
                            }
                        }
                        loadStyle(map, activeStyle)
                    }
                    mapViewRef = this
                }
            },
            onRelease = { mv ->
                loadedStyleRef = null
                mapRef = null
                if (mapViewRef === mv) {
                    mapViewRef = null
                }
                mv.onPause()
                mv.onStop()
                mv.onDestroy()
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("family_osm_map")
        )

        // Attribution + layer switcher row (top-left)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = "© OpenFreeMap © OSM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(50),
                onClick = {
                    val next = if (activeStyle == FamilyMapStyle.LIBERTY) {
                        FamilyMapStyle.BRIGHT
                    } else {
                        FamilyMapStyle.LIBERTY
                    }
                    activeStyle = next
                    autoTriedFallback = true
                    mapRef?.let { loadStyle(it, next) }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("map_layer_toggle_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = "Alternar estilo do mapa",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = activeStyle.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Loading indicator pill (only while style is loading initially)
        if (isLoadingStyle && loadErrorMessage == null) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("map_loading_indicator")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Carregando mapa...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Error banner if style fails to load
        if (loadErrorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp)
                    .testTag("map_tile_error_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = statusColors.offline,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (!isOnline) {
                            "Sem internet para baixar o mapa."
                        } else {
                            "Não foi possível carregar o mapa."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(
                        onClick = {
                            val next = if (activeStyle == FamilyMapStyle.LIBERTY) {
                                FamilyMapStyle.BRIGHT
                            } else {
                                FamilyMapStyle.LIBERTY
                            }
                            activeStyle = next
                            autoTriedFallback = true
                            mapRef?.let { loadStyle(it, next) }
                        },
                        modifier = Modifier.testTag("map_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Tentar carregar o mapa novamente",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tentar")
                    }
                }
            }
        }

        // Coordinates chip (bottom-left)
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Text(
                text = if (hasAnyRealCoords) {
                    DeviceTelemetry.formatCoordinates(anchorLatLng.latitude, anchorLatLng.longitude)
                } else {
                    "Aguardando sinal GPS..."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }

        // Zoom + / - buttons (top-right, 48dp touch targets)
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = { mapRef?.animateCamera(CameraUpdateFactory.zoomIn(), 220) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ),
                modifier = Modifier.testTag("map_zoom_in_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Aproximar mapa"
                )
            }
            FilledTonalIconButton(
                onClick = { mapRef?.animateCamera(CameraUpdateFactory.zoomOut(), 220) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ),
                modifier = Modifier.testTag("map_zoom_out_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Afastar mapa"
                )
            }
        }

        // Recenter button (bottom-right, 48dp touch target)
        FilledTonalIconButton(
            onClick = { mapRef?.let { fitCameraToContent(it, animate = true) } },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            ),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .testTag("recenter_map_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.MyLocation,
                contentDescription = "Centralizar mapa da família"
            )
        }
    }
}

private fun buildOverlaySnapshot(
    members: List<FamilyMemberStatus>,
    safeZones: List<SafeZone>,
    currentUserId: String,
    selectedMemberId: String?,
    isOnline: Boolean,
    anchorLatLng: LatLng,
    primaryHex: String,
    liveHex: String,
    offlineHex: String,
    sosHex: String
): MapOverlaySnapshot {
    val zonePolys = safeZones.map { zone ->
        Feature.fromGeometry(
            createGeodesicCirclePolygon(
                centerLat = zone.latitude,
                centerLng = zone.longitude,
                radiusMeters = zone.radiusMeters.coerceAtLeast(50.0)
            )
        ).apply {
            addStringProperty(PROP_NAME, zone.name)
        }
    }
    val zoneLabels = safeZones.map { zone ->
        Feature.fromGeometry(Point.fromLngLat(zone.longitude, zone.latitude)).apply {
            addStringProperty(PROP_NAME, zone.name.take(20))
        }
    }

    val connectorFeatures = buildList {
        val selfMember = members.firstOrNull { it.userId == currentUserId }
        if (selfMember != null) {
            val selfPoint = Point.fromLngLat(selfMember.longitude, selfMember.latitude)
            members.filter { it.userId != currentUserId }.forEach { other ->
                add(
                    Feature.fromGeometry(
                        LineString.fromLngLats(
                            listOf(selfPoint, Point.fromLngLat(other.longitude, other.latitude))
                        )
                    )
                )
            }
        }
    }

    val memberFeatures = if (members.isNotEmpty()) {
        members.map { member ->
            val isSelf = member.userId == currentUserId
            val isSelected = member.userId == selectedMemberId
            val hexColor = when (member.parsedStatus) {
                MemberStatusLabel.SOS -> sosHex
                MemberStatusLabel.OFFLINE -> offlineHex
                MemberStatusLabel.ONLINE, MemberStatusLabel.CHECKED_IN ->
                    if (isSelf && !isOnline) offlineHex
                    else if (isSelf) primaryHex
                    else liveHex
                MemberStatusLabel.MOVING -> primaryHex
            }
            val initial = member.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "F"
            val shortName = if (isSelf) "Você" else member.displayName.substringBefore(" ").take(14)
            Feature.fromGeometry(Point.fromLngLat(member.longitude, member.latitude)).apply {
                addStringProperty(PROP_USER_ID, member.userId)
                addStringProperty(PROP_INITIAL, initial)
                addStringProperty(PROP_NAME, shortName)
                addStringProperty(PROP_COLOR, hexColor)
                addNumberProperty(PROP_RADIUS, if (isSelected) 18.0 else 15.0)
                addNumberProperty(PROP_HALO_RADIUS, if (isSelected) 28.0 else 22.0)
            }
        }
    } else {
        listOf(
            Feature.fromGeometry(Point.fromLngLat(anchorLatLng.longitude, anchorLatLng.latitude)).apply {
                addStringProperty(PROP_USER_ID, "")
                addStringProperty(PROP_INITIAL, "•")
                addStringProperty(PROP_NAME, "Você")
                addStringProperty(PROP_COLOR, primaryHex)
                addNumberProperty(PROP_RADIUS, 13.0)
                addNumberProperty(PROP_HALO_RADIUS, 21.0)
            }
        )
    }

    return MapOverlaySnapshot(
        zonesPoly = FeatureCollection.fromFeatures(zonePolys),
        zonesLabel = FeatureCollection.fromFeatures(zoneLabels),
        connectors = FeatureCollection.fromFeatures(connectorFeatures),
        members = FeatureCollection.fromFeatures(memberFeatures)
    )
}

private fun createGeodesicCirclePolygon(
    centerLat: Double,
    centerLng: Double,
    radiusMeters: Double,
    steps: Int = 48
): Polygon {
    val earthRadiusMeters = 6_371_000.0
    val latRad = Math.toRadians(centerLat)
    val lngRad = Math.toRadians(centerLng)
    val dByR = radiusMeters / earthRadiusMeters
    val ring = ArrayList<Point>(steps + 1)
    for (i in 0..steps) {
        val bearing = (2.0 * PI * i) / steps
        val pLat = kotlin.math.asin(
            sin(latRad) * cos(dByR) + cos(latRad) * sin(dByR) * cos(bearing)
        )
        val pLng = lngRad + kotlin.math.atan2(
            sin(bearing) * sin(dByR) * cos(latRad),
            cos(dByR) - sin(latRad) * sin(pLat)
        )
        ring.add(Point.fromLngLat(Math.toDegrees(pLng), Math.toDegrees(pLat)))
    }
    return Polygon.fromLngLats(listOf(ring))
}

private fun colorToHex(argb: Int): String = String.format("#%06X", 0xFFFFFF and argb)
