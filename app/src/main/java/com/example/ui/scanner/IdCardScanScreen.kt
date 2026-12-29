package com.example.ui.scanner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ScanFilter
import com.example.data.PdfDocumentItem
import com.example.ui.viewmodel.IdCardUiState

@Composable
fun IdCardScanScreen(
    uiState: IdCardUiState,
    onScanFront: () -> Unit,
    onPickFront: () -> Unit,
    onScanBack: () -> Unit,
    onPickBack: () -> Unit,
    onSwapSides: () -> Unit,
    onStackedChanged: (Boolean) -> Unit,
    onFilterChanged: (ScanFilter) -> Unit,
    onOutputNameChanged: (String) -> Unit,
    onSavePdf: () -> Unit,
    onOpenSaved: (PdfDocumentItem) -> Unit,
    onShareSaved: (PdfDocumentItem) -> Unit,
    onDoneAfterSave: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val canSave = uiState.frontUriString != null && uiState.backUriString != null && !uiState.isSaving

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
                        modifier = Modifier.testTag("idcard_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Text(
                        text = stringResource(R.string.tool_id_card_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.frontUriString != null || uiState.backUriString != null) {
                        IconButton(onClick = onSwapSides) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = stringResource(R.string.idcard_swap_sides),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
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
                        onClick = onSavePdf,
                        enabled = canSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("idcard_save_button")
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.idcard_saving))
                        } else {
                            Text(stringResource(R.string.idcard_create_pdf))
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.idcard_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            IdCardSideSlot(
                title = stringResource(R.string.idcard_front_label),
                uriString = uiState.frontUriString,
                filter = uiState.filter,
                onScan = onScanFront,
                onPick = onPickFront,
                scanTag = "idcard_scan_front",
                pickTag = "idcard_pick_front"
            )

            IdCardSideSlot(
                title = stringResource(R.string.idcard_back_label),
                uriString = uiState.backUriString,
                filter = uiState.filter,
                onScan = onScanBack,
                onPick = onPickBack,
                scanTag = "idcard_scan_back",
                pickTag = "idcard_pick_back"
            )

            // Layout toggle
            Text(
                text = stringResource(R.string.idcard_layout_label),
                style = MaterialTheme.typography.titleSmall
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = uiState.stackedVertically,
                    onClick = { onStackedChanged(true) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text(stringResource(R.string.idcard_layout_stacked))
                }
                SegmentedButton(
                    selected = !uiState.stackedVertically,
                    onClick = { onStackedChanged(false) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text(stringResource(R.string.idcard_layout_side_by_side))
                }
            }

            // Filter selection
            Text(
                text = stringResource(R.string.scan_filter_label),
                style = MaterialTheme.typography.titleSmall
            )
            val filters = listOf(
                ScanFilter.ORIGINAL to R.string.filter_original,
                ScanFilter.ENHANCED to R.string.filter_enhanced,
                ScanFilter.GRAYSCALE to R.string.filter_grayscale,
                ScanFilter.BLACK_AND_WHITE to R.string.filter_bw
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { (filter, labelRes) ->
                    FilterChip(
                        selected = uiState.filter == filter,
                        onClick = { onFilterChanged(filter) },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            if (uiState.errorKey != null) {
                Text(
                    text = if (uiState.errorKey == "oom") {
                        stringResource(R.string.error_out_of_memory)
                    } else {
                        stringResource(R.string.idcard_save_failed)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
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

@Composable
private fun IdCardSideSlot(
    title: String,
    uriString: String?,
    filter: ScanFilter,
    onScan: () -> Unit,
    onPick: () -> Unit,
    scanTag: String,
    pickTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.6f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (uriString != null) Color.White else MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .clickable(onClick = onScan),
                contentAlignment = Alignment.Center
            ) {
                if (uriString != null) {
                    AsyncUriImage(
                        uriString = uriString,
                        contentDescription = title,
                        maxSidePx = 720,
                        filter = filter,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Badge,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.idcard_tap_to_capture),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onScan,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(scanTag)
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (uriString != null) stringResource(R.string.action_retake)
                        else stringResource(R.string.action_scan)
                    )
                }
                OutlinedButton(
                    onClick = onPick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(pickTag)
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_gallery))
                }
            }
        }
    }
}
