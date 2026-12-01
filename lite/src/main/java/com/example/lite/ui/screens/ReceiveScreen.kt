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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.ui.components.AppIcons
import com.example.lite.ui.components.AppTopBar
import com.example.lite.ui.components.LiteIcon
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("receive_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppTopBar(
            title = "Receive Files",
            subtitle = "Wi-Fi Direct",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant)
                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        LiteIcon(
                            imageVector = AppIcons.FileDownload,
                            contentDescription = null,
                            tint = colors.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        LiteText(
                            text = "VISIBLE AS",
                            style = LiteTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        LiteText(
                            text = userName.ifBlank { "Max Lite User" },
                            style = LiteTheme.typography.titleMedium,
                            color = colors.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.tertiary.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    LiteText(
                        text = "ACTIVE",
                        style = LiteTheme.typography.labelSmall,
                        color = colors.tertiary
                    )
                }
            }

            Column(
                modifier = Modifier.padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PulseAnimation(
                    modifier = Modifier.size(148.dp),
                    pulseColor = colors.secondary,
                    avatarDrawableRes = UserAvatarCatalog.getDrawableRes(userAvatarIndex),
                    avatarSize = 96.dp,
                    isActive = true
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.secondary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    LiteText(
                        text = "READY TO RECEIVE",
                        style = LiteTheme.typography.labelLarge,
                        color = colors.secondary,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant)
                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiteText(
                    text = "Save location: $receiveLocationLabel",
                    style = LiteTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
