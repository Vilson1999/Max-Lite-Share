package com.example.lite.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.R
import com.example.lite.ui.components.AppIcons
import com.example.lite.ui.components.LiteIcon
import com.example.lite.ui.components.LiteSpinner
import com.example.lite.ui.components.LiteText
import com.example.lite.ui.components.UserAvatarCatalog
import com.example.lite.ui.theme.DeepCyan
import com.example.lite.ui.theme.DeepViolet
import com.example.lite.ui.theme.ElectricBlue
import com.example.lite.ui.theme.LiteTheme

@Composable
fun HomeScreen(
    userName: String,
    userAvatarIndex: Int,
    isSharingApp: Boolean = false,
    onProfileClick: () -> Unit,
    onShareAppClick: () -> Unit = {},
    onSendClick: () -> Unit,
    onReceiveClick: () -> Unit
) {
    val colors = LiteTheme.colors
    val avatarRes = UserAvatarCatalog.getDrawableRes(userAvatarIndex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.surfaceVariant)
                        .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                        .clickable { onProfileClick() }
                        .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("user_name_chip")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = avatarRes),
                            contentDescription = "User photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, colors.primary, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        LiteText(
                            text = userName,
                            style = LiteTheme.typography.titleMedium,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 180.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer)
                        .border(1.dp, colors.primary.copy(alpha = 0.5f), CircleShape)
                        .clickable(enabled = !isSharingApp) { onShareAppClick() }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("share_app_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    val shareTint = colors.primary
                    if (isSharingApp) {
                        LiteSpinner(
                            color = shareTint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        LiteIcon(
                            imageVector = AppIcons.Share,
                            contentDescription = "Share App APK",
                            tint = shareTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    LiteText(
                        text = "Share App",
                        style = LiteTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = shareTint,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterVertically)
                ) {
                    ClassicCircleActionButton(
                        label = "SEND",
                        icon = AppIcons.Send,
                        gradientColors = listOf(Color(0xFF00B4D8), ElectricBlue, DeepCyan),
                        ringColor = colors.primary,
                        testTag = "send_button",
                        onClick = onSendClick
                    )

                    ClassicCircleActionButton(
                        label = "RECEIVE",
                        icon = AppIcons.FileDownload,
                        gradientColors = listOf(colors.secondary, DeepViolet),
                        ringColor = colors.secondary,
                        testTag = "receive_button",
                        onClick = onReceiveClick
                    )
                }
            }

            LiteText(
                text = stringResource(R.string.developer_name),
                style = LiteTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag("home_developer_name_text")
            )
        }
    }
}

@Composable
private fun ClassicCircleActionButton(
    label: String,
    icon: ImageVector,
    gradientColors: List<Color>,
    ringColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(196.dp)
            .clip(CircleShape)
            .background(ringColor.copy(alpha = 0.08f))
            .border(
                width = 1.dp,
                color = ringColor.copy(alpha = 0.32f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(172.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(colors = gradientColors))
                .border(
                    width = 2.dp,
                    color = Color.White.copy(alpha = 0.35f),
                    shape = CircleShape
                )
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                LiteIcon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(58.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                LiteText(
                    text = label,
                    style = LiteTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp,
                    color = Color.White
                )
            }
        }
    }
}
