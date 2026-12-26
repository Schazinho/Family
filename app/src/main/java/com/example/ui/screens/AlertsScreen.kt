package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AlertEvent
import com.example.data.AlertType
import com.example.data.UserProfile
import com.example.service.DeviceTelemetry
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.theme.LocalEloStatusColors

private enum class AlertFilter(val label: String) {
    ALL("Todos"),
    ZONES("Zonas"),
    CHECK_IN("Check-ins"),
    SOS("SOS")
}

@Composable
fun AlertsScreen(
    userName: String,
    userEmail: String?,
    userProfile: UserProfile?,
    alerts: List<AlertEvent>,
    isOnline: Boolean,
    onToggleTracking: (Boolean) -> Unit,
    onToggleOfflineAlerts: (Boolean) -> Unit,
    onTestOfflineNotification: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    var activeFilter by remember { mutableStateOf(AlertFilter.ALL) }

    val filteredAlerts = remember(alerts, activeFilter) {
        when (activeFilter) {
            AlertFilter.ALL -> alerts
            AlertFilter.ZONES -> alerts.filter {
                it.parsedType == AlertType.ENTER_ZONE || it.parsedType == AlertType.EXIT_ZONE
            }
            AlertFilter.CHECK_IN -> alerts.filter {
                it.parsedType == AlertType.CHECK_IN || it.parsedType == AlertType.GROUP_JOINED
            }
            AlertFilter.SOS -> alerts.filter { it.parsedType == AlertType.SOS }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Column {
                Text(
                    text = "Alertas e Ajustes",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Histórico da família e notificações offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            OfflineStatusBanner(isOnline = isOnline)
        }

        // Settings & Notification controls card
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rastreamento em segundo plano",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Mantém o GPS ativo para atualizar o grupo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = userProfile?.trackingEnabled ?: true,
                            onCheckedChange = onToggleTracking,
                            modifier = Modifier.testTag("toggle_tracking_switch")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Alertas locais offline",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Dispara notificações de zonas mesmo sem rede",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = userProfile?.offlineAlertsEnabled ?: true,
                            onCheckedChange = onToggleOfflineAlerts,
                            modifier = Modifier.testTag("toggle_offline_alerts_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = onTestOfflineNotification,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_notification_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Testar notificação local")
                    }
                }
            }
        }

        // Filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AlertFilter.entries) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("alert_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredAlerts.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsNone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Nenhum alerta neste filtro ainda",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Check-ins, entradas/saídas de zonas e SOS aparecem aqui em tempo real.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredAlerts, key = { it.id.ifBlank { "${it.userId}_${it.createdAt?.nanoseconds}" } }) { alert ->
                val (icon, tint, bg) = when (alert.parsedType) {
                    AlertType.SOS -> Triple(Icons.Rounded.Warning, statusColors.sos, statusColors.sosContainer)
                    AlertType.ENTER_ZONE -> Triple(Icons.AutoMirrored.Rounded.Login, statusColors.live, statusColors.liveContainer)
                    AlertType.EXIT_ZONE -> Triple(Icons.AutoMirrored.Rounded.Logout, statusColors.offline, statusColors.offlineContainer)
                    AlertType.CHECK_IN -> Triple(Icons.Rounded.CheckCircle, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                    AlertType.OFFLINE_NOTICE -> Triple(Icons.Rounded.CloudOff, statusColors.offline, statusColors.offlineContainer)
                    AlertType.GROUP_JOINED -> Triple(Icons.Rounded.GroupAdd, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp)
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
                                contentDescription = alert.parsedType.labelPt,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = alert.parsedType.labelPt,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tint
                                )
                                Text(
                                    text = DeviceTelemetry.formatRelativeTime(alert.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (alert.offlineOrigin) {
                                Surface(
                                    color = statusColors.offlineContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "Registrado offline • sincronizado",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColors.offline,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Account footer card
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userName,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOutClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sair")
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
