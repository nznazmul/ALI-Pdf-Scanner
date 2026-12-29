package com.example.ui.split

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.core.RangeParseResult
import com.example.core.SplitErrorKind
import com.example.core.SplitMode
import com.example.core.ThumbnailCache
import com.example.core.ThumbnailState
import com.example.core.UriFileOps
import com.example.data.PdfDocumentItem
import com.example.ui.theme.LocalAliPdfColors
import com.example.ui.viewmodel.SplitDialogState
import com.example.ui.viewmodel.SplitSourceItem
import com.example.ui.viewmodel.SplitUiState

@Composable
fun SplitPdfScreen(
    uiState: SplitUiState,
    libraryItems: List<PdfDocumentItem>,
    thumbnailCache: ThumbnailCache,
    onBack: () -> Unit,
    onPickFromDevice: () -> Unit,
    onOpenLibraryPicker: () -> Unit,
    onCloseLibraryPicker: () -> Unit,
    onSelectLibraryItem: (PdfDocumentItem) -> Unit,
    onModeChanged: (SplitMode) -> Unit,
    onRangeChanged: (String) -> Unit,
    onQuickPreset: (String) -> Unit,
    onOutputPrefixChanged: (String) -> Unit,
    onUnlockClick: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onStartSplit: () -> Unit,
    onCancelSplit: () -> Unit,
    onDismissDialog: () -> Unit,
    onOpenOutput: (PdfDocumentItem) -> Unit,
    onShareOutputs: (List<PdfDocumentItem>) -> Unit,
    onDoneAfterSuccess: () -> Unit
) {
    BackHandler {
        when (uiState.dialogState) {
            is SplitDialogState.Progress -> onCancelSplit()
            SplitDialogState.None -> onBack()
            is SplitDialogState.Success -> onDoneAfterSuccess()
            else -> onDismissDialog()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                        modifier = Modifier.testTag("split_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.split_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.split_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        bottomBar = {
            // Ad-free bottom bar (Home screen only hosts ads)
            val src = uiState.source
            if (src != null) {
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
                            val count = uiState.plannedOutputCount
                            if (count > 0 && !(src.isEncrypted && !src.isUnlocked)) {
                                Text(
                                    text = if (count == 1) {
                                        stringResource(R.string.split_preview_single)
                                    } else {
                                        stringResource(R.string.split_preview_multi, count)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = onStartSplit,
                                enabled = uiState.canSplit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("split_execute_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCut,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (src.isEncrypted && !src.isUnlocked) {
                                        stringResource(R.string.split_button_unlock)
                                    } else {
                                        stringResource(R.string.split_button)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        val src = uiState.source
        if (src == null) {
            SplitEmptyState(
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SplitSourceCard(
                    source = src,
                    thumbnailCache = thumbnailCache,
                    onChangeFile = onOpenLibraryPicker,
                    onPickFromDevice = onPickFromDevice,
                    onUnlockClick = onUnlockClick
                )

                // Split Mode Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.split_mode_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    val modeOptions = listOf(
                        SplitMode.EXTRACT_TO_ONE to R.string.split_mode_one_pdf,
                        SplitMode.SPLIT_BY_RANGE to R.string.split_mode_by_range,
                        SplitMode.EACH_PAGE to R.string.split_mode_each_page
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        modeOptions.forEachIndexed { index, (mode, labelRes) ->
                            SegmentedButton(
                                selected = uiState.mode == mode,
                                onClick = { onModeChanged(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, modeOptions.size),
                                modifier = Modifier.testTag("split_mode_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Text(
                        text = when (uiState.mode) {
                            SplitMode.EXTRACT_TO_ONE -> stringResource(R.string.split_mode_one_desc)
                            SplitMode.SPLIT_BY_RANGE -> stringResource(R.string.split_mode_range_desc)
                            SplitMode.EACH_PAGE -> stringResource(R.string.split_mode_each_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Range input + quick presets (shown once pageCount is known or unlocked)
                if (src.pageCount > 0 || !src.isEncrypted) {
                    val parseErrorText = when (val res = uiState.parseResult) {
                        RangeParseResult.Empty -> stringResource(R.string.split_range_error_empty)
                        RangeParseResult.InvalidSyntax -> stringResource(R.string.split_range_error_syntax)
                        is RangeParseResult.OutOfBounds -> stringResource(R.string.split_range_error_bounds, res.maxPage)
                        RangeParseResult.ReversedRange -> stringResource(R.string.split_range_error_reversed)
                        else -> null
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.rangeInput,
                            onValueChange = onRangeChanged,
                            label = { Text(stringResource(R.string.split_range_label)) },
                            placeholder = {
                                Text(
                                    if (uiState.mode == SplitMode.EACH_PAGE) {
                                        stringResource(R.string.split_range_each_hint)
                                    } else {
                                        stringResource(R.string.split_range_hint)
                                    }
                                )
                            },
                            singleLine = true,
                            isError = uiState.rangeInput.isNotEmpty() && parseErrorText != null,
                            supportingText = {
                                if (uiState.rangeInput.isNotEmpty() && parseErrorText != null) {
                                    Text(parseErrorText)
                                } else if (src.pageCount > 0) {
                                    Text(stringResource(R.string.label_pages_count, src.pageCount))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("split_range_input")
                        )

                        if (src.pageCount >= 2) {
                            val mid = (src.pageCount / 2).coerceAtLeast(1)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(
                                    onClick = { onQuickPreset("1-${src.pageCount}") },
                                    label = { Text(stringResource(R.string.split_preset_all)) },
                                    modifier = Modifier.testTag("split_preset_all")
                                )
                                AssistChip(
                                    onClick = { onQuickPreset("1-$mid") },
                                    label = { Text(stringResource(R.string.split_preset_first_half)) },
                                    modifier = Modifier.testTag("split_preset_first_half")
                                )
                                AssistChip(
                                    onClick = { onQuickPreset("${mid + 1}-${src.pageCount}") },
                                    label = { Text(stringResource(R.string.split_preset_second_half)) },
                                    modifier = Modifier.testTag("split_preset_second_half")
                                )
                            }
                        }
                    }
                }

                // Output file prefix
                val prefixTrim = uiState.outputPrefix.trim()
                val prefixErrorRes = when {
                    prefixTrim.isEmpty() -> R.string.rename_empty_error
                    UriFileOps.hasInvalidFileNameChars(prefixTrim) -> R.string.rename_invalid_chars
                    else -> null
                }
                OutlinedTextField(
                    value = uiState.outputPrefix,
                    onValueChange = onOutputPrefixChanged,
                    label = { Text(stringResource(R.string.split_output_prefix_label)) },
                    singleLine = true,
                    isError = prefixErrorRes != null,
                    supportingText = {
                        if (prefixErrorRes != null) {
                            Text(stringResource(prefixErrorRes))
                        } else {
                            Text(stringResource(R.string.split_output_prefix_helper))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("split_output_prefix_input")
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (uiState.showLibraryPicker) {
        SplitLibraryPickerSheet(
            libraryItems = libraryItems,
            thumbnailCache = thumbnailCache,
            onDismiss = onCloseLibraryPicker,
            onSelect = onSelectLibraryItem
        )
    }

    when (val dialog = uiState.dialogState) {
        SplitDialogState.None -> Unit

        is SplitDialogState.PasswordPrompt -> {
            SplitPasswordDialog(
                fileName = dialog.fileName,
                isRetry = dialog.isRetry,
                isVerifying = dialog.isVerifying,
                onSubmit = onSubmitPassword,
                onDismiss = onDismissDialog
            )
        }

        is SplitDialogState.Progress -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.split_progress_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(
                                R.string.split_progress_step,
                                dialog.currentIndex,
                                dialog.totalCount
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        val progress = (dialog.currentIndex.toFloat() / dialog.totalCount.coerceAtLeast(1).toFloat())
                            .coerceIn(0.05f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = onCancelSplit,
                        modifier = Modifier.testTag("split_progress_cancel")
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        is SplitDialogState.Success -> {
            SplitSuccessDialog(
                outputItems = dialog.outputItems,
                onOpenFirst = { onOpenOutput(dialog.outputItems.first()) },
                onShareAll = { onShareOutputs(dialog.outputItems) },
                onDone = onDoneAfterSuccess
            )
        }

        is SplitDialogState.Error -> {
            val msgRes = when (dialog.kind) {
                SplitErrorKind.ENCRYPTED_MISSING_PASSWORD -> R.string.split_error_missing_password
                SplitErrorKind.WRONG_PASSWORD -> R.string.split_error_wrong_password
                SplitErrorKind.CORRUPT_FILE -> R.string.split_error_corrupt
                SplitErrorKind.ACCESS_DENIED -> R.string.split_error_access
                SplitErrorKind.OUT_OF_MEMORY -> R.string.split_error_oom
                SplitErrorKind.NO_PAGES_SELECTED -> R.string.split_error_no_pages
                SplitErrorKind.FAILED -> R.string.split_error_generic
            }
            AlertDialog(
                onDismissRequest = onDismissDialog,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text(stringResource(R.string.split_error_title)) },
                text = { Text(stringResource(msgRes), style = MaterialTheme.typography.bodyMedium) },
                confirmButton = {
                    Button(onClick = onDismissDialog) {
                        Text(stringResource(R.string.action_ok))
                    }
                }
            )
        }
    }
}

@Composable
private fun SplitEmptyState(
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
                    imageVector = Icons.Filled.ContentCut,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.split_empty_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.split_empty_body),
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
                .testTag("split_empty_device_button")
        ) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.merge_add_from_device))
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onOpenLibraryPicker,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("split_empty_library_button")
        ) {
            Icon(Icons.Outlined.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.merge_add_from_library))
        }
    }
}

@Composable
private fun SplitSourceCard(
    source: SplitSourceItem,
    thumbnailCache: ThumbnailCache,
    onChangeFile: () -> Unit,
    onPickFromDevice: () -> Unit,
    onUnlockClick: () -> Unit
) {
    val extendedColors = LocalAliPdfColors.current
    var thumbState by remember(source.uriString, source.lastModifiedMs, source.isEncrypted) {
        mutableStateOf<ThumbnailState?>(
            if (source.isEncrypted) ThumbnailState.Encrypted else null
        )
    }

    LaunchedEffect(source.uriString, source.lastModifiedMs, source.isEncrypted) {
        thumbState = if (source.isEncrypted) {
            ThumbnailState.Encrypted
        } else {
            thumbnailCache.getThumbnail(
                uriString = source.uriString,
                lastModifiedMs = source.lastModifiedMs,
                knownEncrypted = source.isEncrypted
            )
        }
    }

    val isLocked = source.isEncrypted || thumbState is ThumbnailState.Encrypted

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder().copy(
            width = 1.dp,
            brush = SolidColor(MaterialTheme.colorScheme.outlineVariant)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .height(66.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isLocked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .border(
                            0.75.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when (val st = thumbState) {
                        is ThumbnailState.Ready -> Image(
                            bitmap = st.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_pdf_thumbnail, source.displayName),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White)
                        )
                        is ThumbnailState.Encrypted -> Icon(
                            imageVector = if (source.isUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                            contentDescription = stringResource(R.string.cd_locked_pdf),
                            tint = if (source.isUnlocked) MaterialTheme.colorScheme.primary else extendedColors.lockBadge,
                            modifier = Modifier.size(22.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = source.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = if (source.pageCount > 0) {
                        val pages = if (source.pageCount == 1) stringResource(R.string.label_single_page)
                        else stringResource(R.string.label_pages_count, source.pageCount)
                        "${Formatters.formatFileSize(source.sizeBytes)} · $pages"
                    } else {
                        Formatters.formatFileSize(source.sizeBytes)
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    when {
                        source.isInspecting -> Text(
                            text = stringResource(R.string.merge_status_inspecting),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        source.isCorrupt -> Text(
                            text = stringResource(R.string.merge_status_corrupt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        source.isEncrypted && source.isUnlocked -> Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.split_status_unlocked),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        source.isEncrypted -> Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                            modifier = Modifier
                                .clickable(onClick = onUnlockClick)
                                .testTag("split_unlock_badge")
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onPickFromDevice,
                    modifier = Modifier.weight(1f).testTag("split_change_device_button")
                ) {
                    Text(stringResource(R.string.merge_add_from_device), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onChangeFile,
                    modifier = Modifier.weight(1f).testTag("split_change_library_button")
                ) {
                    Text(stringResource(R.string.merge_add_from_library), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitLibraryPickerSheet(
    libraryItems: List<PdfDocumentItem>,
    thumbnailCache: ThumbnailCache,
    onDismiss: () -> Unit,
    onSelect: (PdfDocumentItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val extendedColors = LocalAliPdfColors.current

    val filtered = remember(libraryItems, query) {
        val q = query.trim()
        if (q.isEmpty()) libraryItems else libraryItems.filter { it.displayName.contains(q, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.split_picker_title),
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

            if (filtered.isEmpty()) {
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
                    items(items = filtered, key = { it.uriString }) { doc ->
                        var isLocked by remember(doc.uriString, doc.isPasswordProtected) {
                            mutableStateOf(doc.isPasswordProtected)
                        }
                        LaunchedEffect(doc.uriString, doc.lastModifiedMs, doc.isPasswordProtected) {
                            if (!doc.isPasswordProtected) {
                                val st = thumbnailCache.getThumbnail(doc.uriString, doc.lastModifiedMs, false)
                                if (st is ThumbnailState.Encrypted) isLocked = true
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(doc) }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isLocked) Icons.Filled.Lock else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = if (isLocked) extendedColors.lockBadge else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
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
        }
    }
}

@Composable
private fun SplitPasswordDialog(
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
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        title = { Text(stringResource(R.string.password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.split_password_message, fileName),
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
                        .testTag("split_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (password.isEmpty()) emptyError = true else onSubmit(password)
                },
                enabled = !isVerifying,
                modifier = Modifier.testTag("split_password_submit")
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
private fun SplitSuccessDialog(
    outputItems: List<PdfDocumentItem>,
    onOpenFirst: () -> Unit,
    onShareAll: () -> Unit,
    onDone: () -> Unit
) {
    val isSingle = outputItems.size == 1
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
        title = {
            Text(
                if (isSingle) stringResource(R.string.split_success_title_single)
                else stringResource(R.string.split_success_title_multi, outputItems.size)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val preview = outputItems.take(4)
                preview.forEach { item ->
                    val pages = if (item.pageCount == 1) stringResource(R.string.label_single_page)
                    else stringResource(R.string.label_pages_count, item.pageCount)
                    Text(
                        text = "${item.displayName} ($pages)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (outputItems.size > preview.size) {
                    Text(
                        text = "+${outputItems.size - preview.size} more",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.split_success_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onShareAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("split_success_share_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_share))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenFirst,
                modifier = Modifier.testTag("split_success_open_button")
            ) {
                Text(
                    if (isSingle) stringResource(R.string.action_open)
                    else stringResource(R.string.split_open_first)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDone,
                modifier = Modifier.testTag("split_success_done_button")
            ) {
                Text(stringResource(R.string.merge_done))
            }
        }
    )
}
