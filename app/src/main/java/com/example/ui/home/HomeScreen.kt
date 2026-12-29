package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ThumbnailCache
import com.example.data.PdfDocumentItem
import com.example.data.SortField
import com.example.ui.components.HomeAdBanner
import com.example.ui.components.PdfDocumentCard
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAliPdfColors
import com.example.ui.viewmodel.LibraryTab
import com.example.ui.viewmodel.LibraryUiState

enum class BottomNavTab { HOME, TOOLS, FAVORITES }

@Composable
fun HomeScreen(
    activeBottomTab: BottomNavTab,
    uiState: LibraryUiState,
    thumbnailCache: ThumbnailCache,
    canRequestAds: Boolean,
    isPrivacyOptionsRequired: Boolean,
    currentLanguageTag: String,
    snackbarHostState: SnackbarHostState,
    onBottomTabSelected: (BottomNavTab) -> Unit,
    onHomeFilterSelected: (LibraryTab) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSortChanged: (SortField, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenDocument: (PdfDocumentItem) -> Unit,
    onOpenFilePicker: () -> Unit,
    onRequestStorageAccess: () -> Unit,
    onToggleFavorite: (PdfDocumentItem) -> Unit,
    onShareDocument: (PdfDocumentItem) -> Unit,
    onRenameDocument: (PdfDocumentItem, String) -> Unit,
    onDeleteDocument: (PdfDocumentItem) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onLanguageChange: (String) -> Unit,
    onOpenPrivacyOptions: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenAbout: () -> Unit,
    onScanToPdf: () -> Unit,
    onOpenIdCard: () -> Unit,
    onOpenOcr: () -> Unit,
    onOpenImagesToPdf: () -> Unit,
    onOpenMergePdf: () -> Unit,
    onOpenSplitPdf: () -> Unit,
    onReplayTour: () -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<PdfDocumentItem?>(null) }
    var renameTarget by remember { mutableStateOf<PdfDocumentItem?>(null) }
    var deleteTarget by remember { mutableStateOf<PdfDocumentItem?>(null) }
    var detailsTarget by remember { mutableStateOf<PdfDocumentItem?>(null) }

    val extendedColors = LocalAliPdfColors.current
    val showSearch = searchExpanded || uiState.searchQuery.isNotEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (activeBottomTab == BottomNavTab.HOME) {
                FloatingActionButton(
                    onClick = onScanToPdf,
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .size(60.dp)
                        .testTag("fab_scan_pdf")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = stringResource(R.string.cd_scan_document),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    // Banner strictly on Home tab only, honoring UMP consent
                    if (activeBottomTab == BottomNavTab.HOME) {
                        HomeAdBanner(canRequestAds = canRequestAds)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = activeBottomTab == BottomNavTab.HOME,
                            onClick = { onBottomTabSelected(BottomNavTab.HOME) },
                            icon = {
                                Icon(
                                    imageVector = if (activeBottomTab == BottomNavTab.HOME) {
                                        Icons.Filled.Home
                                    } else {
                                        Icons.Outlined.Home
                                    },
                                    contentDescription = stringResource(R.string.nav_home)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_home)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("bottom_nav_home")
                        )
                        NavigationBarItem(
                            selected = activeBottomTab == BottomNavTab.TOOLS,
                            onClick = { onBottomTabSelected(BottomNavTab.TOOLS) },
                            icon = {
                                Icon(
                                    imageVector = if (activeBottomTab == BottomNavTab.TOOLS) {
                                        Icons.Filled.GridView
                                    } else {
                                        Icons.Outlined.GridView
                                    },
                                    contentDescription = stringResource(R.string.nav_tools)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_tools)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("bottom_nav_tools")
                        )
                        NavigationBarItem(
                            selected = activeBottomTab == BottomNavTab.FAVORITES,
                            onClick = { onBottomTabSelected(BottomNavTab.FAVORITES) },
                            icon = {
                                Icon(
                                    imageVector = if (activeBottomTab == BottomNavTab.FAVORITES) {
                                        Icons.Filled.Favorite
                                    } else {
                                        Icons.Outlined.FavoriteBorder
                                    },
                                    contentDescription = stringResource(R.string.tab_favorites)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_favorites)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("bottom_nav_favorites")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // Crisp white header matching the mockup
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeBottomTab == BottomNavTab.FAVORITES) {
                            Text(
                                text = stringResource(R.string.tab_favorites),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            // Two-tone brand header: blue "ALI PDF" + dark charcoal "Scanner"
                            val brandText = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                ) {
                                    append(stringResource(R.string.brand_prefix))
                                }
                                append(" ")
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                ) {
                                    append(stringResource(R.string.brand_suffix))
                                }
                            }
                            Text(
                                text = brandText,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 22.sp,
                                    letterSpacing = (-0.3).sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (activeBottomTab != BottomNavTab.TOOLS) {
                            IconButton(
                                onClick = {
                                    if (showSearch) {
                                        onSearchChanged("")
                                        searchExpanded = false
                                    } else {
                                        searchExpanded = true
                                    }
                                },
                                modifier = Modifier.testTag("search_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                                    contentDescription = stringResource(R.string.cd_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { sortMenuExpanded = true },
                                    modifier = Modifier.testTag("sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Sort,
                                        contentDescription = stringResource(R.string.cd_sort),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    Text(
                                        text = stringResource(R.string.sort_by),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                    )
                                    val sortFields = listOf(
                                        SortField.NAME to R.string.sort_name,
                                        SortField.DATE to R.string.sort_date,
                                        SortField.SIZE to R.string.sort_size
                                    )
                                    sortFields.forEach { (field, labelRes) ->
                                        val selected = uiState.sortField == field
                                        DropdownMenuItem(
                                            text = { Text(stringResource(labelRes)) },
                                            leadingIcon = {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                val defaultAsc = field == SortField.NAME
                                                val nextAsc = if (selected) !uiState.sortAscending else defaultAsc
                                                onSortChanged(field, nextAsc)
                                                sortMenuExpanded = false
                                            }
                                        )
                                    }
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (uiState.sortAscending) {
                                                    stringResource(R.string.sort_ascending)
                                                } else {
                                                    stringResource(R.string.sort_descending)
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (uiState.sortAscending) {
                                                    Icons.Filled.ArrowUpward
                                                } else {
                                                    Icons.Filled.ArrowDownward
                                                },
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            onSortChanged(uiState.sortField, !uiState.sortAscending)
                                            sortMenuExpanded = false
                                        }
                                    )
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.cd_refresh)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            onRefresh()
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.cd_settings),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(visible = showSearch && activeBottomTab != BottomNavTab.TOOLS) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchChanged,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = stringResource(R.string.cd_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchChanged("") },
                                        modifier = Modifier.testTag("clear_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 10.dp)
                                .testTag("search_input")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            when (activeBottomTab) {
                BottomNavTab.TOOLS -> {
                    ToolsScreenContent(
                        onScanToPdf = onScanToPdf,
                        onIdCardScan = onOpenIdCard,
                        onImageToText = onOpenOcr,
                        onImagesToPdf = onOpenImagesToPdf,
                        onMergePdf = onOpenMergePdf,
                        onSplitPdf = onOpenSplitPdf,
                        modifier = Modifier.weight(1f)
                    )
                }

                BottomNavTab.HOME, BottomNavTab.FAVORITES -> {
                    if (activeBottomTab == BottomNavTab.HOME) {
                        // Quick-Action 4-Icon Row inside crisp white card band matching mockup
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                QuickActionBadge(
                                    icon = Icons.Filled.Badge,
                                    label = stringResource(R.string.quick_id_card),
                                    bgColor = extendedColors.idCardBg,
                                    iconTint = extendedColors.idCardFg,
                                    testTag = "quick_id_card",
                                    onClick = onOpenIdCard,
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionBadge(
                                    icon = Icons.Filled.TextSnippet,
                                    label = stringResource(R.string.quick_image_to_text),
                                    bgColor = extendedColors.ocrBg,
                                    iconTint = extendedColors.ocrFg,
                                    testTag = "quick_ocr",
                                    onClick = onOpenOcr,
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionBadge(
                                    icon = Icons.Filled.DocumentScanner,
                                    label = stringResource(R.string.quick_scan_photo),
                                    bgColor = extendedColors.scanBg,
                                    iconTint = extendedColors.scanFg,
                                    testTag = "quick_scan_photo",
                                    onClick = onScanToPdf,
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionBadge(
                                    icon = Icons.Filled.UploadFile,
                                    label = stringResource(R.string.quick_import_files),
                                    bgColor = extendedColors.importBg,
                                    iconTint = extendedColors.importFg,
                                    testTag = "quick_import_files",
                                    onClick = onOpenFilePicker,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Rounded Segmented Pill Toggle: All Files | Recent | Scanned
                        SegmentedPillSwitcher(
                            selectedTab = if (uiState.activeTab == LibraryTab.FAVORITES) {
                                LibraryTab.ALL
                            } else {
                                uiState.activeTab
                            },
                            onSelect = onHomeFilterSelected,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }

                    // Optional compact permission banner on Home -> All Files
                    if (
                        activeBottomTab == BottomNavTab.HOME &&
                        !uiState.hasFullStorageAccess &&
                        uiState.activeTab == LibraryTab.ALL
                    ) {
                        StoragePermissionCard(
                            onGrantAccess = onRequestStorageAccess,
                            onOpenPicker = onOpenFilePicker,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 10.dp)
                        )
                    }

                    if (uiState.isScanning && uiState.items.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    } else if (uiState.items.isEmpty()) {
                        val (icon, titleRes, bodyRes, actionLabelRes, actionClick) = when {
                            uiState.searchQuery.isNotBlank() -> EmptySpec(
                                Icons.Filled.Search,
                                R.string.empty_search_title,
                                R.string.empty_search_body,
                                null,
                                null
                            )
                            activeBottomTab == BottomNavTab.FAVORITES || uiState.activeTab == LibraryTab.FAVORITES -> EmptySpec(
                                Icons.Filled.FavoriteBorder,
                                R.string.empty_favorites_title,
                                R.string.empty_favorites_body,
                                null,
                                null
                            )
                            uiState.activeTab == LibraryTab.SCANNED -> EmptySpec(
                                Icons.Filled.DocumentScanner,
                                R.string.empty_scanned_title,
                                R.string.empty_scanned_body,
                                R.string.action_scan_now,
                                onScanToPdf
                            )
                            uiState.activeTab == LibraryTab.RECENT -> EmptySpec(
                                Icons.Filled.History,
                                R.string.empty_recent_title,
                                R.string.empty_recent_body,
                                null,
                                null
                            )
                            else -> EmptySpec(
                                Icons.Outlined.Description,
                                R.string.empty_all_title,
                                R.string.empty_all_body,
                                R.string.action_scan_now,
                                onScanToPdf
                            )
                        }
                        EmptyLibraryState(
                            icon = icon,
                            title = stringResource(titleRes),
                            body = stringResource(bodyRes),
                            ctaLabel = actionLabelRes?.let { stringResource(it) },
                            onCtaClick = actionClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("pdf_list"),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = if (activeBottomTab == BottomNavTab.FAVORITES) 12.dp else 4.dp,
                                bottom = 92.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = uiState.items,
                                key = { it.uriString }
                            ) { doc ->
                                PdfDocumentCard(
                                    item = doc,
                                    thumbnailCache = thumbnailCache,
                                    onOpen = { onOpenDocument(doc) },
                                    onToggleFavorite = { onToggleFavorite(doc) },
                                    onMoreClick = { actionTarget = doc }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { target ->
        FileActionsSheet(
            item = target,
            onDismiss = { actionTarget = null },
            onShare = { onShareDocument(target) },
            onRename = { renameTarget = target },
            onDelete = { deleteTarget = target },
            onDetails = { detailsTarget = target },
            onToggleFavorite = { onToggleFavorite(target) }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            currentName = target.displayName,
            onDismiss = { renameTarget = null },
            onConfirm = { newName -> onRenameDocument(target, newName) }
        )
    }

    deleteTarget?.let { target ->
        DeleteConfirmDialog(
            displayName = target.displayName,
            onDismiss = { deleteTarget = null },
            onConfirm = { onDeleteDocument(target) }
        )
    }

    detailsTarget?.let { target ->
        FileDetailsDialog(
            item = target,
            onDismiss = { detailsTarget = null }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            themeMode = uiState.prefs.themeMode,
            currentLanguageTag = currentLanguageTag,
            hasFullStorageAccess = uiState.hasFullStorageAccess,
            isPrivacyOptionsRequired = isPrivacyOptionsRequired,
            onThemeModeChange = onThemeModeChange,
            onLanguageChange = onLanguageChange,
            onManageStorage = onRequestStorageAccess,
            onReplayTour = onReplayTour,
            onOpenPrivacyOptions = onOpenPrivacyOptions,
            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
            onOpenTerms = onOpenTerms,
            onOpenAbout = onOpenAbout,
            onDismiss = { showSettingsSheet = false }
        )
    }
}

private data class EmptySpec(
    val icon: ImageVector,
    val titleRes: Int,
    val bodyRes: Int,
    val ctaLabelRes: Int?,
    val ctaAction: (() -> Unit)?
)

@Composable
private fun QuickActionBadge(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    iconTint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SegmentedPillSwitcher(
    selectedTab: LibraryTab,
    onSelect: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        LibraryTab.ALL to R.string.tab_all_files,
        LibraryTab.RECENT to R.string.tab_recent,
        LibraryTab.SCANNED to R.string.tab_scanned
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (tab, labelRes) ->
                val selected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { onSelect(tab) }
                        .testTag("tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StoragePermissionCard(
    onGrantAccess: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.permission_banner_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = stringResource(R.string.permission_banner_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Button(
                    onClick = onGrantAccess,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("banner_grant_access")
                ) {
                    Text(stringResource(R.string.action_grant_access))
                }
                OutlinedButton(
                    onClick = onOpenPicker,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("banner_open_picker")
                ) {
                    Text(stringResource(R.string.action_open_file))
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    icon: ImageVector,
    title: String,
    body: String,
    ctaLabel: String? = null,
    onCtaClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(68.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (ctaLabel != null && onCtaClick != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onCtaClick,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.testTag("empty_cta_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(ctaLabel)
            }
        }
    }
}
