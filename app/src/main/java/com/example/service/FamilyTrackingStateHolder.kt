package com.example.service

import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object FamilyTrackingStateHolder {
    private val _latestLocation = MutableStateFlow<Location?>(null)
    val latestLocation: StateFlow<Location?> = _latestLocation.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _lastLocalSyncMillis = MutableStateFlow<Long?>(null)
    val lastLocalSyncMillis: StateFlow<Long?> = _lastLocalSyncMillis.asStateFlow()

    fun updateLocation(location: Location) {
        _latestLocation.value = location
        _lastLocalSyncMillis.value = System.currentTimeMillis()
    }

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
    }
}
