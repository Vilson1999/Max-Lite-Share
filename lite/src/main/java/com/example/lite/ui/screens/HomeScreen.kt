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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceVariant)
                    .border(1.dp, colors.outline, CircleShape)
                    .clickable(role = Role.Button, onClick = onProfileClick)
                    .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                    .testTag("user_name_chip"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = avatarRes),
                    contentDescription = "User photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .border(1.dp, colors.primary, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                LiteText(
                    text = userName,
                    style = LiteTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 170.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceVariant)
                    .border(1.dp, colors.outline, CircleShape)
                    .clickable(enabled = !isSharingApp, role = Role.Button, onClick = onShareAppClick)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("share_app_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isSharingApp) {
                    LiteSpinner(
                        color = colors.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    LiteIcon(
                        imageVector = AppIcons.Share,
                        contentDescription = "Share App APK",
                        tint = colors.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                LiteText(
                    text = "Share",
                    style = LiteTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    color = colors.onSurface,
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
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LiteText(
                    text = stringResource(R.string.app_name),
                    style = LiteTheme.typography.headlineMedium,
                    color = colors.onBackground
                )
                LiteText(
                    text = "Offline Wi-Fi Direct transfer",
                    style = LiteTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                MinimalActionTile(
                    title = "SEND",
                    subtitle = "Pick files to share nearby",
                    icon = AppIcons.Send,
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    iconBgColor = colors.onPrimary.copy(alpha = 0.16f),
                    borderColor = colors.primary,
                    testTag = "send_button",
                    onClick = onSendClick
                )

                MinimalActionTile(
                    title = "RECEIVE",
                    subtitle = "Wait for incoming files",
                    icon = AppIcons.FileDownload,
                    containerColor = colors.surfaceVariant,
                    contentColor = colors.onSurface,
                    iconBgColor = colors.secondaryContainer,
                    iconTint = colors.secondary,
                    borderColor = colors.outline,
                    testTag = "receive_button",
                    onClick = onReceiveClick
                )
            }
        }

        LiteText(
            text = stringResource(R.string.developer_name),
            style = LiteTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 6.dp)
                .testTag("home_developer_name_text")
        )
    }
}

@Composable
private fun MinimalActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    iconBgColor: Color,
    iconTint: Color = contentColor,
    borderColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .clip(shape)
            .background(containerColor)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            LiteIcon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            LiteText(
                text = title,
                style = LiteTheme.typography.titleLarge,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = contentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            LiteText(
                text = subtitle,
                style = LiteTheme.typography.bodyMedium,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LiteIcon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}
