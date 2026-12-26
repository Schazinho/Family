package com.example.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.os.BatteryManager
import com.google.firebase.Timestamp
import kotlin.math.roundToInt

data class BatterySnapshot(
    val percent: Int,
    val charging: Boolean
)

object DeviceTelemetry {
    fun readBattery(context: Context): BatterySnapshot {
        return try {
            val intent = context.applicationContext.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val percent = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
            } else {
                100
            }
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            BatterySnapshot(percent = percent, charging = charging)
        } catch (_: Exception) {
            BatterySnapshot(percent = 100, charging = false)
        }
    }

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        if (lat1 == 0.0 && lng1 == 0.0 || lat2 == 0.0 && lng2 == 0.0) return 0f
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return results[0]
    }

    fun formatDistance(meters: Float): String {
        return when {
            meters < 20f -> "no mesmo local"
            meters < 1000f -> "${meters.roundToInt()} m"
            else -> {
                val km = meters / 1000f
                String.format(java.util.Locale("pt", "BR"), "%.1f km", km)
            }
        }
    }

    fun formatRelativeTime(timestamp: Timestamp?): String {
        if (timestamp == null) return "sincronizando..."
        val diffSeconds = ((System.currentTimeMillis() - timestamp.toDate().time) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 45L -> "agora"
            diffSeconds < 3600L -> "há ${diffSeconds / 60L} min"
            diffSeconds < 86400L -> "há ${diffSeconds / 3600L} h"
            else -> "há ${diffSeconds / 86400L} d"
        }
    }

    fun formatCoordinates(lat: Double, lng: Double): String {
        if (lat == 0.0 && lng == 0.0) return "Aguardando GPS..."
        return String.format(java.util.Locale.US, "%.5f, %.5f", lat, lng)
    }
}
