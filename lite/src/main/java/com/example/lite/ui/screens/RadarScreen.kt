package com.example.lite.ui.screens

import android.net.wifi.p2p.WifiP2pDevice
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.model.FileItem
import com.example.lite.model.formatBytes
import com.example.lite.ui.components.AppIcons
import com.example.lite.ui.components.AppTopBar
import com.example.lite.ui.components.LiteIcon
import com.example.lite.ui.components.LiteSpinner
import com.example.lite.ui.components.LiteText
import com.example.lite.ui.components.PulseAnimation
import com.example.lite.ui.components.UserAvatarCatalog
import com.example.lite.ui.theme.LiteTheme

@Composable
fun RadarScreen(
    peers: List<WifiP2pDevice>,
    peerUserNames: Map<String, String> = emptyMap(),
    peerAvatars: Map<String, Int> = emptyMap(),
    selectedFiles: List<FileItem>,
    isScanning: Boolean,
    userName: String = "",
    userAvatarIndex: Int = UserAvatarCatalog.DEFAULT_AVATAR_INDEX,
    connectingDeviceAddress: String? = null,
    onBackClick: () -> Unit,
    onDeviceClick: (WifiP2pDevice) -> Unit
) {
    val colors = LiteTheme.colors
    val totalSizeBytes = remember(selectedFiles) { selectedFiles.sumOf { it.sizeBytes } }
    val totalFormattedSize = remember(totalSizeBytes) { formatBytes(totalSizeBytes) }
    val fileCountLabel = if (selectedFiles.size == 1) "1 FILE" else "${selectedFiles.size} FILES"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("radar_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppTopBar(
            title = userName.ifBlank { "Max Lite User" },
            subtitle = "Send via Wi-Fi Direct",
            onBackClick = onBackClick,
            actions = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("radar_files_summary_pill")
                ) {
                    LiteText(
                        text = "$fileCountLabel • $totalFormattedSize",
                        style = LiteTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                        maxLines = 1
                    )
                }
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceVariant)
                .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PulseAnimation(
                modifier = Modifier.size(68.dp),
                pulseColor = colors.primary,
                avatarDrawableRes = UserAvatarCatalog.getDrawableRes(userAvatarIndex),
                avatarSize = 48.dp,
                isActive = isScanning
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                LiteText(
                    text = if (isScanning) "Searching device..." else "Search paused",
                    style = LiteTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                LiteText(
                    text = "${peers.size} nearby found",
                    style = LiteTheme.typography.labelSmall,
                    color = colors.primary
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiteText(
                text = "NEARBY USERS",
                style = LiteTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            LiteText(
                text = "${peers.size} FOUND",
                style = LiteTheme.typography.labelSmall,
                color = colors.primary
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (peers.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant)
                            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                            .padding(vertical = 20.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiteText(
                            text = if (isScanning) "Searching device..." else "No users found yet",
                            style = LiteTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(peers) { index, device ->
                    val resolvedUserName = peerUserNames[device.deviceAddress]
                        ?.takeIf { it.isNotBlank() }
                        ?: "Nearby User"
                    val resolvedAvatarIndex = peerAvatars[device.deviceAddress]
                    DeviceItemCard(
                        displayName = resolvedUserName,
                        avatarIndex = resolvedAvatarIndex,
                        isConnecting = connectingDeviceAddress == device.deviceAddress,
                        testTag = "connect_device_button_$index",
                        onConnectClick = { onDeviceClick(device) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceItemCard(
    displayName: String,
    avatarIndex: Int?,
    isConnecting: Boolean,
    testTag: String,
    onConnectClick: () -> Unit
) {
    val colors = LiteTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant)
            .border(
                1.dp,
                if (isConnecting) colors.primary else colors.outline,
                RoundedCornerShape(12.dp)
            )
            .clickable(enabled = !isConnecting) { onConnectClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer)
                    .border(1.dp, colors.primary.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (avatarIndex != null) {
                    Image(
                        painter = painterResource(id = UserAvatarCatalog.getDrawableRes(avatarIndex)),
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LiteIcon(
                        imageVector = AppIcons.Person,
                        contentDescription = displayName,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                LiteText(
                    text = displayName,
                    style = LiteTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LiteText(
                    text = "Tap to send",
                    style = LiteTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isConnecting) colors.surface else colors.primary)
                .border(1.dp, colors.primary, RoundedCornerShape(10.dp))
                .clickable(enabled = !isConnecting) { onConnectClick() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isConnecting) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiteSpinner(
                        color = colors.primary,
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    LiteText(
                        text = "WAIT",
                        style = LiteTheme.typography.labelSmall,
                        color = colors.primary
                    )
                }
            } else {
                LiteText(
                    text = "SEND",
                    style = LiteTheme.typography.labelLarge,
                    fontSize = 12.sp,
                    color = colors.onPrimary
                )
            }
        }
    }
}
