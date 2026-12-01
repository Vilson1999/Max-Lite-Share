package com.example.lite.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
    onDone: () -> Unit
) {
    val colors = LiteTheme.colors
    val primaryAccent = if (direction == TransferDirection.SEND) colors.primary else colors.secondary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("transfer_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppTopBar(
            title = when {
                isComplete -> "Transfer Complete"
                direction == TransferDirection.SEND -> "Sending Files"
                else -> "Receiving Files"
            },
            subtitle = "${files.count { it.status == TransferStatus.COMPLETED }} / ${files.size} COMPLETED",
            onBackClick = if (isComplete) onDone else onCancelAll
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceVariant)
                .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiteText(
                    text = if (isComplete) "FINISHED" else if (direction == TransferDirection.SEND) "SENDING" else "RECEIVING",
                    style = LiteTheme.typography.labelSmall,
                    color = if (isComplete) colors.tertiary else primaryAccent,
                    fontWeight = FontWeight.Bold
                )
                LiteText(
                    text = "${(stats.overallProgress * 100).toInt()}%",
                    style = LiteTheme.typography.titleLarge,
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LiteProgressBar(
                progress = stats.overallProgress,
                color = if (isComplete) colors.tertiary else primaryAccent,
                trackColor = colors.outline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .testTag("overall_progress_bar")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "LEFT",
                    value = if (isComplete) "00:00" else stats.formattedRemainingTime,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "SIZE",
                    value = stats.formattedSizeProgress,
                    modifier = Modifier.weight(1.35f)
                )
                MetricTile(
                    label = "SPEED",
                    value = if (isComplete) "0 B/s" else stats.formattedSpeed,
                    modifier = Modifier.weight(1f)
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
                text = "QUEUE (${files.size})",
                style = LiteTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(files, key = { it.id }) { file ->
                TransferFileItem(
                    file = file,
                    primaryColor = primaryAccent,
                    onCancelClick = { onCancelFile(file.id) }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (isComplete) {
                LiteButton(
                    onClick = onDone,
                    containerColor = colors.tertiary,
                    contentColor = colors.onTertiary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("done_button")
                ) {
                    LiteText(
                        text = "DONE",
                        style = LiteTheme.typography.labelLarge,
                        letterSpacing = 0.8.sp,
                        color = colors.onTertiary
                    )
                }
            } else {
                LiteButton(
                    onClick = onCancelAll,
                    containerColor = colors.surfaceVariant,
                    contentColor = colors.error,
                    borderColor = colors.error.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("cancel_all_button")
                ) {
                    LiteIcon(
                        imageVector = AppIcons.Close,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    LiteText(
                        text = "CANCEL ALL",
                        style = LiteTheme.typography.labelLarge,
                        letterSpacing = 0.8.sp,
                        color = colors.error
                    )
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
            .clip(RoundedCornerShape(10.dp))
            .background(colors.background)
            .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LiteText(
            text = value,
            style = LiteTheme.typography.labelMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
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
private fun TransferFileItem(
    file: FileItem,
    primaryColor: Color,
    onCancelClick: () -> Unit
) {
    val colors = LiteTheme.colors
    val fileIcon = getFileIcon(file.mimeType, file.name)
    val accentColor = when (file.status) {
        TransferStatus.COMPLETED -> colors.tertiary
        TransferStatus.CANCELLED, TransferStatus.FAILED -> colors.error
        else -> primaryColor
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("file_item_${file.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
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
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                LiteText(
                    text = file.name,
                    style = LiteTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (file.relativeFolder.isNotBlank()) {
                    LiteText(
                        text = file.relativeFolder,
                        style = LiteTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LiteText(
                        text = when (file.status) {
                            TransferStatus.COMPLETED -> "${file.formattedSize} • DONE"
                            TransferStatus.CANCELLED -> "CANCELLED"
                            TransferStatus.FAILED -> "FAILED"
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
            }
        }

        if (file.status == TransferStatus.TRANSFERRING) {
            Spacer(modifier = Modifier.height(8.dp))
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
