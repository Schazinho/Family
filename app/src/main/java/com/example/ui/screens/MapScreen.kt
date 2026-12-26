package com.example.ui.screens

import android.location.Location
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FamilyGroup
import com.example.data.FamilyMemberStatus
import com.example.data.SafeZone
import com.example.service.DeviceTelemetry
import com.example.ui.components.BatteryBadge
import com.example.ui.components.ConnectionPill
import com.example.ui.components.MemberAvatar
import com.example.ui.components.NoGroupOnboardingCard
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.FamilyMapView
import com.example.ui.components.StatusBadge
import com.example.ui.theme.LocalEloStatusColors

@Composable
fun MapScreen(
    currentUserId: String,
    activeGroup: FamilyGroup?,
    members: List<FamilyMemberStatus>,
    safeZones: List<SafeZone>,
    latestLocation: Location?,
    isOnline: Boolean,
    hasLocationPermission: Boolean,
    trackingActive: Boolean,
    onRequestLocationPermission: () -> Unit,
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit,
    onOpenCheckInDialog: () -> Unit,
    onOpenSosDialog: () -> Unit,
    onMemberSelected: (FamilyMemberStatus) -> Unit,
    onRefreshLocation: () -> Unit,
    onOpenZonesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    var selectedMemberId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row: Group name + Live/Offline Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeGroup?.name ?: "Edu&Kelly Family",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (activeGroup != null) {
                        "${activeGroup.memberUids.size} membro(s) • ${safeZones.size} zona(s) segura(s)"
                    } else {
                        "Proteção em tempo real e offline"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            ConnectionPill(isOnline = isOnline)
        }

        OfflineStatusBanner(isOnline = isOnline)

        // Location permission banner if not granted
        if (!hasLocationPermission) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("location_permission_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ative a localização",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Necessário para compartilhar sua posição e disparar alertas de zonas mesmo offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    FilledTonalButton(
                        onClick = onRequestLocationPermission,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("grant_location_button")
                    ) {
                        Text("Permitir")
                    }
                }
            }
        }

        if (activeGroup == null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
            ) {
                FamilyMapView(
                    members = emptyList(),
                    safeZones = emptyList(),
                    currentUserId = currentUserId,
                    selectedMemberId = null,
                    fallbackLat = latestLocation?.latitude ?: 0.0,
                    fallbackLng = latestLocation?.longitude ?: 0.0,
                    isOnline = isOnline,
                    onMemberTapped = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
            NoGroupOnboardingCard(
                onCreateGroup = onCreateGroupClick,
                onJoinGroup = onJoinGroupClick
            )
            return@Column
        }

        // Interactive OpenStreetMap Card (real streets + offline disk cache)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
        ) {
            FamilyMapView(
                members = members,
                safeZones = safeZones,
                currentUserId = currentUserId,
                selectedMemberId = selectedMemberId,
                fallbackLat = latestLocation?.latitude ?: 0.0,
                fallbackLng = latestLocation?.longitude ?: 0.0,
                isOnline = isOnline,
                onMemberTapped = { member ->
                    selectedMemberId = member.userId
                    onMemberSelected(member)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Quick Actions Row: Check-in Seguro + SOS + Atualizar GPS
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onOpenCheckInDialog,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .weight(1.35f)
                    .height(54.dp)
                    .testTag("quick_checkin_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Check-in seguro", maxLines = 1)
            }

            Button(
                onClick = onOpenSosDialog,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = statusColors.sos
                ),
                modifier = Modifier
                    .weight(0.9f)
                    .height(54.dp)
                    .testTag("quick_sos_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("SOS", fontWeight = FontWeight.Bold)
            }
        }

        // Secondary Quick Actions: Zonas Seguras shortcut
        FilledTonalButton(
            onClick = onOpenZonesClick,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("map_open_zones_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Zonas seguras (${safeZones.size})",
                style = MaterialTheme.typography.labelLarge
            )
        }

        // Horizontal family strip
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
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "No mapa agora",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            FilledTonalButton(
                onClick = onRefreshLocation,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("refresh_gps_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.GpsFixed,
                    contentDescription = "Atualizar minha localização",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (trackingActive) "GPS ativo" else "Atualizar",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        if (members.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aguardando primeira leitura de GPS do grupo. Toque em \"Check-in seguro\" ou permita o acesso à localização.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(members, key = { it.userId }) { member ->
                    val isSelf = member.userId == currentUserId
                    val isSelected = member.userId == selectedMemberId
                    val distanceText = if (!isSelf && latestLocation != null) {
                        val d = DeviceTelemetry.distanceMeters(
                            latestLocation.latitude,
                            latestLocation.longitude,
                            member.latitude,
                            member.longitude
                        )
                        if (d > 0f) DeviceTelemetry.formatDistance(d) else "—"
                    } else if (isSelf) {
                        "Você"
                    } else {
                        "Sem GPS"
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = if (isSelected) 3.dp else 1.dp,
                        modifier = Modifier
                            .width(172.dp)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                selectedMemberId = member.userId
                                onMemberSelected(member)
                            }
                            .testTag("map_member_card_${member.userId}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                MemberAvatar(
                                    name = member.displayName,
                                    status = member.parsedStatus,
                                    isSelf = isSelf,
                                    size = 40.dp
                                )
                                BatteryBadge(
                                    percent = member.batteryPercent.toInt(),
                                    charging = member.charging
                                )
                            }
                            Column {
                                Text(
                                    text = if (isSelf) "Você" else member.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$distanceText • ${DeviceTelemetry.formatRelativeTime(member.updatedAt ?: member.recordedAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusBadge(status = member.parsedStatus)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}
