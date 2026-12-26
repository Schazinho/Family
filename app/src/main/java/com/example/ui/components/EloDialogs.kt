package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.data.FamilyMemberStatus
import com.example.data.SafeZone
import com.example.data.ZoneCategory
import com.example.service.DeviceTelemetry
import com.example.ui.theme.LocalEloStatusColors
import kotlin.math.roundToInt

@Composable
fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val valid = name.trim().length in 2..50

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Criar grupo de família") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Dê um nome fácil de reconhecer para o seu círculo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 50) name = it },
                    label = { Text("Nome do grupo") },
                    placeholder = { Text("Ex.: Família Santos") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = valid,
                modifier = Modifier.testTag("create_group_confirm_button")
            ) {
                Text("Criar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun JoinGroupDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    val sanitized = code.trim().uppercase().filter { it.isLetterOrDigit() }
    val valid = sanitized.length in 6..10

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Entrar com código") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Digite o código de 6 caracteres compartilhado por alguém da família.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { raw ->
                        if (raw.length <= 10) code = raw.uppercase()
                    },
                    label = { Text("Código de convite") },
                    placeholder = { Text("Ex.: ELO492") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_group_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(sanitized) },
                enabled = valid,
                modifier = Modifier.testTag("join_group_confirm_button")
            ) {
                Text("Entrar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun RenameGroupDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    val valid = name.trim().length in 2..50

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renomear grupo") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 50) name = it },
                label = { Text("Novo nome") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_group_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = valid,
                modifier = Modifier.testTag("rename_group_confirm_button")
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun CheckInDialog(
    isOnline: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var note by remember { mutableStateOf("Cheguei bem!") }
    val quickOptions = listOf("Estou bem!", "Cheguei em casa", "A caminho", "Preciso conversar")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Check-in seguro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isOnline) {
                        "Envie sua posição atual e uma mensagem rápida para toda a família."
                    } else {
                        "Você está offline: o check-in será salvo no aparelho e enviado assim que a internet voltar."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 140) note = it },
                    label = { Text("Mensagem") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkin_note_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickOptions.take(2).forEach { opt ->
                        FilterChip(
                            selected = note == opt,
                            onClick = { note = opt },
                            label = { Text(opt) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickOptions.drop(2).forEach { opt ->
                        FilterChip(
                            selected = note == opt,
                            onClick = { note = opt },
                            label = { Text(opt) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(note) },
                modifier = Modifier.testTag("checkin_confirm_button")
            ) {
                Text("Enviar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun SosConfirmDialog(
    isOnline: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val statusColors = LocalEloStatusColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Enviar alerta SOS?",
                color = statusColors.sos,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                if (isOnline) {
                    "Toda a família receberá uma notificação de emergência prioritária com sua localização atual."
                } else {
                    "Mesmo sem conexão, o alerta será disparado neste aparelho e colocado na fila prioritária para envio imediato ao reconectar."
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = statusColors.sos),
                modifier = Modifier.testTag("sos_confirm_button")
            ) {
                Text("Enviar SOS", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun SafeZoneEditorDialog(
    existingZone: SafeZone?,
    defaultLat: Double,
    defaultLng: Double,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        category: ZoneCategory,
        lat: Double,
        lng: Double,
        radiusMeters: Double,
        notifyEnter: Boolean,
        notifyExit: Boolean
    ) -> Unit
) {
    var name by remember(existingZone) { mutableStateOf(existingZone?.name ?: "") }
    var category by remember(existingZone) { mutableStateOf(existingZone?.parsedCategory ?: ZoneCategory.HOME) }
    var radius by remember(existingZone) { mutableFloatStateOf((existingZone?.radiusMeters ?: 200.0).toFloat()) }
    var notifyEnter by remember(existingZone) { mutableStateOf(existingZone?.notifyEnter ?: true) }
    var notifyExit by remember(existingZone) { mutableStateOf(existingZone?.notifyExit ?: true) }
    val lat = existingZone?.latitude ?: defaultLat.takeIf { it != 0.0 } ?: -23.5505
    val lng = existingZone?.longitude ?: defaultLng.takeIf { it != 0.0 } ?: -46.6333

    val valid = name.trim().length in 2..40

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingZone == null) "Nova zona segura" else "Editar zona segura") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    label = { Text("Nome do local") },
                    placeholder = { Text("Ex.: Casa, Escola") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zone_name_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ZoneCategory.entries.take(2).forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelPt) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ZoneCategory.entries.drop(2).forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelPt) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Column {
                    Text(
                        text = "Raio de alerta: ${radius.roundToInt()} m",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        valueRange = 80f..1500f,
                        steps = 13
                    )
                }

                Text(
                    text = "Centro: ${DeviceTelemetry.formatCoordinates(lat, lng)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Notificar chegada", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = notifyEnter, onCheckedChange = { notifyEnter = it })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Notificar saída", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = notifyExit, onCheckedChange = { notifyExit = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existingZone?.id,
                        name.trim(),
                        category,
                        lat,
                        lng,
                        radius.toDouble(),
                        notifyEnter,
                        notifyExit
                    )
                },
                enabled = valid,
                modifier = Modifier.testTag("zone_save_button")
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun MemberDetailDialog(
    member: FamilyMemberStatus,
    isSelf: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MemberAvatar(
                    name = member.displayName,
                    status = member.parsedStatus,
                    isSelf = isSelf,
                    size = 42.dp
                )
                Column {
                    Text(
                        text = if (isSelf) "${member.displayName} (Você)" else member.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    StatusBadge(status = member.parsedStatus)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Coordenadas: ${DeviceTelemetry.formatCoordinates(member.latitude, member.longitude)}",
                    style = MaterialTheme.typography.labelSmall
                )
                Text(
                    text = "Precisão do GPS: ±${member.accuracyMeters.roundToInt()} m",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bateria: ", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.width(4.dp))
                    BatteryBadge(
                        percent = member.batteryPercent.toInt(),
                        charging = member.charging
                    )
                }
                Text(
                    text = "Última atualização: ${DeviceTelemetry.formatRelativeTime(member.updatedAt ?: member.recordedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (member.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nota: \"${member.note}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("member_detail_close_button")
            ) {
                Text("Fechar")
            }
        }
    )
}

@Composable
fun DeleteGroupConfirmDialog(
    groupName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Excluir grupo?",
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "O grupo \"$groupName\" e o código de convite serão excluídos permanentemente.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("delete_group_confirm_button")
            ) {
                Text("Excluir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun RemoveMemberConfirmDialog(
    memberName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Excluir membro?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "Deseja remover $memberName deste grupo de família?",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("remove_member_confirm_button")
            ) {
                Text("Remover")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

