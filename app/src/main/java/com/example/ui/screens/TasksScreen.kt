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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DailyTask
import com.example.data.FamilyGroup
import com.example.data.FamilyMemberStatus
import com.example.data.TaskCategory
import com.example.ui.components.FormatUtils
import com.example.ui.components.NoGroupOnboardingCard
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.theme.LocalEloStatusColors

@Composable
fun TasksScreen(
    currentUserId: String,
    currentUserName: String,
    activeGroup: FamilyGroup?,
    members: List<FamilyMemberStatus>,
    tasks: List<DailyTask>,
    isOnline: Boolean,
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit,
    onAddTask: (title: String, assignedUid: String, assignedName: String, dateKey: String, category: TaskCategory) -> Unit,
    onToggleTask: (DailyTask) -> Unit,
    onDeleteTask: (DailyTask) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    val todayKey = remember { FormatUtils.todayDateKey() }

    // Ensure current user always appears in assignee picker
    val memberOptions = remember(members, currentUserId, currentUserName) {
        val list = members.map { it.userId to (if (it.userId == currentUserId) "Você" else it.displayName) }
            .toMutableList()
        if (list.none { it.first == currentUserId }) {
            list.add(0, currentUserId to "Você")
        }
        list
    }

    var newTaskTitle by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(TaskCategory.HOME) }
    var selectedAssigneeUid by remember { mutableStateOf(currentUserId) }
    var filterOnlyToday by remember { mutableStateOf(true) }
    var filterMemberUid by remember { mutableStateOf<String?>(null) }

    val filteredTasks = remember(tasks, filterOnlyToday, filterMemberUid, todayKey) {
        tasks.filter { task ->
            val matchDate = !filterOnlyToday || task.dateKey == todayKey
            val matchMember = filterMemberUid == null || task.assignedToUid == filterMemberUid
            matchDate && matchMember
        }
    }

    val doneCount = filteredTasks.count { it.completed }
    val totalCount = filteredTasks.size
    val progress = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()

    fun submitQuickTask() {
        val clean = newTaskTitle.trim()
        if (clean.length < 2) return
        val assigneeLabel = memberOptions.firstOrNull { it.first == selectedAssigneeUid }?.second
        val resolvedName = if (selectedAssigneeUid == currentUserId) {
            currentUserName.ifBlank { "Você" }
        } else {
            assigneeLabel ?: currentUserName.ifBlank { "Familiar" }
        }
        onAddTask(clean, selectedAssigneeUid, resolvedName, todayKey, selectedCategory)
        newTaskTitle = ""
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Tarefas Diárias",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Rotina da família • ${FormatUtils.formatDateKeyShort(todayKey)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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

        // Quick-add input card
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
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Adicionar tarefa de hoje",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = newTaskTitle,
                            onValueChange = { newTaskTitle = it.take(100) },
                            placeholder = { Text("Ex.: Anotar gastos ou estudar 30 min") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitQuickTask() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_task_input")
                        )
                        FilledIconButton(
                            onClick = { submitQuickTask() },
                            enabled = newTaskTitle.trim().length >= 2,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("quick_task_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Adicionar tarefa"
                            )
                        }
                    }

                    // Category chips
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        TaskCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.labelPt) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = taskCategoryIcon(cat),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("task_cat_${cat.name.lowercase()}")
                            )
                        }
                    }

                    // Assignee selector
                    if (memberOptions.size > 1) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = "Para:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            memberOptions.forEach { (uid, label) ->
                                FilterChip(
                                    selected = selectedAssigneeUid == uid,
                                    onClick = { selectedAssigneeUid = uid },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("task_assignee_$uid")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Daily Progress Summary
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                imageVector = Icons.Rounded.TaskAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (filterOnlyToday) "Progresso de hoje" else "Progresso geral",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = "$doneCount de $totalCount concluídas",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (totalCount > 0 && doneCount == totalCount) statusColors.live
                        else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }
        }

        // Filters row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = filterOnlyToday,
                    onClick = { filterOnlyToday = true },
                    label = { Text("Hoje") },
                    modifier = Modifier.testTag("task_filter_today")
                )
                FilterChip(
                    selected = !filterOnlyToday,
                    onClick = { filterOnlyToday = false },
                    label = { Text("Todas") },
                    modifier = Modifier.testTag("task_filter_all")
                )
                FilterChip(
                    selected = filterMemberUid == null,
                    onClick = { filterMemberUid = null },
                    label = { Text("Família toda") },
                    modifier = Modifier.testTag("task_filter_everyone")
                )
                memberOptions.forEach { (uid, label) ->
                    FilterChip(
                        selected = filterMemberUid == uid,
                        onClick = { filterMemberUid = uid },
                        label = { Text(label) },
                        modifier = Modifier.testTag("task_filter_member_$uid")
                    )
                }
            }
        }

        if (filteredTasks.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TaskAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Nenhuma tarefa por aqui",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Use o campo acima para incluir hábitos diários, estudos ou cuidados com as finanças da casa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                val isMine = task.assignedToUid == currentUserId
                val assigneeDisplay = if (isMine) "Você" else task.assignedToName

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = if (task.completed) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (task.completed) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(18.dp)
                        )
                        .testTag("task_item_${task.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        IconButton(
                            onClick = { onToggleTask(task) },
                            modifier = Modifier.testTag("task_toggle_${task.id}")
                        ) {
                            Icon(
                                imageVector = if (task.completed) Icons.Rounded.CheckCircle
                                else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (task.completed) "Desmarcar tarefa" else "Concluir tarefa",
                                tint = if (task.completed) statusColors.live
                                else MaterialTheme.colorScheme.primary
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = taskCategoryIcon(task.parsedCategory),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = task.parsedCategory.labelPt,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = "$assigneeDisplay • ${FormatUtils.formatDateKeyShort(task.dateKey)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { onDeleteTask(task) },
                            modifier = Modifier.testTag("task_delete_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir tarefa",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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

private fun taskCategoryIcon(category: TaskCategory): ImageVector = when (category) {
    TaskCategory.HOME -> Icons.Rounded.Home
    TaskCategory.STUDY -> Icons.Rounded.MenuBook
    TaskCategory.HEALTH -> Icons.Rounded.Favorite
    TaskCategory.FINANCE -> Icons.Rounded.AccountBalanceWallet
    TaskCategory.OTHER -> Icons.Rounded.MoreHoriz
}
