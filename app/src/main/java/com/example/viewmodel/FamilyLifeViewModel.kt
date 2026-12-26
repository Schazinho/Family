package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DailyTask
import com.example.data.FamilyGroup
import com.example.data.FamilyLifeRepository
import com.example.data.FinanceEntry
import com.example.data.FinanceEntryType
import com.example.data.FinancePillar
import com.example.data.MonthlyGoal
import com.example.data.TaskCategory
import com.example.data.UiState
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyLifeViewModel(
    private val repository: FamilyLifeRepository,
    val currentUserId: String,
    val currentUserName: String
) : ViewModel() {

    private val _activeGroup = MutableStateFlow<FamilyGroup?>(null)

    private val _feedbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedbackMessages: SharedFlow<String> = _feedbackMessages.asSharedFlow()

    val tasksState: StateFlow<UiState<List<DailyTask>>> = _activeGroup
        .flatMapLatest { group ->
            if (group == null) {
                flowOf<UiState<List<DailyTask>>>(UiState.Success(emptyList()))
            } else {
                repository.observeDailyTasks(currentUserId, group.id)
                    .map<List<DailyTask>, UiState<List<DailyTask>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        val root = fsError ?: error
                        Log.w(TAG, "Error observing daily tasks", root)
                        emit(UiState.Error(userFriendlyFirestoreMessage(root)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val goalsState: StateFlow<UiState<List<MonthlyGoal>>> = _activeGroup
        .flatMapLatest { group ->
            if (group == null) {
                flowOf<UiState<List<MonthlyGoal>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMonthlyGoals(currentUserId, group.id)
                    .map<List<MonthlyGoal>, UiState<List<MonthlyGoal>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        val root = fsError ?: error
                        Log.w(TAG, "Error observing monthly goals", root)
                        emit(UiState.Error(userFriendlyFirestoreMessage(root)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val entriesState: StateFlow<UiState<List<FinanceEntry>>> = _activeGroup
        .flatMapLatest { group ->
            if (group == null) {
                flowOf<UiState<List<FinanceEntry>>>(UiState.Success(emptyList()))
            } else {
                repository.observeFinanceEntries(currentUserId, group.id)
                    .map<List<FinanceEntry>, UiState<List<FinanceEntry>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        val root = fsError ?: error
                        Log.w(TAG, "Error observing finance entries", root)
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
            combine(_activeGroup, tasksState, goalsState, entriesState) { group, tState, gState, eState ->
                SyncSnapshot(
                    group = group,
                    tasks = (tState as? UiState.Success)?.data.orEmpty(),
                    goals = (gState as? UiState.Success)?.data.orEmpty(),
                    entries = (eState as? UiState.Success)?.data.orEmpty()
                )
            }.collect { snap ->
                val group = snap.group ?: return@collect
                if (snap.tasks.isEmpty() && snap.goals.isEmpty() && snap.entries.isEmpty()) {
                    return@collect
                }
                val expectedSet = group.memberUids.toSet()
                val needsSync = snap.tasks.any { it.memberUids.toSet() != expectedSet } ||
                    snap.goals.any { it.memberUids.toSet() != expectedSet } ||
                    snap.entries.any { it.memberUids.toSet() != expectedSet }
                if (needsSync) {
                    repository.syncMembershipOnLifeCollections(
                        groupId = group.id,
                        currentMemberUids = group.memberUids,
                        tasks = snap.tasks,
                        goals = snap.goals,
                        entries = snap.entries
                    )
                }
            }
        }
    }

    fun updateActiveGroup(group: FamilyGroup?) {
        _activeGroup.value = group
    }

    fun addDailyTask(
        title: String,
        assignedToUid: String,
        assignedToName: String,
        dateKey: String,
        category: TaskCategory,
        isOnline: Boolean
    ) {
        val group = _activeGroup.value ?: run {
            _feedbackMessages.tryEmit("Crie ou entre em um grupo de família primeiro.")
            return
        }
        viewModelScope.launch {
            val result = repository.createDailyTask(
                groupId = group.id,
                title = title,
                assignedToUid = assignedToUid,
                assignedToName = assignedToName,
                dateKey = dateKey,
                category = category,
                memberUids = group.memberUids
            )
            result.onSuccess {
                _feedbackMessages.tryEmit(
                    if (isOnline) "Tarefa adicionada!"
                    else "Tarefa salva offline • Será sincronizada."
                )
            }.onFailure { error ->
                _feedbackMessages.tryEmit(error.message ?: userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun toggleDailyTask(task: DailyTask) {
        val group = _activeGroup.value ?: return
        viewModelScope.launch {
            val result = repository.toggleDailyTask(
                groupId = group.id,
                taskId = task.id,
                completed = !task.completed
            )
            result.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun deleteDailyTask(task: DailyTask) {
        val group = _activeGroup.value ?: return
        viewModelScope.launch {
            val result = repository.deleteDailyTask(group.id, task.id)
            result.onSuccess {
                _feedbackMessages.tryEmit("Tarefa removida.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun saveMonthlyGoal(
        existingGoalId: String? = null,
        title: String,
        pillar: FinancePillar,
        monthKey: String,
        targetAmountCents: Long,
        savedAmountCents: Long = 0L,
        isOnline: Boolean
    ) {
        val group = _activeGroup.value ?: run {
            _feedbackMessages.tryEmit("Crie ou entre em um grupo de família primeiro.")
            return
        }
        viewModelScope.launch {
            val result = repository.saveMonthlyGoal(
                groupId = group.id,
                existingGoalId = existingGoalId,
                ownerName = currentUserName,
                title = title,
                pillar = pillar,
                monthKey = monthKey,
                targetAmountCents = targetAmountCents,
                savedAmountCents = savedAmountCents,
                memberUids = group.memberUids
            )
            result.onSuccess {
                val action = if (existingGoalId == null) "criada" else "atualizada"
                val suffix = if (isOnline) "" else " (salva offline)"
                _feedbackMessages.tryEmit("Meta \"$title\" $action$suffix.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(error.message ?: userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun contributeToGoal(
        goal: MonthlyGoal,
        amountCents: Long,
        isOnline: Boolean
    ) {
        val group = _activeGroup.value ?: return
        viewModelScope.launch {
            val result = repository.contributeToGoal(
                groupId = group.id,
                goal = goal,
                amountCents = amountCents,
                ownerName = currentUserName,
                memberUids = group.memberUids
            )
            result.onSuccess {
                val reached = (goal.savedAmountCents + amountCents) >= goal.targetAmountCents
                _feedbackMessages.tryEmit(
                    when {
                        reached -> "Parabéns! Você atingiu a meta \"${goal.title}\"!"
                        isOnline -> "Aporte registrado na meta!"
                        else -> "Aporte salvo offline • Será sincronizado."
                    }
                )
            }.onFailure { error ->
                _feedbackMessages.tryEmit(error.message ?: userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun deleteMonthlyGoal(goal: MonthlyGoal) {
        val group = _activeGroup.value ?: return
        viewModelScope.launch {
            val result = repository.deleteMonthlyGoal(group.id, goal.id)
            result.onSuccess {
                _feedbackMessages.tryEmit("Meta \"${goal.title}\" removida.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun addFinanceEntry(
        title: String,
        entryType: FinanceEntryType,
        pillar: FinancePillar,
        amountCents: Long,
        monthKey: String,
        isOnline: Boolean
    ) {
        val group = _activeGroup.value ?: run {
            _feedbackMessages.tryEmit("Crie ou entre em um grupo de família primeiro.")
            return
        }
        viewModelScope.launch {
            val result = repository.addFinanceEntry(
                groupId = group.id,
                ownerName = currentUserName,
                title = title,
                entryType = entryType,
                pillar = pillar,
                amountCents = amountCents,
                monthKey = monthKey,
                memberUids = group.memberUids
            )
            result.onSuccess {
                _feedbackMessages.tryEmit(
                    if (isOnline) "Lançamento registrado!"
                    else "Lançamento salvo offline • Será sincronizado."
                )
            }.onFailure { error ->
                _feedbackMessages.tryEmit(error.message ?: userFriendlyFirestoreMessage(error))
            }
        }
    }

    fun deleteFinanceEntry(entry: FinanceEntry) {
        val group = _activeGroup.value ?: return
        viewModelScope.launch {
            val result = repository.deleteFinanceEntry(group.id, entry.id)
            result.onSuccess {
                _feedbackMessages.tryEmit("Lançamento removido.")
            }.onFailure { error ->
                _feedbackMessages.tryEmit(userFriendlyFirestoreMessage(error))
            }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private data class SyncSnapshot(
        val group: FamilyGroup?,
        val tasks: List<DailyTask>,
        val goals: List<MonthlyGoal>,
        val entries: List<FinanceEntry>
    )

    private companion object {
        const val TAG = "FamilyLifeViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
