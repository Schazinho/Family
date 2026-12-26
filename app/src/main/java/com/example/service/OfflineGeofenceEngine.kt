package com.example.service

import android.content.Context
import com.example.data.AlertType
import com.example.data.SafeZone

data class ZoneTransition(
    val zone: SafeZone,
    val type: AlertType,
    val message: String
)

/**
 * Evaluates GPS readings against cached safe zones completely on-device,
 * so arrival/departure notifications fire immediately even without internet.
 */
class OfflineGeofenceEngine(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun evaluate(
        userName: String,
        latitude: Double,
        longitude: Double,
        zones: List<SafeZone>,
        isOnline: Boolean
    ): List<ZoneTransition> {
        if (zones.isEmpty() || (latitude == 0.0 && longitude == 0.0)) return emptyList()
        val transitions = mutableListOf<ZoneTransition>()
        val editor = prefs.edit()

        zones.forEach { zone ->
            if (zone.id.isBlank()) return@forEach
            val key = "zone_inside_${zone.id}"
            val distance = DeviceTelemetry.distanceMeters(
                latitude,
                longitude,
                zone.latitude,
                zone.longitude
            )
            val isInside = distance <= zone.radiusMeters.toFloat()
            val hasPreviousState = prefs.contains(key)
            val wasInside = prefs.getBoolean(key, isInside)

            if (!hasPreviousState) {
                editor.putBoolean(key, isInside)
            } else if (wasInside != isInside) {
                editor.putBoolean(key, isInside)
                if (isInside && zone.notifyEnter) {
                    val offlineNote = if (!isOnline) " • offline" else ""
                    transitions.add(
                        ZoneTransition(
                            zone = zone,
                            type = AlertType.ENTER_ZONE,
                            message = "$userName chegou em ${zone.name}$offlineNote."
                        )
                    )
                } else if (!isInside && zone.notifyExit) {
                    val offlineNote = if (!isOnline) " • offline" else ""
                    transitions.add(
                        ZoneTransition(
                            zone = zone,
                            type = AlertType.EXIT_ZONE,
                            message = "$userName saiu de ${zone.name}$offlineNote."
                        )
                    )
                }
            }
        }
        editor.apply()
        return transitions
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "elo_offline_geofence_state"
    }
}
