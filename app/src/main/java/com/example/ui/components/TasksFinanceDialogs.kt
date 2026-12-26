package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.FinanceEntryType
import com.example.data.FinancePillar
import com.example.data.MonthlyGoal

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyGoalDialog(
    monthKey: String,
    existingGoal: MonthlyGoal? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, pillar: FinancePillar, targetAmountCents: Long, savedAmountCents: Long) -> Unit
) {
    var title by remember { mutableStateOf(existingGoal?.title.orEmpty()) }
    var pillar by remember { mutableStateOf(existingGoal?.parsedPillar ?: FinancePillar.SAVE) }
    var amountInput by remember {
        mutableStateOf(
            existingGoal?.let { (it.targetAmountCents / 100.0).toString().replace(".", ",") }.orEmpty()
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingGoal == null) "Nova meta mensal" else "Editar meta",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Mês de referência: ${FormatUtils.formatMonthLabelPt(monthKey)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(60)
                        errorText = null
                    },
                    label = { Text("Nome da meta") },
                    placeholder = { Text("Ex.: Reserva de emergência") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_title_input")
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        errorText = null
                    },
                    label = { Text("Valor objetivo (R$)") },
                    placeholder = { Text("Ex.: 500,00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_amount_input")
                )
                Text(
                    text = "Pilar da educação financeira",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FinancePillar.entries.forEach { option ->
                        FilterChip(
                            selected = pillar == option,
                            onClick = { pillar = option },
                            label = { Text(option.labelPt) },
                            modifier = Modifier.testTag("goal_pillar_${option.name.lowercase()}")
                        )
                    }
                }
                errorText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cents = FormatUtils.parseBrlToCents(amountInput)
                    when {
                        cleanTitle.length < 2 -> errorText = "Informe um nome com ao menos 2 letras."
                        cents == null || cents <= 0L -> errorText = "Informe um valor maior que zero."
                        cents > 1_000_000_000L -> errorText = "Valor acima do limite permitido."
                        else -> onSave(cleanTitle, pillar, cents, existingGoal?.savedAmountCents ?: 0L)
                    }
                },
                modifier = Modifier.testTag("goal_save_button")
            ) {
                Text("Salvar meta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun ContributeGoalDialog(
    goal: MonthlyGoal,
    onDismiss: () -> Unit,
    onConfirm: (amountCents: Long) -> Unit
) {
    var amountInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val remaining = (goal.targetAmountCents - goal.savedAmountCents).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Aportar na meta",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = goal.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Atual: ${FormatUtils.formatBrl(goal.savedAmountCents)} de ${FormatUtils.formatBrl(goal.targetAmountCents)}" +
                        if (remaining > 0L) " • Falta ${FormatUtils.formatBrl(remaining)}" else " • Meta concluída!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        errorText = null
                    },
                    label = { Text("Valor do aporte (R$)") },
                    placeholder = { Text("Ex.: 50,00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contribute_amount_input")
                )
                errorText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = FormatUtils.parseBrlToCents(amountInput)
                    if (cents == null || cents <= 0L) {
                        errorText = "Informe um valor maior que zero."
                    } else if (cents > 100_000_000L) {
                        errorText = "Valor acima do limite permitido."
                    } else {
                        onConfirm(cents)
                    }
                },
                modifier = Modifier.testTag("contribute_confirm_button")
            ) {
                Text("Registrar aporte")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanceEntryDialog(
    monthKey: String,
    onDismiss: () -> Unit,
    onSave: (title: String, entryType: FinanceEntryType, pillar: FinancePillar, amountCents: Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var entryType by remember { mutableStateOf(FinanceEntryType.EXPENSE) }
    var pillar by remember { mutableStateOf(FinancePillar.ESSENTIAL) }
    var amountInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Novo lançamento",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Mês: ${FormatUtils.formatMonthLabelPt(monthKey)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FinanceEntryType.entries.forEach { type ->
                        FilterChip(
                            selected = entryType == type,
                            onClick = {
                                entryType = type
                                if (type == FinanceEntryType.SAVING && pillar != FinancePillar.STUDY) {
                                    pillar = FinancePillar.SAVE
                                }
                            },
                            label = { Text(type.labelPt) },
                            modifier = Modifier.testTag("entry_type_${type.name.lowercase()}")
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(60)
                        errorText = null
                    },
                    label = { Text("Descrição") },
                    placeholder = { Text("Ex.: Mercado, Mesada, Curso") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("entry_title_input")
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        errorText = null
                    },
                    label = { Text("Valor (R$)") },
                    placeholder = { Text("Ex.: 120,50") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("entry_amount_input")
                )
                if (entryType != FinanceEntryType.INCOME) {
                    Text(
                        text = "Categoria 50/30/20",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FinancePillar.entries.forEach { option ->
                            FilterChip(
                                selected = pillar == option,
                                onClick = { pillar = option },
                                label = { Text(option.labelPt) },
                                modifier = Modifier.testTag("entry_pillar_${option.name.lowercase()}")
                            )
                        }
                    }
                }
                errorText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cents = FormatUtils.parseBrlToCents(amountInput)
                    when {
                        cleanTitle.length < 2 -> errorText = "Informe uma descrição com ao menos 2 letras."
                        cents == null || cents <= 0L -> errorText = "Informe um valor maior que zero."
                        cents > 100_000_000L -> errorText = "Valor acima do limite permitido."
                        else -> onSave(cleanTitle, entryType, pillar, cents)
                    }
                },
                modifier = Modifier.testTag("entry_save_button")
            ) {
                Text("Adicionar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
