package com.example.ui.scanner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ImagePdfPageSize
import com.example.core.ImagePdfQuality
import com.example.data.PdfDocumentItem
import com.example.ui.viewmodel.ImagesToPdfUiState

@Composable
fun ImagesToPdfScreen(
    uiState: ImagesToPdfUiState,
    onPickImages: () -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onRotate: (String) -> Unit,
    onRemove: (String) -> Unit,
    onPageSizeChanged: (ImagePdfPageSize) -> Unit,
    onQualityChanged: (ImagePdfQuality) -> Unit,
    onOutputNameChanged: (String) -> Unit,
    onConvert: () -> Unit,
    onOpenSaved: (PdfDocumentItem) -> Unit,
    onShareSaved: (PdfDocumentItem) -> Unit,
    onDoneAfterSave: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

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
                        modifier = Modifier.testTag("imgpdf_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Text(
                        text = stringResource(R.string.tool_images_to_pdf_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onPickImages,
                        modifier = Modifier.testTag("imgpdf_add_more")
                    ) {
                        Icon(
                            Icons.Filled.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.action_add_images),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (uiState.images.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.outputName,
                            onValueChange = onOutputNameChanged,
                            label = { Text(stringResource(R.string.scan_output_name_label)) },
                            suffix = { Text(".pdf") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = onConvert,
                            enabled = !uiState.isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("imgpdf_create_button")
                        ) {
                            if (uiState.isSaving) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.scan_saving_progress, uiState.saveCurrent, uiState.saveTotal))
                            } else {
                                Text(stringResource(R.string.imgpdf_create_count, uiState.images.size))
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (uiState.images.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.imgpdf_empty_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.imgpdf_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onPickImages,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.testTag("imgpdf_pick_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_select_images))
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.imgpdf_page_size),
                            style = MaterialTheme.typography.titleSmall
                        )
                        val sizes = listOf(
                            ImagePdfPageSize.A4 to R.string.page_size_a4,
                            ImagePdfPageSize.LETTER to R.string.page_size_letter,
                            ImagePdfPageSize.FIT_IMAGE to R.string.page_size_fit
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            sizes.forEachIndexed { idx, (size, labelRes) ->
                                SegmentedButton(
                                    selected = uiState.pageSize == size,
                                    onClick = { onPageSizeChanged(size) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, sizes.size)
                                ) {
                                    Text(stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.imgpdf_quality),
                            style = MaterialTheme.typography.titleSmall
                        )
                        val qualities = listOf(
                            ImagePdfQuality.COMPACT to R.string.quality_compact,
                            ImagePdfQuality.BALANCED to R.string.quality_balanced,
                            ImagePdfQuality.HIGH to R.string.quality_high
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            qualities.forEachIndexed { idx, (q, labelRes) ->
                                SegmentedButton(
                                    selected = uiState.quality == q,
                                    onClick = { onQualityChanged(q) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, qualities.size)
                                ) {
                                    Text(stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        if (uiState.errorKey != null) {
                            Text(
                                text = if (uiState.errorKey == "oom") {
                                    stringResource(R.string.error_out_of_memory)
                                } else {
                                    stringResource(R.string.imgpdf_save_failed)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                itemsIndexed(uiState.images, key = { _, item -> item.id }) { index, entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 52.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            ) {
                                AsyncUriImage(
                                    uriString = entry.uriString,
                                    contentDescription = stringResource(R.string.imgpdf_page_label, index + 1),
                                    maxSidePx = 220,
                                    rotationDegrees = entry.rotationDegrees,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.imgpdf_page_label, index + 1),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onMoveUp(entry.id) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.action_move_up))
                            }
                            IconButton(
                                onClick = { onMoveDown(entry.id) },
                                enabled = index < uiState.images.lastIndex
                            ) {
                                Icon(Icons.Filled.ArrowDownward, contentDescription = stringResource(R.string.action_move_down))
                            }
                            IconButton(onClick = { onRotate(entry.id) }) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = stringResource(R.string.action_rotate))
                            }
                            IconButton(onClick = { onRemove(entry.id) }) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = onPickImages,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_add_images))
                    }
                }
            }
        }
    }

    uiState.savedDocument?.let { saved ->
        SavedPdfDialog(
            document = saved,
            onOpen = onOpenSaved,
            onShare = onShareSaved,
            onDone = onDoneAfterSave
        )
    }
}
