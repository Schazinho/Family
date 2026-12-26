package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertEvent
import com.example.data.AlertType
import com.example.data.FamilyGroup
import com.example.data.FamilyMemberStatus
import com.example.data.FamilyRepository
import com.example.data.MemberStatusLabel
import com.example.data.SafeZone
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.ZoneCategory
import com.example.data.userFriendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyViewModel(
    private val repository: FamilyRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String?
) : ViewModel() {

    private val _selectedGroupIdOverride = MutableStateFlow<String?>(null)
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedbackMessages: SharedFlow<String> = _feedbackMessages.asSharedFlow()

    private val _incomingFamilyAlert = MutableSharedFlow<AlertEvent>(extraBufferCapacity = 8)
    val incomingFamilyAlert: SharedFlow<AlertEvent> = _incomingFamilyAlert.asSharedFlow()

    private val seenAlertIds = mutableSetOf<String>()
    private var alertsInitialized = false

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            if (isPureCancellation(error)) throw error
            Log.w(TAG, "Error observing profile", unwrapFirestoreError(error))
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null
        )

    val groupsState: StateFlow<UiState<List<FamilyGroup>>> = repository.observeFamilyGroups(currentUserId)
        .map<List<FamilyGroup>, UiState<List<FamilyGroup>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing groups", root)
            emit(UiState.Error(userFriendlyFirestoreMessage(root)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val activeGroup: StateFlow<FamilyGroup?> = combine(
        groupsState,
        userProfile,
        _selectedGroupIdOverride
    ) { state, profile, overrideId ->
        val groups = (state as? UiState.Success)?.data.orEmpty()
        if (groups.isEmpty()) return@combine null
        val targetId = overrideId ?: profile?.activeGroupId
        groups.firstOrNull { it.id == targetId } ?: groups.first()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null
    )

    val membersState: StateFlow<UiState<List<FamilyMemberStatus>>> = activeGroup
        .flatMapLatest { group ->
            if (group == null) {
                flowOf<UiState<List<FamilyMemberStatus>>>(UiState.Success(emptyList()))
            } else {
                repository.observeGroupMembers(currentUserId, group.id, group.memberUids)
                    .map<List<FamilyMemberStatus>, UiState<List<FamilyMemberStatus>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        val root = fsError ?: error
                        Log.w(TAG, "Error observing members", root)
                        emit(UiState.Error(userFriendlyFirestoreMessage(root)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val zonesState: StateFlow<UiState<List<SafeZone>>> = activeGroup
        .flatMapLatest { group ->
            if (group == null) {
                flowOf<UiState<List<SafeZone>>>(UiState.Success(emptyList()))
            } else {
                repository.observeSafeZones(currentUserId, group.id)
                    .map<List<SafeZone>, UiState<List<SafeZone>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        val root = fsError ?: error
                        Log.w(TAG, "Error observing zones", root)
                        emit(UiState.Error(userFriendlyFirestoreMessage(root)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val alertsState: StateFlow<UiState<List<AlertEvent>>> = activeGroup
        .flatMapLatest { group ->
            alertsInitialized = false
            seenAlertIds.clear()
            if (group == null) {
                flowOf<UiState<List<AlertEvent>>>(UiState.Success(emptyList()))
            } else {
                repository.observeAlerts(currentUserId, group.id)
                    .map<List<AlertEvent>, UiState<List<AlertEvent>>> { list ->
                        if (!alertsInitialized) {
                            list.forEach { if (it.id.isNotBlank()) seenAlertIds.add(it.id) }
                            alertsInitialized = true
                        } else {
                            list.forEach { event ->
                                if (event.id.isNotBlank() && seenAlertIds.add(event.id) && event.userId != currentUserId) {
                                    _incomingFamilyAlert.tryEmit(event)
                                }
                            }
                        }
                        UiState.Success(list)
                    }
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        val root = fsError ?: error
                        Log.w(TAG, "Error observing alerts", root)
                        emit(UiState.Error(userFriendlyFirestoreMessage(root)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = currentUserName,
                email = currentUserEmail
            )
        }
        // Automatically keep denormalized memberUids synced on safeZones and alerts when members join/leave
        viewModelScope.launch {
            combine(activeGroup, zonesState, alertsState) { group, zState, aState ->
                Triple(
                    group,
                    (zState as? UiState.Success)?.data.orEmpty(),
                    (aState as? UiState.Success)?.data.orEmpty()
                )
            }.collect { (group, zones, alerts) ->
                if (group != null && (zones.isNotEmpty() || alerts.isNotEmpty())) {
                    val expectedSet = group.memberUids.toSet()
                    val needsSync = zones.any { it.memberUids.toSet() != expectedSet } ||
                        alerts.any { it.memberUids.toSet() != expectedSet }
                    if (needsSync) {
                        repository.syncMembershipOnZonesAndAlerts(
                            groupId = group.id,
                            currentMemberUids = group.memberUids,
                            zones = zones,
                            alerts = alerts
                        )
                    }
                }
            }
        }
    }

    fun selectGroup(groupId: String) {
        _selectedGroupIdOverride.value = groupId
        viewModelScope.launch {
            repository.updatePreferences(activeGroupId = groupId)
        }
    }

    fun createGroup(
        name: String,
        lat: Double,
        lng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createFamilyGroup(
                groupName = name,
                creatorDisplayName = currentUserName,
                initialLat = lat,
                initialLng = lng,
                accuracyMeters = accuracyMeters,
                batteryPercent = batteryPercent,
                charging = charging
            )
            _isBusy.value = false
            result.onSuccess { group ->
                _selectedGroupIdOverride.value = group.id
                _feedbackMessages.tryEmit("Grupo \"${group.name}\" criado! Código: ${group.inviteCode}")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun joinGroup(
        code: String,
        lat: Double,
        lng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean,
        isOnline: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.joinGroupByCode(
                rawCode = code,
                displayName = currentUserName,
                initialLat = lat,
                initialLng = lng,
                accuracyMeters = accuracyMeters,
                batteryPercent = batteryPercent,
                charging = charging,
                offlineOrigin = !isOnline
            )
            _isBusy.value = false
            result.onSuccess { groupId ->
                _selectedGroupIdOverride.value = groupId
                _feedbackMessages.tryEmit("Você entrou no grupo de família!")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(error.message ?: userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun renameActiveGroup(newName: String) {
        val group = activeGroup.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.renameGroup(group.id, newName)
            _isBusy.value = false
            result.onSuccess {
                _feedbackMessages.tryEmit("Nome do grupo atualizado.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun leaveActiveGroup() {
        val group = activeGroup.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.leaveGroup(group.id)
            _isBusy.value = false
            result.onSuccess {
                _selectedGroupIdOverride.value = null
                _feedbackMessages.tryEmit("Você saiu de \"${group.name}\".")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun removeMember(memberUid: String, memberName: String) {
        val group = activeGroup.value ?: return
        viewModelScope.launch {
            val result = repository.removeMember(group.id, memberUid)
            result.onSuccess {
                _feedbackMessages.tryEmit("$memberName foi removido do grupo.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun deleteActiveGroup() {
        val group = activeGroup.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteGroup(group.id, group.inviteCode)
            _isBusy.value = false
            result.onSuccess {
                _selectedGroupIdOverride.value = null
                _feedbackMessages.tryEmit("Grupo \"${group.name}\" excluído.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun sendCheckIn(
        note: String,
        lat: Double,
        lng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean,
        isOnline: Boolean
    ) {
        val group = activeGroup.value ?: run {
            _feedbackMessages.tryEmit("Crie ou entre em um grupo de família primeiro.")
            return
        }
        val cleanNote = note.trim().ifBlank { "Estou bem!" }
        viewModelScope.launch {
            repository.upsertMemberStatus(
                groupId = group.id,
                displayName = currentUserName,
                latitude = lat,
                longitude = lng,
                accuracyMeters = accuracyMeters,
                batteryPercent = batteryPercent,
                charging = charging,
                statusLabel = if (isOnline) MemberStatusLabel.CHECKED_IN else MemberStatusLabel.OFFLINE,
                note = cleanNote,
                sharingLocation = true
            )
            val alertResult = repository.postAlert(
                groupId = group.id,
                userName = currentUserName,
                type = AlertType.CHECK_IN,
                message = "$currentUserName fez check-in: $cleanNote",
                zoneName = null,
                latitude = lat,
                longitude = lng,
                offlineOrigin = !isOnline,
                memberUids = group.memberUids
            )
            alertResult.onSuccess {
                _feedbackMessages.tryEmit(
                    if (isOnline) "Check-in enviado para a família!"
                    else "Check-in salvo offline • Será sincronizado ao reconectar."
                )
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun sendSos(
        lat: Double,
        lng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean,
        isOnline: Boolean
    ) {
        val group = activeGroup.value ?: run {
            _feedbackMessages.tryEmit("Crie ou entre em um grupo de família primeiro.")
            return
        }
        viewModelScope.launch {
            repository.upsertMemberStatus(
                groupId = group.id,
                displayName = currentUserName,
                latitude = lat,
                longitude = lng,
                accuracyMeters = accuracyMeters,
                batteryPercent = batteryPercent,
                charging = charging,
                statusLabel = MemberStatusLabel.SOS,
                note = "Preciso de ajuda agora!",
                sharingLocation = true
            )
            val alertResult = repository.postAlert(
                groupId = group.id,
                userName = currentUserName,
                type = AlertType.SOS,
                message = "ALERTA SOS: $currentUserName pediu ajuda imediata!",
                zoneName = null,
                latitude = lat,
                longitude = lng,
                offlineOrigin = !isOnline,
                memberUids = group.memberUids
            )
            alertResult.onSuccess {
                _feedbackMessages.tryEmit(
                    if (isOnline) "Alerta SOS enviado para toda a família!"
                    else "SOS registrado offline e notificado neste aparelho!"
                )
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun saveSafeZone(
        existingZoneId: String?,
        name: String,
        category: ZoneCategory,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        notifyEnter: Boolean,
        notifyExit: Boolean,
        isOnline: Boolean
    ) {
        val group = activeGroup.value ?: run {
            _feedbackMessages.tryEmit("Selecione um grupo de família primeiro.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveSafeZone(
                groupId = group.id,
                existingZoneId = existingZoneId,
                name = name,
                category = category,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                notifyEnter = notifyEnter,
                notifyExit = notifyExit,
                memberUids = group.memberUids
            )
            _isBusy.value = false
            result.onSuccess {
                val action = if (existingZoneId == null) "criada" else "atualizada"
                val suffix = if (isOnline) "" else " (salva offline)"
                _feedbackMessages.tryEmit("Zona \"$name\" $action$suffix.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(error.message ?: userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun deleteSafeZone(zone: SafeZone) {
        val group = activeGroup.value ?: return
        viewModelScope.launch {
            val result = repository.deleteSafeZone(group.id, zone.id)
            result.onSuccess {
                _feedbackMessages.tryEmit("Zona \"${zone.name}\" removida.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun updateTrackingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePreferences(trackingEnabled = enabled)
        }
    }

    fun updateOfflineAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePreferences(offlineAlertsEnabled = enabled)
        }
    }

    fun publishCurrentLocation(
        lat: Double,
        lng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean,
        isOnline: Boolean
    ) {
        val group = activeGroup.value ?: return
        viewModelScope.launch {
            repository.upsertMemberStatus(
                groupId = group.id,
                displayName = currentUserName,
                latitude = lat,
                longitude = lng,
                accuracyMeters = accuracyMeters,
                batteryPercent = batteryPercent,
                charging = charging,
                statusLabel = if (isOnline) MemberStatusLabel.ONLINE else MemberStatusLabel.OFFLINE,
                sharingLocation = true
            )
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun isPureCancellation(error: Throwable): Boolean =
        unwrapFirestoreError(error) == null && error is CancellationException

    private companion object {
        const val TAG = "FamilyViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
