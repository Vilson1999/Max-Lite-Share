package com.example.lite.ui.screens

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.R
import com.example.lite.ui.components.AppIcons
import com.example.lite.ui.components.AppTopBar
import com.example.lite.ui.components.GlassBrandIcon
import com.example.lite.ui.components.LiteButton
import com.example.lite.ui.components.LiteIcon
import com.example.lite.ui.components.LiteOutlinedButton
import com.example.lite.ui.components.LiteText
import com.example.lite.ui.components.UserAvatarCatalog
import com.example.lite.ui.theme.LiteTheme

@Composable
fun ProfileScreen(
    initialName: String,
    isFirstLaunch: Boolean,
    receiveLocationLabel: String = "Downloads/Max Lite",
    hasCustomReceiveLocation: Boolean = false,
    autoAcceptTransfers: Boolean = false,
    onAutoAcceptTransfersChange: (Boolean) -> Unit = {},
    onReceiveLocationSelected: (Uri?) -> Unit = {},
    onExternalModalLaunch: () -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    onSaveProfile: (name: String, avatarIndex: Int) -> Unit
) {
    val context = LocalContext.current
    val colors = LiteTheme.colors

    var storageExpanded by rememberSaveable { mutableStateOf(isFirstLaunch) }
    var securityExpanded by rememberSaveable { mutableStateOf(false) }
    var aboutExpanded by rememberSaveable { mutableStateOf(false) }

    val appVersionLabel = remember(context) {
        try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() }?.let { "Version $it" } ?: "Installed"
        } catch (_: Exception) {
            "Installed"
        }
    }

    val storageTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onReceiveLocationSelected(uri)
        }
    }

    val defaultAvatar = UserAvatarCatalog.defaultAvatar

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("profile_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppTopBar(
                title = if (isFirstLaunch) "Create Profile" else "Me",
                subtitle = if (isFirstLaunch) {
                    "Device profile & storage"
                } else {
                    "Profile & settings"
                },
                onBackClick = if (isFirstLaunch) null else onBackClick
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(106.dp)
                        .clip(CircleShape)
                        .border(
                            width = 3.dp,
                            brush = Brush.linearGradient(listOf(colors.primary, colors.secondary)),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = defaultAvatar.drawableRes),
                        contentDescription = defaultAvatar.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Column(modifier = Modifier.fillMaxWidth()) {
                    LiteText(
                        text = "DEVICE NAME",
                        style = LiteTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceVariant)
                            .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("profile_name_input"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.tertiary)
                        )
                        LiteText(
                            text = initialName,
                            style = LiteTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        LiteText(
                            text = "THIS DEVICE",
                            style = LiteTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LiteText(
                        text = "SETTINGS",
                        style = LiteTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )

                    SettingsFolderCard(
                        title = "Storage",
                        subtitle = receiveLocationLabel,
                        icon = AppIcons.FolderOpen,
                        expanded = storageExpanded,
                        testTag = "settings_folder_storage",
                        onToggle = { storageExpanded = !storageExpanded }
                    ) {
                        LiteText(
                            text = "Received files save to",
                            style = LiteTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        LiteText(
                            text = receiveLocationLabel,
                            style = LiteTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("storage_location_label")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiteButton(
                                onClick = {
                                    onExternalModalLaunch()
                                    storageTreeLauncher.launch(null)
                                },
                                containerColor = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                                cornerRadius = 12.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("choose_storage_location_button")
                            ) {
                                LiteText(
                                    text = if (hasCustomReceiveLocation) "Change Location" else "Choose Location",
                                    style = LiteTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onPrimaryContainer
                                )
                            }

                            if (hasCustomReceiveLocation) {
                                LiteOutlinedButton(
                                    onClick = { onReceiveLocationSelected(null) },
                                    cornerRadius = 12.dp,
                                    modifier = Modifier.testTag("reset_storage_location_button")
                                ) {
                                    LiteText(
                                        text = "Default",
                                        style = LiteTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (!isFirstLaunch) {
                        SettingsFolderCard(
                            title = "Transfer & Security",
                            subtitle = if (autoAcceptTransfers) "Auto-accept enabled" else "Ask before receiving",
                            icon = AppIcons.Shield,
                            expanded = securityExpanded,
                            testTag = "settings_folder_security",
                            onToggle = { securityExpanded = !securityExpanded }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onAutoAcceptTransfersChange(!autoAcceptTransfers) }
                                    .padding(vertical = 4.dp)
                                    .testTag("auto_accept_switch"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                ) {
                                    LiteText(
                                        text = "Auto-accept incoming files",
                                        style = LiteTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface
                                    )
                                    LiteText(
                                        text = if (autoAcceptTransfers) {
                                            "Transfers start automatically"
                                        } else {
                                            "Ask sender, count & size first"
                                        },
                                        style = LiteTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(48.dp)
                                        .height(28.dp)
                                        .clip(CircleShape)
                                        .background(if (autoAcceptTransfers) colors.primary else colors.outline),
                                    contentAlignment = if (autoAcceptTransfers) Alignment.CenterEnd else Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(3.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (autoAcceptTransfers) colors.onPrimary else colors.onSurfaceVariant)
                                    )
                                }
                            }
                            LiteText(
                                text = "Every file is verified with a CRC32 checksum before finishing. Offline only.",
                                style = LiteTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }

                        SettingsFolderCard(
                            title = "About",
                            subtitle = appVersionLabel,
                            icon = AppIcons.Info,
                            expanded = aboutExpanded,
                            testTag = "settings_folder_about",
                            onToggle = { aboutExpanded = !aboutExpanded }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("me_app_info_footer"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                GlassBrandIcon(
                                    badgeLabel = "LITE",
                                    size = 48.dp,
                                    description = stringResource(R.string.app_name)
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    LiteText(
                                        text = stringResource(R.string.app_name),
                                        style = LiteTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("me_app_name")
                                    )
                                    LiteText(
                                        text = stringResource(R.string.developer_name),
                                        style = LiteTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.testTag("developer_name_text")
                                    )
                                    LiteText(
                                        text = appVersionLabel,
                                        style = LiteTheme.typography.labelSmall,
                                        color = colors.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("me_app_version")
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            if (isFirstLaunch) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    LiteButton(
                        onClick = {
                            onSaveProfile(initialName, UserAvatarCatalog.DEFAULT_AVATAR_INDEX)
                        },
                        enabled = initialName.isNotBlank(),
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("profile_save_button")
                    ) {
                        LiteText(
                            text = "CONTINUE",
                            style = LiteTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = if (initialName.isNotBlank()) colors.onPrimary else colors.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsFolderCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    expanded: Boolean,
    testTag: String,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LiteTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, shape)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                LiteIcon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                LiteText(
                    text = title,
                    style = LiteTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LiteText(
                    text = subtitle,
                    style = LiteTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            LiteIcon(
                imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}
