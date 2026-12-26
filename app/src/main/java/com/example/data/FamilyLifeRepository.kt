package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FamilyLifeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Entre com Google antes de acessar o Edu&Kelly Family.")

    private fun safeId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun cleanPayload(map: Map<String, Any?>): Map<String, Any> {
        val result = mutableMapOf<String, Any>()
        map.forEach { (k, v) -> if (v != null) result[k] = v }
        return result
    }

    private fun ensureMemberList(memberUids: List<String>, uid: String): List<String> =
        if (uid in memberUids) {
            memberUids.distinct().take(20)
        } else {
            (memberUids + uid).distinct().take(20)
        }

    // --- DAILY TASKS ---

    fun observeDailyTasks(userId: String, groupId: String): Flow<List<DailyTask>> {
        if (groupId.isBlank()) return flowOf(emptyList())
        val path = "familyGroups/$groupId/dailyTasks"
        return flow {
            emitAll(
                db.collection("familyGroups").document(groupId)
                    .collection("dailyTasks")
                    .whereArrayContains("memberUids", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            DailyTask::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedWith(
                            compareBy<DailyTask> { it.completed }
                                .thenByDescending { it.dateKey }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                    }
                    .catch { error ->
                        logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    suspend fun createDailyTask(
        groupId: String,
        title: String,
        assignedToUid: String,
        assignedToName: String,
        dateKey: String,
        category: TaskCategory,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "familyGroups/$groupId/dailyTasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.length in 2..100) {
                "A tarefa precisa ter entre 2 e 100 caracteres."
            }
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                "Data da tarefa inválida."
            }
            val safeAssigneeUid = assignedToUid.trim().ifBlank { uid }.take(128)
            val safeAssigneeName = assignedToName.trim().ifBlank { "Familiar" }.take(60)
            val docRef = db.collection("familyGroups").document(groupId)
                .collection("dailyTasks").document(safeId("tsk"))
            path = docRef.path

            val payload = mapOf(
                "groupId" to groupId,
                "title" to cleanTitle,
                "assignedToUid" to safeAssigneeUid,
                "assignedToName" to safeAssigneeName,
                "createdBy" to uid,
                "dateKey" to dateKey,
                "category" to category.name,
                "completed" to false,
                "memberUids" to ensureMemberList(memberUids, uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun toggleDailyTask(
        groupId: String,
        taskId: String,
        completed: Boolean
    ): Result<Unit> {
        val path = "familyGroups/$groupId/dailyTasks/$taskId"
        return try {
            requireUserId()
            db.collection("familyGroups").document(groupId)
                .collection("dailyTasks").document(taskId)
                .update(
                    mapOf(
                        "completed" to completed,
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

    suspend fun deleteDailyTask(groupId: String, taskId: String): Result<Unit> {
        val path = "familyGroups/$groupId/dailyTasks/$taskId"
        return try {
            requireUserId()
            db.collection("familyGroups").document(groupId)
                .collection("dailyTasks").document(taskId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- MONTHLY FINANCIAL GOALS ---

    fun observeMonthlyGoals(userId: String, groupId: String): Flow<List<MonthlyGoal>> {
        if (groupId.isBlank()) return flowOf(emptyList())
        val path = "familyGroups/$groupId/monthlyGoals"
        return flow {
            emitAll(
                db.collection("familyGroups").document(groupId)
                    .collection("monthlyGoals")
                    .whereArrayContains("memberUids", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            MonthlyGoal::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedWith(
                            compareByDescending<MonthlyGoal> { it.monthKey }
                                .thenBy { it.ownerName.lowercase() }
                                .thenBy { it.title.lowercase() }
                        )
                    }
                    .catch { error ->
                        logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    suspend fun saveMonthlyGoal(
        groupId: String,
        existingGoalId: String? = null,
        ownerName: String,
        title: String,
        pillar: FinancePillar,
        monthKey: String,
        targetAmountCents: Long,
        savedAmountCents: Long = 0L,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "familyGroups/$groupId/monthlyGoals"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.length in 2..60) {
                "O nome da meta precisa ter entre 2 e 60 caracteres."
            }
            require(monthKey.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) {
                "Mês da meta inválido."
            }
            require(targetAmountCents in 1L..1_000_000_000L) {
                "Informe um valor de meta maior que zero."
            }
            val safeSaved = savedAmountCents.coerceIn(0L, 1_000_000_000L)
            val col = db.collection("familyGroups").document(groupId).collection("monthlyGoals")

            if (existingGoalId.isNullOrBlank()) {
                val docRef = col.document(safeId("gol"))
                path = docRef.path
                val payload = mapOf(
                    "groupId" to groupId,
                    "ownerUid" to uid,
                    "ownerName" to ownerName.trim().ifBlank { "Familiar" }.take(60),
                    "title" to cleanTitle,
                    "pillar" to pillar.name,
                    "monthKey" to monthKey,
                    "targetAmountCents" to targetAmountCents,
                    "savedAmountCents" to safeSaved,
                    "memberUids" to ensureMemberList(memberUids, uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = col.document(existingGoalId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "pillar" to pillar.name,
                        "monthKey" to monthKey,
                        "targetAmountCents" to targetAmountCents,
                        "savedAmountCents" to safeSaved,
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

    suspend fun contributeToGoal(
        groupId: String,
        goal: MonthlyGoal,
        amountCents: Long,
        ownerName: String,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "familyGroups/$groupId/monthlyGoals/${goal.id}"
        return try {
            val uid = requireUserId()
            require(goal.ownerUid == uid) { "Apenas quem criou a meta pode registrar aportes nela." }
            require(amountCents in 1L..100_000_000L) {
                "Informe um valor de aporte maior que zero."
            }
            val newSaved = (goal.savedAmountCents + amountCents).coerceAtMost(1_000_000_000L)
            val goalRef = db.collection("familyGroups").document(groupId)
                .collection("monthlyGoals").document(goal.id)
            val entryRef = db.collection("familyGroups").document(groupId)
                .collection("financeEntries").document(safeId("fin"))
            path = goalRef.path

            val entryPayload = mapOf(
                "groupId" to groupId,
                "ownerUid" to uid,
                "ownerName" to ownerName.trim().ifBlank { "Familiar" }.take(60),
                "title" to "Aporte: ${goal.title}".take(60),
                "entryType" to FinanceEntryType.SAVING.name,
                "pillar" to goal.pillar,
                "amountCents" to amountCents,
                "monthKey" to goal.monthKey,
                "goalId" to goal.id,
                "memberUids" to ensureMemberList(memberUids, uid),
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.update(
                goalRef,
                mapOf(
                    "savedAmountCents" to newSaved,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(entryRef, entryPayload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMonthlyGoal(groupId: String, goalId: String): Result<Unit> {
        val path = "familyGroups/$groupId/monthlyGoals/$goalId"
        return try {
            requireUserId()
            db.collection("familyGroups").document(groupId)
                .collection("monthlyGoals").document(goalId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- FINANCE ENTRIES ---

    fun observeFinanceEntries(userId: String, groupId: String): Flow<List<FinanceEntry>> {
        if (groupId.isBlank()) return flowOf(emptyList())
        val path = "familyGroups/$groupId/financeEntries"
        return flow {
            emitAll(
                db.collection("familyGroups").document(groupId)
                    .collection("financeEntries")
                    .whereArrayContains("memberUids", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            FinanceEntry::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedWith(
                            compareByDescending<FinanceEntry> { it.monthKey }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                    }
                    .catch { error ->
                        logStreamErrorIfActive(userId, error, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    suspend fun addFinanceEntry(
        groupId: String,
        ownerName: String,
        title: String,
        entryType: FinanceEntryType,
        pillar: FinancePillar,
        amountCents: Long,
        monthKey: String,
        goalId: String? = null,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "familyGroups/$groupId/financeEntries"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.length in 2..60) {
                "A descrição precisa ter entre 2 e 60 caracteres."
            }
            require(monthKey.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) {
                "Mês inválido."
            }
            require(amountCents in 1L..100_000_000L) {
                "Informe um valor maior que zero."
            }

            val docRef = db.collection("familyGroups").document(groupId)
                .collection("financeEntries").document(safeId("fin"))
            path = docRef.path

            val payload = cleanPayload(
                mapOf(
                    "groupId" to groupId,
                    "ownerUid" to uid,
                    "ownerName" to ownerName.trim().ifBlank { "Familiar" }.take(60),
                    "title" to cleanTitle,
                    "entryType" to entryType.name,
                    "pillar" to pillar.name,
                    "amountCents" to amountCents,
                    "monthKey" to monthKey,
                    "goalId" to goalId?.trim()?.take(128)?.ifBlank { null },
                    "memberUids" to ensureMemberList(memberUids, uid),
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

    suspend fun deleteFinanceEntry(groupId: String, entryId: String): Result<Unit> {
        val path = "familyGroups/$groupId/financeEntries/$entryId"
        return try {
            requireUserId()
            db.collection("familyGroups").document(groupId)
                .collection("financeEntries").document(entryId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- MEMBERSHIP SYNC ---

    suspend fun syncMembershipOnLifeCollections(
        groupId: String,
        currentMemberUids: List<String>,
        tasks: List<DailyTask>,
        goals: List<MonthlyGoal>,
        entries: List<FinanceEntry>
    ) {
        val uid = auth.currentUser?.uid ?: return
        val expected = currentMemberUids.distinct().take(20)
        if (uid !in expected) return
        val expectedSet = expected.toSet()

        tasks.filter { it.memberUids.toSet() != expectedSet }.take(25).forEach { task ->
            runCatching {
                db.collection("familyGroups").document(groupId)
                    .collection("dailyTasks").document(task.id)
                    .update(
                        mapOf(
                            "memberUids" to expected,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }
        goals.filter { it.memberUids.toSet() != expectedSet }.take(25).forEach { goal ->
            runCatching {
                db.collection("familyGroups").document(groupId)
                    .collection("monthlyGoals").document(goal.id)
                    .update(
                        mapOf(
                            "memberUids" to expected,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }
        entries.filter { it.memberUids.toSet() != expectedSet }.take(25).forEach { entry ->
            runCatching {
                db.collection("familyGroups").document(groupId)
                    .collection("financeEntries").document(entry.id)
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
