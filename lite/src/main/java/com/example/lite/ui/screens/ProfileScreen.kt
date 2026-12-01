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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.R
import com.example.lite.model.AppThemeMode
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
    initialAvatarIndex: Int,
    isFirstLaunch: Boolean,
    themeMode: AppThemeMode = AppThemeMode.DEFAULT,
    receiveLocationLabel: String = "Downloads/Max Lite",
    hasCustomReceiveLocation: Boolean = false,
    onThemeModeSelect: (AppThemeMode) -> Unit = {},
    onReceiveLocationSelected: (Uri?) -> Unit = {},
    onExternalModalLaunch: () -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    onSaveProfile: (name: String, avatarIndex: Int) -> Unit
) {
    val context = LocalContext.current
    val colors = LiteTheme.colors

    val appVersionLabel = remember(context) {
        try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            "Version ${info.versionName ?: "1.0"}"
        } catch (_: Exception) {
            "Version 1.0"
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("profile_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppTopBar(
            title = if (isFirstLaunch) "Setup" else "Me",
            subtitle = if (isFirstLaunch) "Device & storage" else "Settings",
            onBackClick = if (isFirstLaunch) null else onBackClick
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = defaultAvatar.drawableRes),
                contentDescription = defaultAvatar.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .border(2.dp, colors.primary, CircleShape)
            )

            Spacer(modifier = Modifier.height(14.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                LiteText(
                    text = "DEVICE",
                    style = LiteTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant)
                        .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("profile_name_input"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    LiteText(
                        text = initialName,
                        style = LiteTheme.typography.titleMedium,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiteText(
                    text = "SETTINGS",
                    style = LiteTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )

                if (!isFirstLaunch) {
                    SettingCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LiteIcon(
                                imageVector = AppIcons.Palette,
                                contentDescription = "Theme",
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            LiteText(
                                text = "Theme",
                                style = LiteTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                val isSelected = mode == themeMode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isSelected) colors.primaryContainer else Color.Transparent
                                        )
                                        .clickable(
                                            role = Role.RadioButton,
                                            onClickLabel = "Select ${mode.label} theme"
                                        ) {
                                            onThemeModeSelect(mode)
                                        }
                                        .semantics {
                                            selected = isSelected
                                        }
                                        .testTag("theme_option_${mode.key}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LiteText(
                                        text = mode.label,
                                        style = LiteTheme.typography.labelLarge,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            colors.onPrimaryContainer
                                        } else {
                                            colors.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                SettingCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiteIcon(
                            imageVector = AppIcons.FolderOpen,
                            contentDescription = "Storage Location",
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        LiteText(
                            text = "Storage Location",
                            style = LiteTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface
                        )
                    }

                    LiteText(
                        text = receiveLocationLabel,
                        style = LiteTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("storage_location_label")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiteButton(
                            onClick = {
                                onExternalModalLaunch()
                                storageTreeLauncher.launch(null)
                            },
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            cornerRadius = 10.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("choose_storage_location_button")
                        ) {
                            LiteText(
                                text = if (hasCustomReceiveLocation) "Change Location" else "Choose Location",
                                style = LiteTheme.typography.labelLarge,
                                fontSize = 13.sp,
                                color = colors.onPrimaryContainer
                            )
                        }

                        if (hasCustomReceiveLocation) {
                            LiteOutlinedButton(
                                onClick = { onReceiveLocationSelected(null) },
                                cornerRadius = 10.dp,
                                modifier = Modifier.testTag("reset_storage_location_button")
                            ) {
                                LiteText(
                                    text = "Default",
                                    style = LiteTheme.typography.labelLarge,
                                    fontSize = 13.sp,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (!isFirstLaunch) {
                Spacer(modifier = Modifier.height(16.dp))

                LiteButton(
                    onClick = {
                        onSaveProfile(initialName, UserAvatarCatalog.DEFAULT_AVATAR_INDEX)
                    },
                    enabled = initialName.isNotBlank(),
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("profile_save_button")
                ) {
                    LiteText(
                        text = "SAVE",
                        style = LiteTheme.typography.labelLarge,
                        letterSpacing = 0.8.sp,
                        color = if (initialName.isNotBlank()) colors.onPrimary else colors.outlineVariant
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant)
                        .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("me_app_info_footer"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassBrandIcon(
                        badgeLabel = "LITE",
                        size = 40.dp,
                        description = stringResource(R.string.app_name)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        LiteText(
                            text = stringResource(R.string.app_name),
                            style = LiteTheme.typography.titleSmall,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("me_app_name")
                        )
                        LiteText(
                            text = appVersionLabel,
                            style = LiteTheme.typography.labelSmall,
                            color = colors.primary,
                            modifier = Modifier.testTag("me_app_version")
                        )
                        LiteText(
                            text = stringResource(R.string.developer_credit),
                            style = LiteTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.testTag("developer_name_text")
                        )
                    }
                }
            }
        }

        if (isFirstLaunch) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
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
                        .height(50.dp)
                        .testTag("profile_save_button")
                ) {
                    LiteText(
                        text = "CONTINUE",
                        style = LiteTheme.typography.labelLarge,
                        letterSpacing = 0.8.sp,
                        color = if (initialName.isNotBlank()) colors.onPrimary else colors.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingCard(
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LiteTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}
