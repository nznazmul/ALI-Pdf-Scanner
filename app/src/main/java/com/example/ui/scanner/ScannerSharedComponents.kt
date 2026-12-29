package com.example.ui.scanner

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.core.ImagePdfEngine
import com.example.core.NormalizedCrop
import com.example.core.ScanFilter
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AsyncUriImage(
    uriString: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxSidePx: Int = 720,
    rotationDegrees: Int = 0,
    filter: ScanFilter = ScanFilter.ORIGINAL,
    crop: NormalizedCrop = NormalizedCrop(),
    contentScale: ContentScale = ContentScale.Fit
) {
    val context = LocalContext.current
    val bitmapState by produceState<Bitmap?>(
        initialValue = null,
        key1 = uriString,
        key2 = rotationDegrees,
        key3 = "${filter.name}_${crop.left}_${crop.top}_${crop.right}_${crop.bottom}_$maxSidePx"
    ) {
        value = withContext(Dispatchers.IO) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            val base = ImagePdfEngine.decodeSampledBitmap(
                context = context,
                uri = uri,
                maxSidePx = maxSidePx,
                extraRotationDegrees = rotationDegrees
            ) ?: return@withContext null
            if (filter == ScanFilter.ORIGINAL && crop.isFullFrame) {
                base
            } else {
                val out = ImagePdfEngine.applyCropAndFilter(base, crop, filter)
                if (out !== base) base.recycle()
                out
            }
        }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmapState
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else if (uriString.isBlank()) {
            Icon(
                imageVector = Icons.Outlined.BrokenImage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun SavedPdfDialog(
    document: PdfDocumentItem,
    onOpen: (PdfDocumentItem) -> Unit,
    onShare: (PdfDocumentItem) -> Unit,
    onDone: () -> Unit
) {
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
        title = { Text(stringResource(R.string.scan_saved_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = document.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        if (document.pageCount > 0) {
                            append(
                                if (document.pageCount == 1) {
                                    stringResource(R.string.label_single_page)
                                } else {
                                    stringResource(R.string.label_pages_count, document.pageCount)
                                }
                            )
                            append(" · ")
                        }
                        append(Formatters.formatFileSize(document.sizeBytes))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.scan_saved_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onShare(document) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("saved_dialog_share")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share))
                    }
                    Button(
                        onClick = { onOpen(document) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("saved_dialog_open")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_open))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDone,
                modifier = Modifier.testTag("saved_dialog_done")
            ) {
                Text(stringResource(R.string.action_done))
            }
        }
    )
}
