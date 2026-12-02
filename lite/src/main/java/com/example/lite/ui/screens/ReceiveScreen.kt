package com.example.lite.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.ui.components.AppTopBar
import com.example.lite.ui.components.LiteText
import com.example.lite.ui.components.PulseAnimation
import com.example.lite.ui.components.UserAvatarCatalog
import com.example.lite.ui.theme.LiteTheme

@Composable
fun ReceiveScreen(
    userName: String,
    userAvatarIndex: Int = UserAvatarCatalog.DEFAULT_AVATAR_INDEX,
    receiveLocationLabel: String = "Downloads/Max Lite",
    onBackClick: () -> Unit
) {
    val colors = LiteTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("receive_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = "Receive Files",
                subtitle = "Wi-Fi Direct Beacon",
                onBackClick = onBackClick
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.secondary.copy(alpha = 0.16f))
                            .border(1.dp, colors.secondary.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                            .testTag("receive_device_name_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.tertiary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        LiteText(
                            text = userName.ifBlank { "Max Lite User" },
                            style = LiteTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(292.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceVariant.copy(alpha = 0.35f))
                        .border(1.dp, colors.secondary.copy(alpha = 0.25f), CircleShape)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PulseAnimation(
                        modifier = Modifier.fillMaxSize(),
                        pulseColor = colors.secondary,
                        avatarDrawableRes = UserAvatarCatalog.getDrawableRes(userAvatarIndex),
                        avatarSize = 124.dp,
                        isActive = true
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceVariant)
                        .border(1.dp, colors.secondary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(colors.secondary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        LiteText(
                            text = "READY TO RECEIVE",
                            style = LiteTheme.typography.labelLarge,
                            color = colors.secondary,
                            letterSpacing = 1.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LiteText(
                        text = "Incoming files save to $receiveLocationLabel",
                        style = LiteTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
