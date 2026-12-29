package com.example.lite.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.model.FileItem
import com.example.lite.model.TransferDirection
import com.example.lite.model.TransferStats
import com.example.lite.model.TransferStatus
import com.example.lite.ui.components.AppIcons
import com.example.lite.ui.components.AppTopBar
import com.example.lite.ui.components.LiteButton
import com.example.lite.ui.components.LiteIcon
import com.example.lite.ui.components.LiteOutlinedButton
import com.example.lite.ui.components.LiteProgressBar
import com.example.lite.ui.components.LiteText
import com.example.lite.ui.components.getFileIcon
import com.example.lite.ui.theme.LiteTheme

@Composable
fun TransferScreen(
    files: List<FileItem>,
    stats: TransferStats,
    direction: TransferDirection,
    isActive: Boolean,
    isComplete: Boolean,
    onCancelFile: (String) -> Unit,
    onCancelAll: () -> Unit,
    onDone: () -> Unit,
    onOpenFile: (FileItem) -> Unit = {},
    onRetryFailed: () -> Unit = {}
) {
    val colors = LiteTheme.colors
    val primaryAccent = if (direction == TransferDirection.SEND) colors.primary else colors.secondary
    val hasRetryableFiles = isComplete &&
        direction == TransferDirection.SEND &&
        files.any {
            (it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED) &&
                !it.uriString.isNullOrBlank()
        }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("transfer_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = if (isComplete) {
                    "Transfer Complete"
                } else if (direction == TransferDirection.SEND) {
                    "Sending Files"
                } else {
                    "Receiving Files"
                },
                subtitle = "${files.count { it.status == TransferStatus.COMPLETED }} / ${files.size} COMPLETED",
                onBackClick = if (isComplete) onDone else onCancelAll,
                actions = if (!isComplete) {
                    {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceVariant)
                                .border(1.dp, colors.error.copy(alpha = 0.55f), CircleShape)
                                .clickable { onCancelAll() }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("cancel_all_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            LiteIcon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Cancel all",
                                tint = colors.error,
                                modifier = Modifier.size(16.dp)
                            )
                            LiteText(
                                text = "Cancel all",
                                style = LiteTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.error,
                                maxLines = 1
                            )
                        }
                    }
                } else null
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceVariant)
                    .border(1.dp, colors.outline, RoundedCornerShape(18.dp))
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                (if (isComplete) colors.tertiary else primaryAccent).copy(alpha = 0.16f)
                            )
                            .border(
                                1.dp,
                                (if (isComplete) colors.tertiary else primaryAccent).copy(alpha = 0.45f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        LiteText(
                            text = if (isComplete) "FINISHED" else if (direction == TransferDirection.SEND) "SENDING" else "RECEIVING",
                            style = LiteTheme.typography.labelSmall,
                            color = if (isComplete) colors.tertiary else primaryAccent
                        )
                    }

                    LiteText(
                        text = "${(stats.overallProgress * 100).toInt()}%",
                        style = LiteTheme.typography.headlineMedium,
                        color = colors.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LiteProgressBar(
                    progress = stats.overallProgress,
                    color = if (isComplete) colors.tertiary else primaryAccent,
                    trackColor = colors.outline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .testTag("overall_progress_bar")
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = if (isComplete) "DURATION" else "TIME LEFT",
                        value = if (isComplete) stats.formattedElapsedTime else stats.formattedRemainingTime,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("transfer_time_tile")
                    )
                    SizeMetricTile(
                        transferred = stats.formattedTransferred,
                        total = stats.formattedTotal,
                        modifier = Modifier
                            .weight(1.35f)
                            .fillMaxHeight()
                            .testTag("transfer_size_tile")
                    )
                    MetricTile(
                        label = "SPEED",
                        value = if (isComplete) "0 B/s" else stats.formattedSpeed,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }

            if (isActive && !isComplete) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primaryContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiteIcon(
                        imageVector = AppIcons.Info,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    LiteText(
                        text = "Keep the app open on battery-saving phones for uninterrupted transfers.",
                        style = LiteTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiteText(
                    text = "QUEUE (${files.size})",
                    style = LiteTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = if (isComplete) 12.dp else 20.dp)
            ) {
                items(files, key = { it.id }) { file ->
                    TransferFileItem(
                        file = file,
                        primaryColor = primaryAccent,
                        onCancelClick = { onCancelFile(file.id) },
                        onOpenClick = { onOpenFile(file) }
                    )
                }
            }

            if (isComplete) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hasRetryableFiles) {
                        LiteOutlinedButton(
                            onClick = onRetryFailed,
                            cornerRadius = 14.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("retry_failed_button")
                        ) {
                            LiteIcon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            LiteText(
                                text = "RETRY FAILED",
                                style = LiteTheme.typography.labelLarge,
                                color = colors.primary,
                                maxLines = 1
                            )
                        }
                    }

                    LiteButton(
                        onClick = onDone,
                        containerColor = colors.tertiary,
                        contentColor = colors.onTertiary,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("done_button")
                    ) {
                        LiteText(
                            text = "DONE",
                            style = LiteTheme.typography.labelLarge,
                            letterSpacing = 1.sp,
                            color = colors.onTertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LiteTheme.colors

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background.copy(alpha = 0.6f))
            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LiteText(
            text = value,
            style = LiteTheme.typography.labelMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(3.dp))
        LiteText(
            text = label,
            style = LiteTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SizeMetricTile(
    transferred: String,
    total: String,
    modifier: Modifier = Modifier
) {
    val colors = LiteTheme.colors

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background.copy(alpha = 0.6f))
            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LiteText(
            text = transferred,
            style = LiteTheme.typography.labelMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(3.dp))
        LiteText(
            text = total,
            style = LiteTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TransferFileItem(
    file: FileItem,
    primaryColor: Color,
    onCancelClick: () -> Unit,
    onOpenClick: () -> Unit
) {
    val colors = LiteTheme.colors
    val fileIcon = getFileIcon(file.mimeType, file.name)
    val accentColor = when (file.status) {
        TransferStatus.COMPLETED -> colors.tertiary
        TransferStatus.CANCELLED, TransferStatus.FAILED -> colors.error
        else -> primaryColor
    }
    val canOpen = file.status == TransferStatus.COMPLETED && !file.openableUriString.isNullOrBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
            .then(
                if (canOpen) {
                    Modifier.clickable(onClick = onOpenClick)
                } else {
                    Modifier
                }
            )
            .padding(14.dp)
            .testTag("file_item_${file.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f))
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                LiteIcon(
                    imageVector = when (file.status) {
                        TransferStatus.COMPLETED -> AppIcons.Check
                        TransferStatus.CANCELLED -> AppIcons.Cancel
                        else -> fileIcon
                    },
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                LiteText(
                    text = file.name,
                    style = LiteTheme.typography.titleMedium,
                    fontSize = 14.sp,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (file.relativeFolder.isNotBlank()) {
                    LiteText(
                        text = file.relativeFolder,
                        style = LiteTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LiteText(
                        text = when (file.status) {
                            TransferStatus.COMPLETED -> "${file.formattedSize} • DONE"
                            TransferStatus.CANCELLED -> "CANCELLED"
                            TransferStatus.FAILED -> file.errorNote ?: "FAILED"
                            TransferStatus.TRANSFERRING -> "${file.formattedTransferred} / ${file.formattedSize}"
                            TransferStatus.PENDING -> "${file.formattedSize} • QUEUED"
                        },
                        style = LiteTheme.typography.labelSmall,
                        color = if (file.status == TransferStatus.PENDING) colors.onSurfaceVariant else accentColor
                    )

                    if (file.status == TransferStatus.TRANSFERRING) {
                        LiteText(
                            text = "${(file.progress * 100).toInt()}%",
                            style = LiteTheme.typography.labelSmall,
                            color = primaryColor
                        )
                    }
                }
            }

            if (file.status == TransferStatus.TRANSFERRING || file.status == TransferStatus.PENDING) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.outline.copy(alpha = 0.35f))
                        .clickable { onCancelClick() }
                        .testTag("cancel_file_button_${file.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    LiteIcon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Cancel File",
                        tint = colors.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else if (canOpen) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.tertiary.copy(alpha = 0.14f))
                        .clickable(onClick = onOpenClick)
                        .testTag("open_file_button_${file.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    LiteIcon(
                        imageVector = AppIcons.OpenInNew,
                        contentDescription = "Open ${file.name}",
                        tint = colors.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (file.status == TransferStatus.TRANSFERRING) {
            Spacer(modifier = Modifier.height(10.dp))
            LiteProgressBar(
                progress = file.progress,
                color = primaryColor,
                trackColor = colors.outline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
        }
    }
}
