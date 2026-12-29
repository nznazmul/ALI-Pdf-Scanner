package com.example.ui.merge

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.core.MergeErrorKind
import com.example.core.ThumbnailCache
import com.example.core.ThumbnailState
import com.example.core.UriFileOps
import com.example.data.PdfDocumentItem
import com.example.ui.theme.LocalAliPdfColors
import com.example.ui.viewmodel.MergeDialogState
import com.example.ui.viewmodel.MergeQueueItem
import com.example.ui.viewmodel.MergeUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MergePdfScreen(
    uiState: MergeUiState,
    libraryItems: List<PdfDocumentItem>,
    thumbnailCache: ThumbnailCache,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onOpenLibraryPicker: () -> Unit,
    onCloseLibraryPicker: () -> Unit,
    onAddLibraryItems: (List<PdfDocumentItem>) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearQueue: () -> Unit,
    onUnlockItem: (String) -> Unit,
    onSubmitPassword: (String) -> Unit,
    onStartMerge: () -> Unit,
    onConfirmMerge: (String) -> Unit,
    onCancelMerge: () -> Unit,
    onDismissDialog: () -> Unit,
    onConsumeDuplicates: () -> Unit,
    onOpenMerged: (PdfDocumentItem) -> Unit,
    onShareMerged: (PdfDocumentItem) -> Unit,
    onDoneAfterSuccess: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val duplicatesMsg = if (uiState.duplicateSkippedCount > 0) {
        stringResource(R.string.merge_duplicates_skipped, uiState.duplicateSkippedCount)
    } else null

    LaunchedEffect(duplicatesMsg) {
        if (duplicatesMsg != null) {
            snackbarHostState.showSnackbar(duplicatesMsg)
            onConsumeDuplicates()
        }
    }

    BackHandler {
        when (uiState.dialogState) {
            is MergeDialogState.Progress -> onCancelMerge()
            is MergeDialogState.None -> onBack()
            is MergeDialogState.Success -> onDoneAfterSuccess()
            else -> onDismissDialog()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("merge_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.merge_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.merge_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (uiState.queue.isNotEmpty()) {
                        TextButton(
                            onClick = onClearQueue,
                            modifier = Modifier.testTag("merge_clear_button")
                        ) {
                            Text(stringResource(R.string.merge_clear_all))
                        }
                    }
                }
            }
        },
        bottomBar = {
            // Ad-free bottom merge bar (Home screen only hosts ads)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.navigationBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.queue.size == 1) {
                            Text(
                                text = stringResource(R.string.merge_need_two_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (uiState.queue.size >= 2) {
                            val summary = if (uiState.totalKnownPages > 0) {
                                stringResource(
                                    R.string.merge_queue_summary_pages,
                                    uiState.queue.size,
                                    uiState.totalKnownPages
                                )
                            } else {
                                stringResource(R.string.merge_queue_summary, uiState.queue.size)
                            }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onStartMerge,
                            enabled = uiState.canMerge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("merge_execute_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MergeType,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.merge_button))
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (uiState.queue.isEmpty()) {
            MergeEmptyState(
                onPickFromDevice = onPickFromDevice,
                onOpenLibraryPicker = onOpenLibraryPicker,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // Quick Add strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickFromDevice,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merge_add_device_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.merge_add_from_device),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenLibraryPicker,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merge_add_library_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LibraryAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.merge_add_from_library),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("merge_queue_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        items = uiState.queue,
                        key = { _, item -> item.id }
                    ) { index, item ->
                        MergeQueueCard(
                            position = index + 1,
                            totalCount = uiState.queue.size,
                            item = item,
                            thumbnailCache = thumbnailCache,
                            onMoveUp = { onMoveUp(item.id) },
                            onMoveDown = { onMoveDown(item.id) },
                            onRemove = { onRemoveItem(item.id) },
                            onUnlockClick = { onUnlockItem(item.id) }
                        )
                    }
                }
            }
        }
    }

    if (uiState.showLibraryPicker) {
        LibraryPickerSheet(
            libraryItems = libraryItems,
            alreadyQueuedUris = uiState.queue.map { it.uriString }.toSet(),
            thumbnailCache = thumbnailCache,
            onDismiss = onCloseLibraryPicker,
            onConfirmAdd = onAddLibraryItems
        )
    }

    when (val dialog = uiState.dialogState) {
        MergeDialogState.None -> Unit

        is MergeDialogState.PasswordPrompt -> {
            MergePasswordDialog(
                fileName = dialog.fileName,
                isRetry = dialog.isRetry,
                isVerifying = dialog.isVerifying,
                onSubmit = onSubmitPassword,
                onDismiss = onDismissDialog
            )
        }

        MergeDialogState.OutputNamePrompt -> {
            MergeOutputNameDialog(
                onDismiss = onDismissDialog,
                onConfirm = onConfirmMerge
            )
        }

        is MergeDialogState.Progress -> {
            MergeProgressDialog(
                currentIndex = dialog.currentIndex,
                totalCount = dialog.totalCount,
                isCombining = dialog.isCombining,
                onCancel = onCancelMerge
            )
        }

        is MergeDialogState.Success -> {
            MergeSuccessDialog(
                mergedItem = dialog.mergedItem,
                onOpen = { onOpenMerged(dialog.mergedItem) },
                onShare = { onShareMerged(dialog.mergedItem) },
                onDone = onDoneAfterSuccess
            )
        }

        is MergeDialogState.Error -> {
            MergeErrorDialog(
                kind = dialog.kind,
                fileName = dialog.fileName,
                canRemoveFile = dialog.itemId != null,
                onRemoveFile = {
                    dialog.itemId?.let(onRemoveItem)
                },
                onDismiss = onDismissDialog
            )
        }
    }
}

@Composable
private fun MergeEmptyState(
    onPickFromDevice: () -> Unit,
    onOpenLibraryPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MergeType,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.merge_empty_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.merge_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onPickFromDevice,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("merge_empty_device_button")
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.merge_add_from_device))
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onOpenLibraryPicker,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("merge_empty_library_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.LibraryAdd,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.merge_add_from_library))
        }
    }
}

@Composable
private fun MergeQueueCard(
    position: Int,
    totalCount: Int,
    item: MergeQueueItem,
    thumbnailCache: ThumbnailCache,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onUnlockClick: () -> Unit
) {
    val extendedColors = LocalAliPdfColors.current
    var thumbState by remember(item.uriString, item.lastModifiedMs, item.isEncrypted) {
        mutableStateOf<ThumbnailState?>(
            if (item.isEncrypted) ThumbnailState.Encrypted else null
        )
    }

    LaunchedEffect(item.uriString, item.lastModifiedMs, item.isEncrypted) {
        thumbState = if (item.isEncrypted) {
            ThumbnailState.Encrypted
        } else {
            thumbnailCache.getThumbnail(
                uriString = item.uriString,
                lastModifiedMs = item.lastModifiedMs,
                knownEncrypted = item.isEncrypted
            )
        }
    }

    val isLocked = item.isEncrypted || thumbState is ThumbnailState.Encrypted

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder().copy(
            width = 1.dp,
            brush = SolidColor(MaterialTheme.colorScheme.outlineVariant)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("merge_item_$position")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Order number badge
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = position.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Thumbnail box: lock icon strictly for encrypted PDFs
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isLocked) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                    .border(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                when (val state = thumbState) {
                    is ThumbnailState.Ready -> {
                        Image(
                            bitmap = state.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_pdf_thumbnail, item.displayName),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White)
                        )
                    }
                    is ThumbnailState.Encrypted -> {
                        Icon(
                            imageVector = if (item.isUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                            contentDescription = stringResource(R.string.cd_locked_pdf),
                            tint = if (item.isUnlocked) MaterialTheme.colorScheme.primary else extendedColors.lockBadge,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val metaText = if (item.pageCount > 0) {
                    val pagesText = if (item.pageCount == 1) {
                        stringResource(R.string.label_single_page)
                    } else {
                        stringResource(R.string.label_pages_count, item.pageCount)
                    }
                    "${Formatters.formatFileSize(item.sizeBytes)} · $pagesText"
                } else {
                    Formatters.formatFileSize(item.sizeBytes)
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                when {
                    item.isInspecting -> {
                        Text(
                            text = stringResource(R.string.merge_status_inspecting),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item.isCorrupt -> {
                        Text(
                            text = stringResource(R.string.merge_status_corrupt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    item.isEncrypted && item.isUnlocked -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.merge_status_unlocked),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    item.isEncrypted -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                            modifier = Modifier
                                .clickable(onClick = onUnlockClick)
                                .testTag("merge_unlock_badge_$position")
                        ) {
                            Text(
                                text = stringResource(R.string.merge_status_locked_tap),
                                style = MaterialTheme.typography.labelSmall,
                                color = extendedColors.lockBadge,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Accessible Up / Down / Remove controls (unsized IconButtons => 48.dp targets)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = position > 1,
                        modifier = Modifier.testTag("merge_up_$position")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.cd_move_up, item.displayName),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = position < totalCount,
                        modifier = Modifier.testTag("merge_down_$position")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = stringResource(R.string.cd_move_down, item.displayName),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("merge_remove_$position")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_remove_file, item.displayName),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryPickerSheet(
    libraryItems: List<PdfDocumentItem>,
    alreadyQueuedUris: Set<String>,
    thumbnailCache: ThumbnailCache,
    onDismiss: () -> Unit,
    onConfirmAdd: (List<PdfDocumentItem>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val selectedUris = remember { mutableStateListOf<String>() }
    val extendedColors = LocalAliPdfColors.current

    val available = remember(libraryItems, query, alreadyQueuedUris) {
        val base = libraryItems.filterNot { it.uriString in alreadyQueuedUris }
        val q = query.trim()
        if (q.isEmpty()) base else base.filter { it.displayName.contains(q, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.merge_picker_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (available.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.merge_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(items = available, key = { it.uriString }) { doc ->
                        val checked = doc.uriString in selectedUris
                        var isLocked by remember(doc.uriString, doc.isPasswordProtected) {
                            mutableStateOf(doc.isPasswordProtected)
                        }
                        LaunchedEffect(doc.uriString, doc.lastModifiedMs, doc.isPasswordProtected) {
                            if (!doc.isPasswordProtected) {
                                val st = thumbnailCache.getThumbnail(
                                    doc.uriString,
                                    doc.lastModifiedMs,
                                    knownEncrypted = false
                                )
                                if (st is ThumbnailState.Encrypted) isLocked = true
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (checked) selectedUris.remove(doc.uriString)
                                    else selectedUris.add(doc.uriString)
                                }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        if (doc.uriString !in selectedUris) selectedUris.add(doc.uriString)
                                    } else {
                                        selectedUris.remove(doc.uriString)
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (isLocked) Icons.Filled.Lock else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = if (isLocked) extendedColors.lockBadge else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = doc.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatFileSize(doc.sizeBytes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        val chosen = available.filter { it.uriString in selectedUris }
                        onConfirmAdd(chosen)
                    },
                    enabled = selectedUris.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("merge_picker_confirm_button")
                ) {
                    Text(stringResource(R.string.merge_picker_add_count, selectedUris.size))
                }
            }
        }
    }
}

@Composable
private fun MergePasswordDialog(
    fileName: String,
    isRetry: Boolean,
    isVerifying: Boolean,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var emptyError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.merge_password_message, fileName),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        emptyError = false
                    },
                    enabled = !isVerifying,
                    label = { Text(stringResource(R.string.password_hint)) },
                    singleLine = true,
                    isError = emptyError || isRetry,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_password)
                            )
                        }
                    },
                    supportingText = {
                        when {
                            isVerifying -> Text(stringResource(R.string.merge_password_verifying))
                            emptyError -> Text(stringResource(R.string.password_empty))
                            isRetry -> Text(stringResource(R.string.password_wrong))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merge_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (password.isEmpty()) emptyError = true else onSubmit(password)
                },
                enabled = !isVerifying,
                modifier = Modifier.testTag("merge_password_submit")
            ) {
                Text(stringResource(R.string.password_unlock))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isVerifying) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun MergeOutputNameDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val defaultName = remember {
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        "Merged_$stamp"
    }
    var text by remember { mutableStateOf(defaultName) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.merge_name_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    errorRes = null
                },
                label = { Text(stringResource(R.string.merge_name_label)) },
                suffix = { Text(".pdf") },
                singleLine = true,
                isError = errorRes != null,
                supportingText = {
                    if (errorRes != null) {
                        Text(stringResource(errorRes!!))
                    } else {
                        Text(stringResource(R.string.merge_name_helper))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("merge_output_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = text.trim()
                    when {
                        trimmed.isEmpty() -> errorRes = R.string.rename_empty_error
                        UriFileOps.hasInvalidFileNameChars(trimmed) -> errorRes = R.string.rename_invalid_chars
                        else -> onConfirm(trimmed)
                    }
                },
                modifier = Modifier.testTag("merge_output_confirm_button")
            ) {
                Text(stringResource(R.string.merge_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun MergeProgressDialog(
    currentIndex: Int,
    totalCount: Int,
    isCombining: Boolean,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.merge_progress_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isCombining) {
                        stringResource(R.string.merge_progress_combining)
                    } else {
                        stringResource(R.string.merge_progress_preparing, currentIndex, totalCount)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (isCombining) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    val progress = (currentIndex.toFloat() / totalCount.coerceAtLeast(1).toFloat())
                        .coerceIn(0.05f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("merge_progress_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun MergeSuccessDialog(
    mergedItem: PdfDocumentItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDone: () -> Unit
) {
    val pagesText = if (mergedItem.pageCount == 1) {
        stringResource(R.string.label_single_page)
    } else {
        stringResource(R.string.label_pages_count, mergedItem.pageCount)
    }
    AlertDialog(
        onDismissRequest = onDone,
        icon = {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = { Text(stringResource(R.string.merge_success_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = mergedItem.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${Formatters.formatFileSize(mergedItem.sizeBytes)} · $pagesText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.merge_success_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merge_success_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_share))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpen,
                modifier = Modifier.testTag("merge_success_open_button")
            ) {
                Text(stringResource(R.string.action_open))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDone,
                modifier = Modifier.testTag("merge_success_done_button")
            ) {
                Text(stringResource(R.string.merge_done))
            }
        }
    )
}

@Composable
private fun MergeErrorDialog(
    kind: MergeErrorKind,
    fileName: String?,
    canRemoveFile: Boolean,
    onRemoveFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val safeName = fileName.orEmpty()
    val message = when (kind) {
        MergeErrorKind.ENCRYPTED_MISSING_PASSWORD -> stringResource(R.string.merge_error_missing_password, safeName)
        MergeErrorKind.WRONG_PASSWORD -> stringResource(R.string.merge_error_wrong_password, safeName)
        MergeErrorKind.CORRUPT_FILE -> stringResource(R.string.merge_error_corrupt, safeName)
        MergeErrorKind.ACCESS_DENIED -> stringResource(R.string.merge_error_access, safeName)
        MergeErrorKind.OUT_OF_MEMORY -> stringResource(R.string.merge_error_oom)
        MergeErrorKind.FAILED -> stringResource(R.string.merge_error_generic)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(stringResource(R.string.merge_error_title)) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (canRemoveFile) {
                Button(
                    onClick = onRemoveFile,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("merge_error_remove_button")
                ) {
                    Text(stringResource(R.string.merge_remove_problem_file))
                }
            } else {
                Button(onClick = onDismiss) {
                    Text(stringResource(R.string.action_ok))
                }
            }
        },
        dismissButton = {
            if (canRemoveFile) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}
