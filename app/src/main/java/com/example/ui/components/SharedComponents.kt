package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MemberStatusLabel
import com.example.data.ZoneCategory
import com.example.ui.theme.LocalEloStatusColors

@Composable
fun OfflineStatusBanner(
    isOnline: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    AnimatedVisibility(
        visible = !isOnline,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            color = statusColors.offlineContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("offline_status_banner")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = "Sem conexão com a internet",
                    tint = statusColors.offline,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Modo offline ativo",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Alertas locais ativos. Dados e check-ins serão sincronizados ao reconectar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ConnectionPill(
    isOnline: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    val dotColor = if (isOnline) statusColors.live else statusColors.offline
    val bgColor = if (isOnline) statusColors.liveContainer else statusColors.offlineContainer
    val label = if (isOnline) "AO VIVO" else "OFFLINE"

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        modifier = modifier.testTag("connection_status_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun StatusBadge(
    status: MemberStatusLabel,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    val (bg, fg) = when (status) {
        MemberStatusLabel.ONLINE, MemberStatusLabel.CHECKED_IN ->
            statusColors.liveContainer to statusColors.live
        MemberStatusLabel.MOVING ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        MemberStatusLabel.OFFLINE ->
            statusColors.offlineContainer to statusColors.offline
        MemberStatusLabel.SOS ->
            statusColors.sosContainer to statusColors.sos
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = status.labelPt,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun BatteryBadge(
    percent: Int,
    charging: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    val icon = when {
        charging -> Icons.Rounded.BatteryChargingFull
        percent <= 20 -> Icons.Rounded.BatteryAlert
        else -> Icons.Rounded.BatteryStd
    }
    val tint = when {
        charging -> statusColors.live
        percent <= 20 -> statusColors.sos
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Bateria $percent por cento",
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}

@Composable
fun MemberAvatar(
    name: String,
    status: MemberStatusLabel,
    isSelf: Boolean,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalEloStatusColors.current
    val accent = when (status) {
        MemberStatusLabel.SOS -> statusColors.sos
        MemberStatusLabel.OFFLINE -> statusColors.offline
        MemberStatusLabel.ONLINE, MemberStatusLabel.CHECKED_IN -> statusColors.live
        MemberStatusLabel.MOVING -> MaterialTheme.colorScheme.primary
    }
    val containerColor = if (isSelf) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val textColor = if (isSelf) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "F" }

    Box(modifier = modifier.size(size)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(containerColor)
                .border(2.dp, accent, CircleShape)
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
        Box(
            modifier = Modifier
                .size(12.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(2.dp)
                .clip(CircleShape)
                .background(accent)
        )
    }
}

fun zoneCategoryIcon(category: ZoneCategory): ImageVector = when (category) {
    ZoneCategory.HOME -> Icons.Rounded.Home
    ZoneCategory.SCHOOL -> Icons.Rounded.School
    ZoneCategory.WORK -> Icons.Rounded.Work
    ZoneCategory.OTHER -> Icons.Rounded.LocationOn
}

@Composable
fun NoGroupOnboardingCard(
    onCreateGroup: () -> Unit,
    onJoinGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_family),
                contentDescription = "Ilustração de casa protegida pela família",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Monte seu círculo familiar",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Crie um grupo para acompanhar familiares em tempo real, definir zonas seguras e receber alertas mesmo offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onCreateGroup,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("empty_create_group_button")
            ) {
                Text("Criar grupo de família", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onJoinGroup,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("empty_join_group_button")
            ) {
                Text("Entrar com código", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
