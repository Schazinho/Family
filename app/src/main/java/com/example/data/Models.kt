package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MemberStatusLabel(val labelPt: String) {
    ONLINE("Online"),
    MOVING("Em movimento"),
    OFFLINE("Offline"),
    SOS("SOS"),
    CHECKED_IN("Check-in");

    companion object {
        fun fromRaw(raw: String): MemberStatusLabel =
            entries.firstOrNull { it.name == raw } ?: ONLINE
    }
}

enum class ZoneCategory(val labelPt: String) {
    HOME("Casa"),
    SCHOOL("Escola"),
    WORK("Trabalho"),
    OTHER("Outro");

    companion object {
        fun fromRaw(raw: String): ZoneCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class AlertType(val labelPt: String) {
    ENTER_ZONE("Entrada em zona"),
    EXIT_ZONE("Saída de zona"),
    CHECK_IN("Check-in seguro"),
    SOS("Emergência SOS"),
    OFFLINE_NOTICE("Aviso offline"),
    GROUP_JOINED("Novo membro");

    companion object {
        fun fromRaw(raw: String): AlertType =
            entries.firstOrNull { it.name == raw } ?: CHECK_IN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeGroupId: String = "",
    val trackingEnabled: Boolean = true,
    val offlineAlertsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteCode(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyMemberStatus(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val batteryPercent: Long = 100L,
    val charging: Boolean = false,
    val statusLabel: String = MemberStatusLabel.ONLINE.name,
    val note: String = "",
    val sharingLocation: Boolean = true,
    @ServerTimestamp val recordedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: MemberStatusLabel
        get() = MemberStatusLabel.fromRaw(statusLabel)
}

@Keep
@IgnoreExtraProperties
data class SafeZone(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val name: String = "",
    val category: String = ZoneCategory.HOME.name,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Double = 200.0,
    val notifyEnter: Boolean = true,
    val notifyExit: Boolean = true,
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: ZoneCategory
        get() = ZoneCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class AlertEvent(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val userName: String = "",
    val type: String = AlertType.CHECK_IN.name,
    val message: String = "",
    val zoneName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val offlineOrigin: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: AlertType
        get() = AlertType.fromRaw(type)
}

enum class TaskCategory(val labelPt: String) {
    HOME("Casa"),
    STUDY("Estudo"),
    HEALTH("Saúde"),
    FINANCE("Finanças"),
    OTHER("Outro");

    companion object {
        fun fromRaw(raw: String): TaskCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class FinancePillar(val labelPt: String, val budgetGroupPt: String, val targetPercent: Int) {
    ESSENTIAL("Essenciais", "Necessidades", 50),
    LEISURE("Lazer", "Desejos", 30),
    SAVE("Poupança", "Futuro", 20),
    STUDY("Educação", "Futuro", 20);

    companion object {
        fun fromRaw(raw: String): FinancePillar =
            entries.firstOrNull { it.name == raw } ?: ESSENTIAL
    }
}

enum class FinanceEntryType(val labelPt: String) {
    INCOME("Receita"),
    EXPENSE("Gasto"),
    SAVING("Poupança");

    companion object {
        fun fromRaw(raw: String): FinanceEntryType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

@Keep
@IgnoreExtraProperties
data class DailyTask(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val title: String = "",
    val assignedToUid: String = "",
    val assignedToName: String = "",
    val createdBy: String = "",
    val dateKey: String = "",
    val category: String = TaskCategory.HOME.name,
    val completed: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: TaskCategory
        get() = TaskCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class MonthlyGoal(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val title: String = "",
    val pillar: String = FinancePillar.SAVE.name,
    val monthKey: String = "",
    val targetAmountCents: Long = 0L,
    val savedAmountCents: Long = 0L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedPillar: FinancePillar
        get() = FinancePillar.fromRaw(pillar)

    val progressFraction: Float
        get() = if (targetAmountCents <= 0L) 0f
        else (savedAmountCents.toFloat() / targetAmountCents.toFloat()).coerceIn(0f, 1f)
}

@Keep
@IgnoreExtraProperties
data class FinanceEntry(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val title: String = "",
    val entryType: String = FinanceEntryType.EXPENSE.name,
    val pillar: String = FinancePillar.ESSENTIAL.name,
    val amountCents: Long = 0L,
    val monthKey: String = "",
    val goalId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: FinanceEntryType
        get() = FinanceEntryType.fromRaw(entryType)

    val parsedPillar: FinancePillar
        get() = FinancePillar.fromRaw(pillar)
}

