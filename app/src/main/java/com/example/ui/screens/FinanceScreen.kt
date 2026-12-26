package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FamilyGroup
import com.example.data.FamilyMemberStatus
import com.example.data.FinanceEntry
import com.example.data.FinanceEntryType
import com.example.data.MonthlyGoal
import com.example.ui.components.FormatUtils
import com.example.ui.components.NoGroupOnboardingCard
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.computeBudgetBreakdown
import com.example.ui.theme.LocalEloStatusColors
import com.example.ui.theme.JetBrainsMono

@Composable
fun FinanceScreen(
    currentUserId: String,
    activeGroup: FamilyGroup?,
    members: List<FamilyMemberStatus>,
    goals: List<MonthlyGoal>,
    entries: List<FinanceEntry>,
    selectedMonthKey: String,
    selectedMemberUid: String?,
    isOnline: Boolean,
    onChangeMonth: (String) -> Unit,
    onSelectMember: (String?) -> Unit,
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit,
    onAddGoalClick: () -> Unit,
    onContributeGoalClick: (MonthlyGoal) -> Unit,
    onDeleteGoalClick: (MonthlyGoal) -> Unit,
    onAddEntryClick: () -> Unit,
    onDeleteEntryClick: (FinanceEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current

    val memberOptions = remember(members, currentUserId) {
        val list = members.map { it.userId to (if (it.userId == currentUserId) "Você" else it.displayName) }
            .toMutableList()
        if (list.none { it.first == currentUserId }) {
            list.add(0, currentUserId to "Você")
        }
        list
    }

    val monthGoals = remember(goals, selectedMonthKey, selectedMemberUid) {
        goals.filter { goal ->
            goal.monthKey == selectedMonthKey &&
                (selectedMemberUid == null || goal.ownerUid == selectedMemberUid)
        }
    }

    val monthEntries = remember(entries, selectedMonthKey, selectedMemberUid) {
        entries.filter { entry ->
            entry.monthKey == selectedMonthKey &&
                (selectedMemberUid == null || entry.ownerUid == selectedMemberUid)
        }
    }

    val breakdown = remember(monthEntries, monthGoals) {
        computeBudgetBreakdown(monthEntries, monthGoals)
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Header + Month switcher
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Finanças",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Educação financeira e metas mensais",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeGroup != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(50)
                        )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onChangeMonth(FormatUtils.shiftMonthKey(selectedMonthKey, -1)) },
                                modifier = Modifier.testTag("finance_prev_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Mês anterior",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = FormatUtils.formatMonthLabelPt(selectedMonthKey),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = { onChangeMonth(FormatUtils.shiftMonthKey(selectedMonthKey, 1)) },
                                modifier = Modifier.testTag("finance_next_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Próximo mês",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            OfflineStatusBanner(isOnline = isOnline)
        }

        if (activeGroup == null) {
            item {
                NoGroupOnboardingCard(
                    onCreateGroup = onCreateGroupClick,
                    onJoinGroup = onJoinGroupClick
                )
            }
            return@LazyColumn
        }

        // Per-member selector
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = selectedMemberUid == null,
                    onClick = { onSelectMember(null) },
                    label = { Text("Família toda") },
                    modifier = Modifier.testTag("finance_filter_all")
                )
                memberOptions.forEach { (uid, label) ->
                    FilterChip(
                        selected = selectedMemberUid == uid,
                        onClick = { onSelectMember(uid) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("finance_filter_member_$uid")
                    )
                }
            }
        }

        // Monthly Summary Hero Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text(
                            text = if (selectedMemberUid == null) "Saldo disponível da família"
                            else "Saldo disponível do mês",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Text(
                            text = FormatUtils.formatBrl(breakdown.balanceCents),
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SummaryStatChip(
                            label = "Receitas",
                            amount = FormatUtils.formatBrl(breakdown.incomeCents),
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatChip(
                            label = "Gastos",
                            amount = FormatUtils.formatBrl(breakdown.expenseCents),
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatChip(
                            label = "Poupado",
                            amount = FormatUtils.formatBrl(breakdown.savingCents),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 50 / 30 / 20 Financial Education Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            tint = statusColors.offline,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Educação Financeira • Regra 50/30/20",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    PillarBarRow(
                        label = "Essenciais (meta 50%)",
                        amount = FormatUtils.formatBrl(breakdown.essentialCents),
                        actualPct = breakdown.essentialPct,
                        color = MaterialTheme.colorScheme.primary
                    )
                    PillarBarRow(
                        label = "Lazer e desejos (meta 30%)",
                        amount = FormatUtils.formatBrl(breakdown.leisureCents),
                        actualPct = breakdown.leisurePct,
                        color = statusColors.offline
                    )
                    PillarBarRow(
                        label = "Poupança e educação (meta 20%)",
                        amount = FormatUtils.formatBrl(breakdown.futureCents),
                        actualPct = breakdown.futurePct,
                        color = statusColors.live
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = breakdown.educationTip,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Monthly Goals Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Metas Mensais",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                FilledTonalButton(
                    onClick = onAddGoalClick,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("add_goal_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Nova meta")
                }
            }
        }

        if (monthGoals.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Nenhuma meta para ${FormatUtils.formatMonthLabelPt(selectedMonthKey)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Defina metas de reserva, estudo ou lazer para incentivar o planejamento de cada familiar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(monthGoals, key = { it.id }) { goal ->
                val isOwner = goal.ownerUid == currentUserId
                val ownerLabel = if (isOwner) "Você" else goal.ownerName
                val completed = goal.targetAmountCents > 0L && goal.savedAmountCents >= goal.targetAmountCents
                val pct = (goal.progressFraction * 100f).toInt()

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        .testTag("goal_card_${goal.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = goal.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$ownerLabel • ${goal.parsedPillar.labelPt}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = if (completed) statusColors.liveContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (completed) "Concluída!" else "$pct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (completed) statusColors.live
                                    else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { goal.progressFraction },
                            color = if (completed) statusColors.live else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${FormatUtils.formatBrl(goal.savedAmountCents)} / ${FormatUtils.formatBrl(goal.targetAmountCents)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = JetBrainsMono,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isOwner) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onContributeGoalClick(goal) },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("contribute_goal_${goal.id}")
                                    ) {
                                        Text("+ Aportar", style = MaterialTheme.typography.labelMedium)
                                    }
                                    IconButton(
                                        onClick = { onDeleteGoalClick(goal) },
                                        modifier = Modifier.testTag("delete_goal_${goal.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Excluir meta",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Finance Entries Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Lançamentos do Mês",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Button(
                    onClick = onAddEntryClick,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("add_entry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lançar")
                }
            }
        }

        if (monthEntries.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Text(
                        text = "Nenhum lançamento neste mês ainda. Registre receitas, gastos ou aportes para ativar a análise 50/30/20.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(monthEntries, key = { it.id }) { entry ->
                val isOwner = entry.ownerUid == currentUserId
                val (icon, tint, bg, prefix) = when (entry.parsedType) {
                    FinanceEntryType.INCOME -> QuadStyle(
                        Icons.Rounded.ArrowDownward,
                        statusColors.live,
                        statusColors.liveContainer,
                        "+"
                    )
                    FinanceEntryType.SAVING -> QuadStyle(
                        Icons.Rounded.Savings,
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primaryContainer,
                        ""
                    )
                    FinanceEntryType.EXPENSE -> QuadStyle(
                        Icons.Rounded.ArrowUpward,
                        statusColors.sos,
                        statusColors.sosContainer,
                        "-"
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                        .testTag("finance_entry_${entry.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(bg)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = entry.parsedType.labelPt,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (isOwner) "Você" else entry.ownerName} • ${entry.parsedPillar.labelPt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "$prefix${FormatUtils.formatBrl(entry.amountCents)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            color = tint
                        )
                        if (isOwner) {
                            IconButton(
                                onClick = { onDeleteEntryClick(entry) },
                                modifier = Modifier.testTag("delete_entry_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Excluir lançamento",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(64.dp))
        }
    }
}

@Composable
private fun SummaryStatChip(
    label: String,
    amount: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                maxLines = 1
            )
            Text(
                text = amount,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PillarBarRow(
    label: String,
    amount: String,
    actualPct: Int,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$actualPct% • $amount",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { (actualPct / 100f).coerceIn(0f, 1f) },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
        )
    }
}

private data class QuadStyle(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
    val background: Color,
    val prefix: String
)
