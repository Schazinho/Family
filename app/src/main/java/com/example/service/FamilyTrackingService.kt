package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.FamilyRepository
import com.example.data.MemberStatusLabel
import com.example.data.SafeZone
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class FamilyTrackingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var locationManager: LocationManager
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var geofenceEngine: OfflineGeofenceEngine
    private lateinit var repository: FamilyRepository

    private var activeGroupId: String = ""
    private var activeUserName: String = "Familiar"
    private var activeMemberUids: List<String> = emptyList()
    private var cachedZones: List<SafeZone> = emptyList()
    private var offlineAlertsEnabled: Boolean = true
    private var lastUploadAtMs: Long = 0L

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { handleLocationUpdate(it) }
        }
    }

    private val fallbackListener = LocationListener { location ->
        handleLocationUpdate(location)
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        networkMonitor = NetworkMonitor(this)
        geofenceEngine = OfflineGeofenceEngine(this)
        repository = FamilyRepository(this)
        networkMonitor.start()

        serviceScope.launch {
            networkMonitor.isOnline.collect { online ->
                updateForegroundNotification(online)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        activeGroupId = intent?.getStringExtra(EXTRA_GROUP_ID).orEmpty()
        activeUserName = intent?.getStringExtra(EXTRA_USER_NAME)?.ifBlank { "Familiar" } ?: "Familiar"
        offlineAlertsEnabled = intent?.getBooleanExtra(EXTRA_OFFLINE_ALERTS, true) ?: true
        activeMemberUids = intent?.getStringArrayListExtra(EXTRA_MEMBER_UIDS)?.toList().orEmpty()

        val notification = NotificationHelper.buildTrackingNotification(this, networkMonitor.checkCurrentlyOnline())
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NotificationHelper.FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start location foreground service: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        FamilyTrackingStateHolder.setServiceRunning(true)
        refreshCachedZones()
        startLocationUpdates()
        return START_STICKY
    }

    private fun refreshCachedZones() {
        val uid = Firebase.auth.currentUser?.uid ?: return
        if (activeGroupId.isBlank()) return
        serviceScope.launch {
            runCatching {
                cachedZones = repository.observeSafeZones(uid, activeGroupId).firstOrNull().orEmpty()
            }
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (!hasLocationPermission()) {
            Log.w(TAG, "Location permission missing; waiting for user grant")
            return
        }
        try {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 15_000L)
                .setMinUpdateIntervalMillis(8_000L)
                .setMinUpdateDistanceMeters(10f)
                .build()
            fusedClient.removeLocationUpdates(locationCallback)
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) handleLocationUpdate(loc)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fused location unavailable, falling back to LocationManager: ${e.message}")
            try {
                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        15_000L,
                        10f,
                        fallbackListener,
                        Looper.getMainLooper()
                    )
                } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        20_000L,
                        15f,
                        fallbackListener,
                        Looper.getMainLooper()
                    )
                }
            } catch (fallbackError: Exception) {
                Log.w(TAG, "LocationManager fallback failed: ${fallbackError.message}")
            }
        }
    }

    private fun handleLocationUpdate(location: Location) {
        FamilyTrackingStateHolder.updateLocation(location)
        val uid = Firebase.auth.currentUser?.uid ?: return
        val groupId = activeGroupId
        if (groupId.isBlank()) return

        val online = networkMonitor.checkCurrentlyOnline()
        val now = System.currentTimeMillis()
        val shouldSyncStatus = now - lastUploadAtMs >= 12_000L

        // 1. Always evaluate geofences locally (works 100% offline!)
        if (offlineAlertsEnabled && cachedZones.isNotEmpty()) {
            val transitions = geofenceEngine.evaluate(
                userName = activeUserName,
                latitude = location.latitude,
                longitude = location.longitude,
                zones = cachedZones,
                isOnline = online
            )
            transitions.forEach { transition ->
                NotificationHelper.postAlertNotification(
                    context = this,
                    title = if (transition.type.name == "ENTER_ZONE") "Chegada em ${transition.zone.name}" else "Saída de ${transition.zone.name}",
                    body = transition.message,
                    isSos = false,
                    offlineTag = !online
                )
                serviceScope.launch {
                    repository.postAlert(
                        groupId = groupId,
                        userName = activeUserName,
                        type = transition.type,
                        message = transition.message,
                        zoneName = transition.zone.name,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        offlineOrigin = !online,
                        memberUids = if (activeMemberUids.isEmpty()) listOf(uid) else activeMemberUids
                    )
                }
            }
        }

        // 2. Sync status to Firestore (queued locally when offline!)
        if (shouldSyncStatus) {
            lastUploadAtMs = now
            val battery = DeviceTelemetry.readBattery(this)
            val moving = location.hasSpeed() && location.speed > 1.2f
            val status = when {
                !online -> MemberStatusLabel.OFFLINE
                moving -> MemberStatusLabel.MOVING
                else -> MemberStatusLabel.ONLINE
            }
            serviceScope.launch {
                repository.upsertMemberStatus(
                    groupId = groupId,
                    displayName = activeUserName,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = location.accuracy.toDouble(),
                    batteryPercent = battery.percent,
                    charging = battery.charging,
                    statusLabel = status,
                    sharingLocation = true
                )
            }
        }
    }

    private fun updateForegroundNotification(isOnline: Boolean) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(
            NotificationHelper.FOREGROUND_NOTIFICATION_ID,
            NotificationHelper.buildTrackingNotification(this, isOnline)
        )
    }

    private fun stopTrackingAndSelf() {
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
        try {
            locationManager.removeUpdates(fallbackListener)
        } catch (_: Exception) {
        }
        FamilyTrackingStateHolder.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
        try {
            locationManager.removeUpdates(fallbackListener)
        } catch (_: Exception) {
        }
        networkMonitor.stop()
        FamilyTrackingStateHolder.setServiceRunning(false)
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "FamilyTrackingSvc"
        const val ACTION_START = "com.example.action.START_TRACKING"
        const val ACTION_STOP = "com.example.action.STOP_TRACKING"
        const val EXTRA_GROUP_ID = "extra_group_id"
        const val EXTRA_USER_NAME = "extra_user_name"
        const val EXTRA_OFFLINE_ALERTS = "extra_offline_alerts"
        const val EXTRA_MEMBER_UIDS = "extra_member_uids"

        fun start(
            context: Context,
            groupId: String,
            userName: String,
            offlineAlertsEnabled: Boolean,
            memberUids: List<String>
        ) {
            if (groupId.isBlank()) return
            val intent = Intent(context, FamilyTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_GROUP_ID, groupId)
                putExtra(EXTRA_USER_NAME, userName)
                putExtra(EXTRA_OFFLINE_ALERTS, offlineAlertsEnabled)
                putStringArrayListExtra(EXTRA_MEMBER_UIDS, ArrayList(memberUids))
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to launch foreground service: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FamilyTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
