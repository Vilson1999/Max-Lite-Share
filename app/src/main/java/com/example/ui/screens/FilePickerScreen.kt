package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.example.model.FileItem
import com.example.model.formatBytes
import com.example.model.formatSeconds
import com.example.picker.BrowserEntry
import com.example.picker.DeviceBrowser
import com.example.picker.PickerAppItem
import com.example.picker.PickerCategory
import com.example.picker.PickerMediaItem
import com.example.picker.PickerThumbnailCache
import com.example.picker.toFileItem
import kotlinx.coroutines.launch
import com.example.ui.components.AppIcons
import com.example.ui.components.AppTopBar
import com.example.ui.components.atmosphericGlow
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DeepAmber
import com.example.ui.theme.DeepCyan
import com.example.ui.theme.DeepViolet
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.RoseLight
import com.example.ui.theme.RoseRed

fun getMediaScanPermissions(): Array<String> {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private enum class PickerSortOrder(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size");

    fun next(): PickerSortOrder = entries[(ordinal + 1) % entries.size]
}

@Composable
fun FilePickerScreen(
    images: List<PickerMediaItem>,
    videos: List<PickerMediaItem>,
    music: List<PickerMediaItem>,
    files: List<PickerMediaItem> = emptyList(),
    installedApps: List<PickerAppItem>,
    apkFiles: List<PickerAppItem>,
    isScanningMedia: Boolean,
    isScanningApps: Boolean,
    hasMediaPermission: Boolean,
    showHiddenFolders: Boolean = false,
    onEnsureLoaded: () -> Unit,
    onMediaPermissionResult: () -> Unit,
    onBackClick: () -> Unit,
    onSystemBrowseClick: () -> Unit,
    onExternalPermissionLaunch: () -> Unit,
    onConfirmSelection: (List<FileItem>) -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val categories = PickerCategory.entries
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { categories.size })
    val tabRowState = rememberLazyListState()
    var isPreparingSend by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(PickerSortOrder.NEWEST) }

    LaunchedEffect(pagerState.targetPage) {
        tabRowState.animateScrollToItem(pagerState.targetPage)
    }

    val selectedMedia = remember { mutableStateMapOf<String, PickerMediaItem>() }
    val selectedApps = remember { mutableStateMapOf<String, PickerAppItem>() }
    val selectedBrowserEntries = remember { mutableStateMapOf<String, BrowserEntry>() }

    val filteredImages by remember(images, searchQuery, sortOrder) {
        derivedStateOf { filterAndSortMedia(images, searchQuery, sortOrder) }
    }
    val filteredVideos by remember(videos, searchQuery, sortOrder) {
        derivedStateOf { filterAndSortMedia(videos, searchQuery, sortOrder) }
    }
    val filteredMusic by remember(music, searchQuery, sortOrder) {
        derivedStateOf { filterAndSortMedia(music, searchQuery, sortOrder) }
    }
    val filteredInstalledApps by remember(installedApps, searchQuery, sortOrder) {
        derivedStateOf { filterAndSortApps(installedApps, searchQuery, sortOrder) }
    }
    val filteredApkFiles by remember(apkFiles, searchQuery, sortOrder) {
        derivedStateOf { filterAndSortApps(apkFiles, searchQuery, sortOrder) }
    }

    // Ensure preload is active when entering the picker (all permission prompts are shown as popups)
    LaunchedEffect(Unit) {
        onEnsureLoaded()
    }

    val selectedFoldersCount = selectedBrowserEntries.values.count { it.isDirectory }
    val totalSelectedCount = selectedMedia.size + selectedApps.size + selectedBrowserEntries.size
    val totalSelectedBytes = selectedMedia.values.sumOf { it.sizeBytes } +
        selectedApps.values.sumOf { it.sizeBytes } +
        selectedBrowserEntries.values.filter { !it.isDirectory }.sumOf { it.sizeBytes }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .atmosphericGlow(colors.primary, colors.secondary)
            .testTag("file_picker_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = "Select Files",
                onBackClick = onBackClick,
                actions = {
                    // System file browser button in top-right corner
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.primaryContainer)
                            .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .clickable { onSystemBrowseClick() }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("browse_files_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.FolderOpen,
                            contentDescription = "Browse system files",
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Browse",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary
                        )
                    }
                }
            )

            // 5-Category Pill Icon Menu (Image, Video, Music, Apps, Files)
            LazyRow(
                state = tabRowState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(categories) { index, category ->
                    val isSelected = pagerState.targetPage == index
                    val count = when (category) {
                        PickerCategory.IMAGE -> images.size
                        PickerCategory.VIDEO -> videos.size
                        PickerCategory.MUSIC -> music.size
                        PickerCategory.FILES -> files.size
                        PickerCategory.APPS -> installedApps.size + apkFiles.size
                    }
                    val icon = when (category) {
                        PickerCategory.IMAGE -> AppIcons.Image
                        PickerCategory.VIDEO -> AppIcons.Movie
                        PickerCategory.MUSIC -> AppIcons.MusicNote
                        PickerCategory.FILES -> AppIcons.Description
                        PickerCategory.APPS -> AppIcons.Apps
                    }

                    val (pillBg, pillAccent) = when (category) {
                        PickerCategory.IMAGE -> DeepCyan to ElectricBlue
                        PickerCategory.VIDEO -> RoseLight to RoseRed
                        PickerCategory.MUSIC -> DeepViolet to ElectricViolet
                        PickerCategory.FILES -> DeepAmber to AmberGold
                        PickerCategory.APPS -> EmeraldLight to EmeraldGreen
                    }

                    CategoryPillChip(
                        label = category.label,
                        count = count,
                        icon = icon,
                        selectedColor = pillBg,
                        accentColor = pillAccent,
                        selected = isSelected,
                        modifier = Modifier.testTag("picker_tab_${category.name.lowercase()}"),
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(index) }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val activeCategory = categories[pagerState.targetPage]
            if (activeCategory != PickerCategory.FILES) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (searchExpanded) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = "Search ${activeCategory.label.lowercase()}...",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = AppIcons.Search,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        searchExpanded = false
                                    }
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = "Clear search",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceVariant,
                                unfocusedContainerColor = colors.surfaceVariant,
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("picker_search_input")
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceVariant)
                                .border(1.dp, colors.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .clickable { searchExpanded = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("picker_search_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Search,
                                contentDescription = "Search",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Search",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant)
                            .border(1.dp, colors.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable { sortOrder = sortOrder.next() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("picker_sort_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Sort,
                            contentDescription = "Sort order",
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = sortOrder.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Main swipeable category pages (Image, Video, Music, Apps, Files)
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = true,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    pagerSnapDistance = PagerSnapDistance.atMost(1)
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("picker_horizontal_pager")
            ) { pageIndex ->
                when (categories[pageIndex]) {
                    PickerCategory.IMAGE -> {
                        MediaCategoryBody(
                            items = filteredImages,
                            isScanningMedia = isScanningMedia,
                            emptyIcon = AppIcons.Image,
                            emptyTitle = if (searchQuery.isNotBlank()) "No matching images" else "No images found",
                            emptySubtitle = if (searchQuery.isNotBlank()) "Try a different search term." else "Use Browse in the top right to pick files manually."
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(4),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("picker_image_grid"),
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 4.dp,
                                    bottom = if (totalSelectedCount > 0) 96.dp else 16.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredImages, key = { it.id }) { item ->
                                    val isItemSelected = selectedMedia.containsKey(item.id)
                                    ImageGridCell(
                                        item = item,
                                        isSelected = isItemSelected,
                                        onClick = {
                                            if (isItemSelected) selectedMedia.remove(item.id) else selectedMedia[item.id] = item
                                        }
                                    )
                                }
                            }
                        }
                    }

                    PickerCategory.VIDEO -> {
                        MediaCategoryBody(
                            items = filteredVideos,
                            isScanningMedia = isScanningMedia,
                            emptyIcon = AppIcons.Movie,
                            emptyTitle = if (searchQuery.isNotBlank()) "No matching videos" else "No videos found",
                            emptySubtitle = if (searchQuery.isNotBlank()) "Try a different search term." else "Use Browse in the top right to pick videos manually."
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("picker_video_list"),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = if (totalSelectedCount > 0) 96.dp else 16.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredVideos, key = { it.id }) { item ->
                                    val isItemSelected = selectedMedia.containsKey(item.id)
                                    MediaListRow(
                                        item = item,
                                        icon = AppIcons.Movie,
                                        accentColor = colors.primary,
                                        showArtist = false,
                                        isSelected = isItemSelected,
                                        onClick = {
                                            if (isItemSelected) selectedMedia.remove(item.id) else selectedMedia[item.id] = item
                                        }
                                    )
                                }
                            }
                        }
                    }

                    PickerCategory.MUSIC -> {
                        MediaCategoryBody(
                            items = filteredMusic,
                            isScanningMedia = isScanningMedia,
                            emptyIcon = AppIcons.MusicNote,
                            emptyTitle = if (searchQuery.isNotBlank()) "No matching audio" else "No audio tracks found",
                            emptySubtitle = if (searchQuery.isNotBlank()) "Try a different search term." else "Use Browse in the top right to pick audio files manually."
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("picker_music_list"),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = if (totalSelectedCount > 0) 96.dp else 16.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredMusic, key = { it.id }) { item ->
                                    val isItemSelected = selectedMedia.containsKey(item.id)
                                    MediaListRow(
                                        item = item,
                                        icon = AppIcons.MusicNote,
                                        accentColor = colors.secondary,
                                        showArtist = true,
                                        isSelected = isItemSelected,
                                        onClick = {
                                            if (isItemSelected) selectedMedia.remove(item.id) else selectedMedia[item.id] = item
                                        }
                                    )
                                }
                            }
                        }
                    }

                    PickerCategory.FILES -> {
                        FilesBrowserSection(
                            hasMediaPermission = hasMediaPermission,
                            showHiddenFolders = showHiddenFolders,
                            selectedEntries = selectedBrowserEntries,
                            bottomPadding = if (totalSelectedCount > 0) 96.dp else 16.dp,
                            onExternalPermissionLaunch = onExternalPermissionLaunch,
                            onAllFilesPermissionChanged = onMediaPermissionResult
                        )
                    }

                    PickerCategory.APPS -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (isScanningApps && installedApps.isEmpty() && apkFiles.isEmpty()) {
                                ScanningIndicator()
                            } else {
                                // Apps Grid View (5 columns): Installed apps first, then APK FILES section below
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(5),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("picker_apps_grid"),
                                    contentPadding = PaddingValues(
                                        start = 12.dp,
                                        end = 12.dp,
                                        top = 6.dp,
                                        bottom = if (totalSelectedCount > 0) 96.dp else 16.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(filteredInstalledApps, key = { it.id }) { app ->
                                        val isAppSelected = selectedApps.containsKey(app.id)
                                        AppGridCell(
                                            app = app,
                                            isSelected = isAppSelected,
                                            onClick = {
                                                if (isAppSelected) {
                                                    selectedApps.remove(app.id)
                                                } else {
                                                    selectedApps[app.id] = app
                                                }
                                            }
                                        )
                                    }

                                    if (filteredApkFiles.isNotEmpty()) {
                                        item(
                                            key = "apk_section_header",
                                            span = { GridItemSpan(maxLineSpan) }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp, bottom = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(EmeraldLight.copy(alpha = 0.25f))
                                                        .border(1.dp, EmeraldGreen.copy(alpha = 0.6f), CircleShape)
                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "APK FILES (${filteredApkFiles.size})",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.onSurface
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(1.dp)
                                                        .background(colors.outline.copy(alpha = 0.5f))
                                                )
                                            }
                                        }

                                        items(filteredApkFiles, key = { it.id }) { apk ->
                                            val isApkSelected = selectedApps.containsKey(apk.id)
                                            AppGridCell(
                                                app = apk,
                                                isSelected = isApkSelected,
                                                onClick = {
                                                    if (isApkSelected) {
                                                        selectedApps.remove(apk.id)
                                                    } else {
                                                        selectedApps[apk.id] = apk
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Bottom Send Bar
        AnimatedVisibility(
            visible = totalSelectedCount > 0,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(colors.surfaceVariant, colors.surface)
                        )
                    )
                    .border(1.dp, colors.primary.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$totalSelectedCount SELECTED",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface
                    )
                    Text(
                        text = when {
                            selectedFoldersCount > 0 && totalSelectedBytes > 0L ->
                                "$selectedFoldersCount folder(s) + ${formatBytes(totalSelectedBytes)}"
                            selectedFoldersCount > 0 ->
                                "$selectedFoldersCount folder(s) selected"
                            else -> formatBytes(totalSelectedBytes)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary
                    )
                }

                TextButton(
                    onClick = {
                        selectedMedia.clear()
                        selectedApps.clear()
                        selectedBrowserEntries.clear()
                    },
                    enabled = !isPreparingSend,
                    modifier = Modifier.testTag("picker_clear_button")
                ) {
                    Text("Clear", color = colors.onSurfaceVariant)
                }

                Spacer(modifier = Modifier.width(6.dp))

                Button(
                    onClick = {
                        if (!isPreparingSend) {
                            isPreparingSend = true
                            scope.launch {
                                val browserFileItems = if (selectedBrowserEntries.isNotEmpty()) {
                                    DeviceBrowser.collectFileItemsForSelection(
                                        context = context,
                                        entries = selectedBrowserEntries.values.toList(),
                                        showHidden = showHiddenFolders
                                    )
                                } else {
                                    emptyList()
                                }
                                val items = buildList {
                                    selectedMedia.values.forEach { add(it.toFileItem()) }
                                    selectedApps.values.forEach { add(it.toFileItem()) }
                                    addAll(browserFileItems)
                                }
                                isPreparingSend = false
                                if (items.isEmpty()) {
                                    Toast.makeText(
                                        context,
                                        "Selected folder has no files to send",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    onConfirmSelection(items)
                                }
                            }
                        }
                    },
                    enabled = !isPreparingSend,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("picker_send_button")
                ) {
                    if (isPreparingSend) {
                        CircularProgressIndicator(
                            color = colors.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = AppIcons.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPreparingSend) "LOADING" else "SEND",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryPillChip(
    label: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selectedColor: Color,
    accentColor: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val bgColor = if (selected) selectedColor else selectedColor.copy(alpha = 0.20f)
    val borderColor = if (selected) Color.White.copy(alpha = 0.50f) else accentColor.copy(alpha = 0.78f)
    val iconColor = if (selected) Color.White else accentColor
    val textColor = if (selected) Color.White else colors.onSurface

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(bgColor)
                .border(if (selected) 1.5.dp else 1.dp, borderColor, CircleShape)
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) Color.White.copy(alpha = 0.24f)
                            else selectedColor.copy(alpha = 0.34f)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageGridCell(
    item: PickerMediaItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    val thumbnail by produceState<ImageBitmap?>(
        initialValue = PickerThumbnailCache.getCached("img:${item.uriString}"),
        key1 = item.uriString
    ) {
        if (value == null) {
            value = PickerThumbnailCache.loadImageThumbnail(context, item.uriString)
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceVariant)
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) colors.primary else colors.outline,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
    ) {
        val bmp = thumbnail
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Image,
                    contentDescription = item.name,
                    tint = colors.outlineVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.primary.copy(alpha = 0.22f))
            )
        }

        // Selection circle indicator
        SelectionDot(
            selected = isSelected,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
        )
    }
}

@Composable
private fun MediaCategoryBody(
    items: List<PickerMediaItem>,
    isScanningMedia: Boolean,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyTitle: String,
    emptySubtitle: String,
    content: @Composable () -> Unit
) {
    when {
        isScanningMedia && items.isEmpty() -> ScanningIndicator()
        items.isEmpty() -> EmptyPickerState(
            icon = emptyIcon,
            title = emptyTitle,
            subtitle = emptySubtitle
        )
        else -> content()
    }
}

@Composable
private fun MediaListRow(
    item: PickerMediaItem,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    showArtist: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) accentColor.copy(alpha = 0.14f) else colors.surfaceVariant)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) accentColor else colors.outline,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accentColor.copy(alpha = 0.15f))
                .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 14.sp,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showArtist && item.artist.isNotBlank()) {
                    Text(
                        text = item.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(90.dp)
                    )
                    Text(
                        text = " • ",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.outlineVariant
                    )
                }
                if (item.durationMs > 0L) {
                    Text(
                        text = formatSeconds(item.durationMs / 1000L),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                    Text(
                        text = " • ",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.outlineVariant
                    )
                }
                Text(
                    text = formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))
        SelectionDot(
            selected = isSelected,
            activeColor = accentColor
        )
    }
}

@Composable
private fun AppGridCell(
    app: PickerAppItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    val appIcon by produceState<ImageBitmap?>(
        initialValue = PickerThumbnailCache.getCached("app:${app.id}"),
        key1 = app.id
    ) {
        if (value == null) {
            value = PickerThumbnailCache.loadAppIcon(context, app)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) colors.primary.copy(alpha = 0.14f) else Color.Transparent)
            .border(
                width = if (isSelected) 1.5.dp else 0.dp,
                color = if (isSelected) colors.primary else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = appIcon
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = app.appName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(11.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Apps,
                        contentDescription = app.appName,
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (app.isStandaloneApk) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.secondary)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "APK",
                        color = colors.onSecondary,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isSelected) {
                SelectionDot(
                    selected = true,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = if (app.isStandaloneApk && !app.fileNameOverride.isNullOrBlank()) {
                app.fileNameOverride
            } else {
                app.appName
            },
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = formatBytes(app.sizeBytes),
            fontSize = 9.sp,
            color = colors.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun SelectionDot(
    selected: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) activeColor else Color.Black.copy(alpha = 0.38f))
            .border(
                width = 1.5.dp,
                color = if (selected) activeColor else Color.White.copy(alpha = 0.85f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = "Selected",
                tint = colors.onPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun ScanningIndicator() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = colors.primary,
            modifier = Modifier.size(36.dp),
            strokeWidth = 3.dp
        )
    }
}

@Composable
private fun EmptyPickerState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.surfaceVariant)
                .border(1.dp, colors.outline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.outlineVariant,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun filterAndSortMedia(
    items: List<PickerMediaItem>,
    query: String,
    sortOrder: PickerSortOrder
): List<PickerMediaItem> {
    val trimmed = query.trim()
    val filtered = if (trimmed.isEmpty()) {
        items
    } else {
        items.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.artist.contains(trimmed, ignoreCase = true)
        }
    }
    return when (sortOrder) {
        PickerSortOrder.NEWEST -> filtered.sortedByDescending { it.dateModifiedSec }
        PickerSortOrder.NAME -> filtered.sortedBy { it.name.lowercase() }
        PickerSortOrder.SIZE -> filtered.sortedByDescending { it.sizeBytes }
    }
}

private fun filterAndSortApps(
    items: List<PickerAppItem>,
    query: String,
    sortOrder: PickerSortOrder
): List<PickerAppItem> {
    val trimmed = query.trim()
    val filtered = if (trimmed.isEmpty()) {
        items
    } else {
        items.filter {
            it.appName.contains(trimmed, ignoreCase = true) ||
                it.packageName.contains(trimmed, ignoreCase = true)
        }
    }
    return when (sortOrder) {
        PickerSortOrder.NEWEST -> filtered
        PickerSortOrder.NAME -> filtered.sortedBy { it.appName.lowercase() }
        PickerSortOrder.SIZE -> filtered.sortedByDescending { it.sizeBytes }
    }
}

