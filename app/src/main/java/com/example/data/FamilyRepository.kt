package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

object FirestoreProvider {
    @Volatile
    private var instance: FirebaseFirestore? = null

    fun get(context: Context): FirebaseFirestore {
        return instance ?: synchronized(this) {
            instance ?: run {
                val appContext = context.applicationContext
                val databaseId = appContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                try {
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(
                            PersistentCacheSettings.newBuilder()
                                .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                .build()
                        )
                        .build()
                    db.firestoreSettings = settings
                } catch (_: IllegalStateException) {
                    // Settings already locked after first use; safe to continue.
                }
                instance = db
                db
            }
        }
    }
}

class FamilyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(FirestoreProvider.get(context))

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Entre com Google antes de acessar o Edu&Kelly Family.")

    private fun generateInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return buildString(6) {
            repeat(6) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    private fun safeId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun cleanPayload(map: Map<String, Any?>): Map<String, Any> {
        val result = mutableMapOf<String, Any>()
        map.forEach { (k, v) -> if (v != null) result[k] = v }
        return result
    }

    // --- USER PROFILE ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Familiar" }.take(60)
            val safeEmail = email?.trim()?.take(120).orEmpty()
            if (!existing.exists()) {
                val payload = cleanPayload(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "email" to safeEmail.ifBlank { null },
                        "trackingEnabled" to true,
                        "offlineAlertsEnabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                docRef.set(payload).await()
            } else {
                val update = cleanPayload(
                    mapOf(
                        "displayName" to safeName,
                        "email" to safeEmail.ifBlank { null },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                docRef.update(update).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(
        trackingEnabled: Boolean? = null,
        offlineAlertsEnabled: Boolean? = null,
        activeGroupId: String? = null
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val update = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            trackingEnabled?.let { update["trackingEnabled"] = it }
            offlineAlertsEnabled?.let { update["offlineAlertsEnabled"] = it }
            activeGroupId?.let { update["activeGroupId"] = it.take(128) }
            docRef.update(update).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- FAMILY GROUPS ---

    fun observeFamilyGroups(userId: String): Flow<List<FamilyGroup>> = flow {
        val path = "familyGroups"
        emitAll(
            db.collection("familyGroups")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FamilyGroup::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createFamilyGroup(
        groupName: String,
        creatorDisplayName: String,
        initialLat: Double,
        initialLng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean
    ): Result<FamilyGroup> {
        var path = "familyGroups"
        return try {
            val uid = requireUserId()
            val cleanName = groupName.trim()
            require(cleanName.length in 2..50) { "O nome do grupo precisa ter entre 2 e 50 caracteres." }

            val groupId = safeId("grp")
            val inviteCode = generateInviteCode()
            val groupRef = db.collection("familyGroups").document(groupId)
            val inviteRef = db.collection("inviteCodes").document(inviteCode)
            path = groupRef.path

            val batch = db.batch()
            batch.set(
                groupRef,
                mapOf(
                    "name" to cleanName,
                    "inviteCode" to inviteCode,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "groupId" to groupId,
                    "groupName" to cleanName,
                    "ownerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            // Immediately set activeGroupId & initial member status
            db.collection("users").document(uid).update(
                mapOf(
                    "activeGroupId" to groupId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            upsertMemberStatus(
                groupId = groupId,
                displayName = creatorDisplayName,
                latitude = initialLat,
                longitude = initialLng,
                accuracyMeters = accuracyMeters,
                batteryPercent = batteryPercent,
                charging = charging,
                statusLabel = MemberStatusLabel.ONLINE,
                note = "Grupo criado",
                sharingLocation = true
            )

            Result.success(
                FamilyGroup(
                    id = groupId,
                    name = cleanName,
                    inviteCode = inviteCode,
                    ownerId = uid,
                    memberUids = listOf(uid)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinGroupByCode(
        rawCode: String,
        displayName: String,
        initialLat: Double,
        initialLng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean,
        offlineOrigin: Boolean
    ): Result<String> {
        var path = "inviteCodes"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase()
            require(code.length in 6..10 && code.matches(Regex("^[A-Z0-9]+$"))) {
                "Informe um código de convite válido (6 a 10 caracteres)."
            }

            path = "inviteCodes/$code"
            val inviteSnap = db.collection("inviteCodes").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Código de convite não encontrado."))
            }
            val groupId = inviteSnap.getString("groupId").orEmpty()
            val groupName = inviteSnap.getString("groupName").orEmpty()
            if (groupId.isBlank()) {
                return Result.failure(IllegalStateException("Convite inválido."))
            }

            path = "familyGroups/$groupId"
            val groupRef = db.collection("familyGroups").document(groupId)
            val alreadyMember = try {
                val existingGroup = groupRef.get().await()
                val members = (existingGroup.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                uid in members
            } catch (_: Exception) {
                false
            }

            if (!alreadyMember) {
                groupRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "activeGroupId" to groupId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            upsertMemberStatus(
                groupId = groupId,
                displayName = displayName,
                latitude = initialLat,
                longitude = initialLng,
                accuracyMeters = accuracyMeters,
                batteryPercent = batteryPercent,
                charging = charging,
                statusLabel = MemberStatusLabel.ONLINE,
                note = "Entrou no grupo",
                sharingLocation = true
            )

            // Fetch updated memberUids to post join alert
            val updatedMembers = try {
                val snap = groupRef.get().await()
                (snap.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: listOf(uid)
            } catch (_: Exception) {
                listOf(uid)
            }

            postAlert(
                groupId = groupId,
                userName = displayName,
                type = AlertType.GROUP_JOINED,
                message = "$displayName entrou em ${groupName.ifBlank { "sua família" }}.",
                zoneName = null,
                latitude = initialLat,
                longitude = initialLng,
                offlineOrigin = offlineOrigin,
                memberUids = updatedMembers
            )

            Result.success(groupId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameGroup(groupId: String, newName: String): Result<Unit> {
        val path = "familyGroups/$groupId"
        return try {
            requireUserId()
            val cleanName = newName.trim()
            require(cleanName.length in 2..50) { "O nome precisa ter entre 2 e 50 caracteres." }
            db.collection("familyGroups").document(groupId).update(
                mapOf(
                    "name" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(groupId: String): Result<Unit> {
        val path = "familyGroups/$groupId"
        return try {
            val uid = requireUserId()
            // Remove own member doc first while still in memberUids
            runCatching {
                db.collection("familyGroups").document(groupId)
                    .collection("members").document(uid)
                    .delete().await()
            }
            db.collection("familyGroups").document(groupId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeMember(groupId: String, memberUid: String): Result<Unit> {
        val path = "familyGroups/$groupId"
        return try {
            requireUserId()
            db.collection("familyGroups").document(groupId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(memberUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                db.collection("familyGroups").document(groupId)
                    .collection("members").document(memberUid)
                    .delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGroup(groupId: String, inviteCode: String): Result<Unit> {
        var path = "familyGroups/$groupId"
        return try {
            val uid = requireUserId()
            // Clean up member status docs while owner still passes isGroupMember/ownerId checks
            val groupSnap = db.collection("familyGroups").document(groupId).get().await()
            val memberUids = (groupSnap.get("memberUids") as? List<*>)
                ?.mapNotNull { it as? String }
                .orEmpty()
            memberUids.forEach { memberUid ->
                runCatching {
                    db.collection("familyGroups").document(groupId)
                        .collection("members").document(memberUid)
                        .delete().await()
                }
            }
            if (inviteCode.isNotBlank()) {
                runCatching {
                    db.collection("inviteCodes").document(inviteCode).delete().await()
                }
            }
            path = "familyGroups/$groupId"
            db.collection("familyGroups").document(groupId).delete().await()
            runCatching {
                db.collection("users").document(uid).update(
                    mapOf(
                        "activeGroupId" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- LIVE MEMBER STATUSES (direct doc get per UID; NO list query on /members) ---

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeGroupMembers(
        userId: String,
        groupId: String,
        memberUids: List<String>
    ): Flow<List<FamilyMemberStatus>> {
        if (groupId.isBlank() || memberUids.isEmpty()) return flowOf(emptyList())
        val uniqueUids = memberUids.distinct()
        val memberFlows = uniqueUids.map { memberUid ->
            val path = "familyGroups/$groupId/members/$memberUid"
            db.collection("familyGroups").document(groupId)
                .collection("members").document(memberUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        FamilyMemberStatus::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        // Member may be transitioning out; skip silently rather than breaking the group flow
                        emit(null)
                    } else {
                        logStreamErrorIfActive(userId, error, OperationType.GET, path)
                        emit(null)
                    }
                }
        }
        return combine(memberFlows) { statuses ->
            statuses.filterNotNull().sortedWith(
                compareByDescending<FamilyMemberStatus> { it.userId == userId }
                    .thenBy { it.displayName.lowercase() }
            )
        }
    }

    suspend fun upsertMemberStatus(
        groupId: String,
        displayName: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean,
        statusLabel: MemberStatusLabel,
        note: String = "",
        sharingLocation: Boolean = true
    ): Result<Unit> {
        var path = "familyGroups/$groupId/members"
        return try {
            val uid = requireUserId()
            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)
            val safeAcc = accuracyMeters.coerceIn(0.0, 50000.0)
            val safeBattery = batteryPercent.coerceIn(0, 100).toLong()
            val safeName = displayName.trim().ifBlank { "Familiar" }.take(60)
            val safeNote = note.trim().take(140)

            val docRef = db.collection("familyGroups").document(groupId)
                .collection("members").document(uid)
            path = docRef.path

            val payload = cleanPayload(
                mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "accuracyMeters" to safeAcc,
                    "batteryPercent" to safeBattery,
                    "charging" to charging,
                    "statusLabel" to statusLabel.name,
                    "note" to safeNote.ifBlank { null },
                    "sharingLocation" to sharingLocation,
                    "recordedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Offline-resilient write: queued in persistent cache if offline!
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- SAFE ZONES ---

    fun observeSafeZones(userId: String, groupId: String): Flow<List<SafeZone>> {
        if (groupId.isBlank()) return flowOf(emptyList())
        val path = "familyGroups/$groupId/safeZones"
        return flow {
            emitAll(
                db.collection("familyGroups").document(groupId)
                    .collection("safeZones")
                    .whereArrayContains("memberUids", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            SafeZone::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedBy { it.name.lowercase() }
                    }
                    .catch { error ->
                        logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    suspend fun saveSafeZone(
        groupId: String,
        existingZoneId: String? = null,
        name: String,
        category: ZoneCategory,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        notifyEnter: Boolean,
        notifyExit: Boolean,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "familyGroups/$groupId/safeZones"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 2..40) { "O nome da zona precisa ter entre 2 e 40 caracteres." }
            val safeRadius = radiusMeters.coerceIn(50.0, 5000.0)
            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)

            val zonesRef = db.collection("familyGroups").document(groupId).collection("safeZones")
            if (existingZoneId.isNullOrBlank()) {
                val zoneId = safeId("zone")
                val docRef = zonesRef.document(zoneId)
                path = docRef.path
                val payload = mapOf(
                    "groupId" to groupId,
                    "name" to cleanName,
                    "category" to category.name,
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "radiusMeters" to safeRadius,
                    "notifyEnter" to notifyEnter,
                    "notifyExit" to notifyExit,
                    "createdBy" to uid,
                    "memberUids" to memberUids.distinct().take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = zonesRef.document(existingZoneId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "category" to category.name,
                        "latitude" to safeLat,
                        "longitude" to safeLng,
                        "radiusMeters" to safeRadius,
                        "notifyEnter" to notifyEnter,
                        "notifyExit" to notifyExit,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSafeZone(groupId: String, zoneId: String): Result<Unit> {
        val path = "familyGroups/$groupId/safeZones/$zoneId"
        return try {
            requireUserId()
            db.collection("familyGroups").document(groupId)
                .collection("safeZones").document(zoneId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ALERTS ---

    fun observeAlerts(userId: String, groupId: String): Flow<List<AlertEvent>> {
        if (groupId.isBlank()) return flowOf(emptyList())
        val path = "familyGroups/$groupId/alerts"
        return flow {
            emitAll(
                db.collection("familyGroups").document(groupId)
                    .collection("alerts")
                    .whereArrayContains("memberUids", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            AlertEvent::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                            .take(60)
                    }
                    .catch { error ->
                        logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    suspend fun postAlert(
        groupId: String,
        userName: String,
        type: AlertType,
        message: String,
        zoneName: String? = null,
        latitude: Double,
        longitude: Double,
        offlineOrigin: Boolean,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "familyGroups/$groupId/alerts"
        return try {
            val uid = requireUserId()
            val alertId = safeId("alt")
            val docRef = db.collection("familyGroups").document(groupId)
                .collection("alerts").document(alertId)
            path = docRef.path
            val safeMembers = if (memberUids.contains(uid)) {
                memberUids.distinct().take(20)
            } else {
                (memberUids + uid).distinct().take(20)
            }
            val payload = cleanPayload(
                mapOf(
                    "groupId" to groupId,
                    "userId" to uid,
                    "userName" to userName.trim().ifBlank { "Familiar" }.take(60),
                    "type" to type.name,
                    "message" to message.trim().ifBlank { type.labelPt }.take(200),
                    "zoneName" to zoneName?.trim()?.take(40)?.ifBlank { null },
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "offlineOrigin" to offlineOrigin,
                    "memberUids" to safeMembers,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncMembershipOnZonesAndAlerts(
        groupId: String,
        currentMemberUids: List<String>,
        zones: List<SafeZone>,
        alerts: List<AlertEvent>
    ) {
        val uid = auth.currentUser?.uid ?: return
        val expected = currentMemberUids.distinct().take(20)
        if (uid !in expected) return

        val expectedSet = expected.toSet()
        zones.filter { it.memberUids.toSet() != expectedSet }.forEach { zone ->
            runCatching {
                db.collection("familyGroups").document(groupId)
                    .collection("safeZones").document(zone.id)
                    .update(
                        mapOf(
                            "memberUids" to expected,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }
        alerts.filter { it.memberUids.toSet() != expectedSet }.take(25).forEach { alert ->
            runCatching {
                db.collection("familyGroups").document(groupId)
                    .collection("alerts").document(alert.id)
                    .update(mapOf("memberUids" to expected))
                    .await()
            }
        }
    }

    private fun logStreamErrorIfActive(
        uid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
