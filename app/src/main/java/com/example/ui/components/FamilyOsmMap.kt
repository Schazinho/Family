package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.FamilyMemberStatus
import com.example.data.MemberStatusLabel
import com.example.data.SafeZone
import com.example.service.DeviceTelemetry
import com.example.ui.theme.LocalEloStatusColors
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.File
import kotlin.math.max
import kotlin.math.min

private const val DEFAULT_LAT = -23.5505
private const val DEFAULT_LNG = -46.6333

private object OsmConfigInitializer {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            val config = Configuration.getInstance()
            config.userAgentValue = "${appCtx.packageName}/${BuildConfig.VERSION_NAME} (EduKellyFamily Android)"
            val baseDir = File(appCtx.filesDir, "osmdroid").apply { mkdirs() }
            val cacheDir = File(appCtx.cacheDir, "osmdroid/tiles").apply { mkdirs() }
            config.osmdroidBasePath = baseDir
            config.osmdroidTileCache = cacheDir
            config.tileFileSystemCacheMaxBytes = 100L * 1024L * 1024L
            config.tileFileSystemCacheTrimBytes = 80L * 1024L * 1024L
            config.tileDownloadThreads = 4
            initialized = true
        }
    }
}

/**
 * Interactive real OpenStreetMap view backed by osmdroid with automatic internal
 * disk tile caching so previously viewed streets remain visible offline.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun FamilyOsmMap(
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
    val primaryColor = MaterialTheme.colorScheme.primary.toArgb()
    val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val liveColor = statusColors.live.toArgb()
    val offlineColor = statusColors.offline.toArgb()
    val sosColor = statusColors.sos.toArgb()

    remember(context) {
        OsmConfigInitializer.ensureInitialized(context)
    }

    val validMembers = remember(members) {
        members.filter { !(it.latitude == 0.0 && it.longitude == 0.0) }
    }
    val validZones = remember(safeZones) {
        safeZones.filter { !(it.latitude == 0.0 && it.longitude == 0.0) }
    }
    val hasAnyRealCoords = validMembers.isNotEmpty() ||
        validZones.isNotEmpty() ||
        !(fallbackLat == 0.0 && fallbackLng == 0.0)

    val anchorPoint = remember(validMembers, validZones, fallbackLat, fallbackLng) {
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
        GeoPoint(lat, lng)
    }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var hasAutoCentered by remember { mutableStateOf(false) }

    fun fitCameraToContent(map: MapView, animate: Boolean) {
        val points = buildList {
            validMembers.forEach { add(GeoPoint(it.latitude, it.longitude)) }
            validZones.forEach { add(GeoPoint(it.latitude, it.longitude)) }
        }
        when {
            points.size >= 2 -> {
                if (map.width == 0 || map.height == 0) {
                    map.post { fitCameraToContent(map, animate = false) }
                    return
                }
                var minLat = Double.MAX_VALUE
                var maxLat = -Double.MAX_VALUE
                var minLng = Double.MAX_VALUE
                var maxLng = -Double.MAX_VALUE
                points.forEach { p ->
                    minLat = min(minLat, p.latitude)
                    maxLat = max(maxLat, p.latitude)
                    minLng = min(minLng, p.longitude)
                    maxLng = max(maxLng, p.longitude)
                }
                val latPad = max(0.0025, (maxLat - minLat) * 0.35)
                val lngPad = max(0.0025, (maxLng - minLng) * 0.35)
                val box = BoundingBox(
                    (maxLat + latPad).coerceAtMost(85.0),
                    (maxLng + lngPad).coerceAtMost(180.0),
                    (minLat - latPad).coerceAtLeast(-85.0),
                    (minLng - lngPad).coerceAtLeast(-180.0)
                )
                try {
                    map.zoomToBoundingBox(box, animate, 64)
                } catch (_: Exception) {
                    map.controller.setZoom(15.0)
                    map.controller.setCenter(anchorPoint)
                }
            }
            points.size == 1 -> {
                val target = points.first()
                if (animate) {
                    map.controller.animateTo(target, 15.5, 450L)
                } else {
                    map.controller.setZoom(15.5)
                    map.controller.setCenter(target)
                }
            }
            else -> {
                if (animate) {
                    map.controller.animateTo(anchorPoint, 14.5, 450L)
                } else {
                    map.controller.setZoom(14.5)
                    map.controller.setCenter(anchorPoint)
                }
            }
        }
    }

    // Properly forward Android lifecycle events to MapView
    DisposableEffect(lifecycleOwner, mapViewRef) {
        val map = mapViewRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map?.onResume()
                Lifecycle.Event.ON_PAUSE -> map?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Re-center once when real coordinates first become available
    LaunchedEffect(hasAnyRealCoords, validMembers.size, validZones.size, mapViewRef) {
        val map = mapViewRef ?: return@LaunchedEffect
        if (hasAnyRealCoords && !hasAutoCentered) {
            fitCameraToContent(map, animate = false)
            hasAutoCentered = true
        }
    }

    Box(modifier = modifier.clip(RoundedCornerShape(24.dp))) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    minZoomLevel = 3.0
                    maxZoomLevel = 20.0
                    isTilesScaledToDpi = true
                    controller.setZoom(if (hasAnyRealCoords) 15.5 else 13.5)
                    controller.setCenter(anchorPoint)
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
                    onResume()
                    mapViewRef = this
                }
            },
            update = { map ->
                // Clear old overlays and redraw current state
                map.overlays.clear()

                val density = map.resources.displayMetrics.density

                // 1. Safe Zone geofence circles + label chips
                validZones.forEach { zone ->
                    val center = GeoPoint(zone.latitude, zone.longitude)
                    val circle = Polygon(map).apply {
                        points = Polygon.pointsAsCircle(center, zone.radiusMeters.coerceAtLeast(50.0))
                        fillPaint.color = withAlpha(primaryColor, 34)
                        outlinePaint.color = withAlpha(primaryColor, 180)
                        outlinePaint.strokeWidth = 2.5f * density
                        title = zone.name
                    }
                    map.overlays.add(circle)

                    val zoneMarker = Marker(map).apply {
                        position = center
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createZoneLabelDrawable(
                            context = map.context,
                            label = zone.name,
                            accentColor = primaryColor,
                            bgColor = surfaceColor
                        )
                        setOnMarkerClickListener { _, _ -> true }
                    }
                    map.overlays.add(zoneMarker)
                }

                // 2. Connector lines between self and other family members
                val selfMember = validMembers.firstOrNull { it.userId == currentUserId }
                if (selfMember != null) {
                    val selfPoint = GeoPoint(selfMember.latitude, selfMember.longitude)
                    validMembers.filter { it.userId != currentUserId }.forEach { other ->
                        val line = Polyline(map).apply {
                            addPoint(selfPoint)
                            addPoint(GeoPoint(other.latitude, other.longitude))
                            outlinePaint.color = withAlpha(primaryColor, 110)
                            outlinePaint.strokeWidth = 2.5f * density
                        }
                        map.overlays.add(line)
                    }
                }

                // 3. Family member pins
                validMembers.forEach { member ->
                    val isSelf = member.userId == currentUserId
                    val isSelected = member.userId == selectedMemberId
                    val pinColor = when (member.parsedStatus) {
                        MemberStatusLabel.SOS -> sosColor
                        MemberStatusLabel.OFFLINE -> offlineColor
                        MemberStatusLabel.ONLINE, MemberStatusLabel.CHECKED_IN ->
                            if (isSelf && !isOnline) offlineColor
                            else if (isSelf) primaryColor
                            else liveColor
                        MemberStatusLabel.MOVING -> primaryColor
                    }
                    val initial = member.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "F"
                    val shortName = if (isSelf) "Você" else member.displayName.substringBefore(" ").take(14)

                    val marker = Marker(map).apply {
                        position = GeoPoint(member.latitude, member.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createMemberPinDrawable(
                            context = map.context,
                            initial = initial,
                            name = shortName,
                            pinColor = pinColor,
                            surfaceColor = surfaceColor,
                            textColor = onSurfaceColor,
                            selected = isSelected
                        )
                        title = member.displayName
                        setOnMarkerClickListener { _, _ ->
                            onMemberTapped(member)
                            true
                        }
                    }
                    map.overlays.add(marker)
                }

                // 4. Fallback center dot if no GPS fix yet
                if (validMembers.isEmpty()) {
                    val placeholder = Marker(map).apply {
                        position = anchorPoint
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createMemberPinDrawable(
                            context = map.context,
                            initial = "•",
                            name = "Você",
                            pinColor = primaryColor,
                            surfaceColor = surfaceColor,
                            textColor = onSurfaceColor,
                            selected = false
                        )
                        setOnMarkerClickListener { _, _ -> true }
                    }
                    map.overlays.add(placeholder)
                }

                map.invalidate()
            },
            onRelease = { map ->
                map.onPause()
                map.onDetach()
                if (mapViewRef === map) {
                    mapViewRef = null
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("family_osm_map")
        )

        // OpenStreetMap attribution pill (top-left)
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "© OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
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
                    DeviceTelemetry.formatCoordinates(anchorPoint.latitude, anchorPoint.longitude)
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
                onClick = { mapViewRef?.controller?.zoomIn() },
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
                onClick = { mapViewRef?.controller?.zoomOut() },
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
            onClick = { mapViewRef?.let { fitCameraToContent(it, animate = true) } },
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

private fun withAlpha(color: Int, alpha: Int): Int =
    AndroidColor.argb(
        alpha.coerceIn(0, 255),
        AndroidColor.red(color),
        AndroidColor.green(color),
        AndroidColor.blue(color)
    )

private fun createMemberPinDrawable(
    context: Context,
    initial: String,
    name: String,
    pinColor: Int,
    surfaceColor: Int,
    textColor: Int,
    selected: Boolean
): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val circleRadius = (if (selected) 20f else 17f) * d
    val rimWidth = 3f * d
    val labelTextSize = 11.5f * d
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = labelTextSize
        color = textColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val textWidth = labelPaint.measureText(name)
    val pillW = textWidth + 14f * d
    val pillH = 19f * d
    val width = max(pillW + 8f * d, (circleRadius + rimWidth + 6f * d) * 2f).toInt().coerceAtLeast(1)
    val gap = 4f * d
    val height = ((circleRadius + rimWidth + 6f * d) * 2f + gap + pillH + 2f * d).toInt().coerceAtLeast(1)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f
    val cy = circleRadius + rimWidth + 5f * d

    // Subtle halo when selected
    if (selected) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(pinColor, 72)
        }
        canvas.drawCircle(cx, cy, circleRadius + rimWidth + 5f * d, haloPaint)
    }

    // Drop shadow behind pin circle
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(55, 0, 0, 0)
    }
    canvas.drawCircle(cx, cy + 2f * d, circleRadius + rimWidth, shadowPaint)

    // White rim
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceColor }
    canvas.drawCircle(cx, cy, circleRadius + rimWidth, rimPaint)

    // Pin colored circle
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pinColor }
    canvas.drawCircle(cx, cy, circleRadius, fillPaint)

    // Initial letter
    val initialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = (if (selected) 16f else 14f) * d
        color = AndroidColor.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val initialY = cy - (initialPaint.descent() + initialPaint.ascent()) / 2f
    canvas.drawText(initial, cx, initialY, initialPaint)

    // Pill label background for crisp contrast over street tiles
    val pillTop = cy + circleRadius + rimWidth + gap
    val pillRect = RectF(cx - pillW / 2f, pillTop, cx + pillW / 2f, pillTop + pillH)
    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(surfaceColor, 240) }
    val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(pinColor, 140)
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
    }
    canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)
    canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillStrokePaint)

    val labelY = pillTop + pillH / 2f - (labelPaint.descent() + labelPaint.ascent()) / 2f
    canvas.drawText(name, cx, labelY, labelPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createZoneLabelDrawable(
    context: Context,
    label: String,
    accentColor: Int,
    bgColor: Int
): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val safeLabel = label.take(18)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.5f * d
        color = accentColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val pillW = textPaint.measureText(safeLabel) + 14f * d
    val pillH = 18f * d
    val width = (pillW + 4f * d).toInt().coerceAtLeast(1)
    val height = (pillH + 4f * d).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val rect = RectF(2f * d, 2f * d, width - 2f * d, height - 2f * d)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(bgColor, 232) }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(accentColor, 160)
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * d
    }
    canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, bgPaint)
    canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)
    val textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(safeLabel, rect.centerX(), textY, textPaint)
    return BitmapDrawable(context.resources, bitmap)
}
