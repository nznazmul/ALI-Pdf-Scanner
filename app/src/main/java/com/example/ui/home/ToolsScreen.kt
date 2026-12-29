package com.example.ui.home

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalAliPdfColors

@Composable
fun ToolsScreenContent(
    onScanToPdf: () -> Unit,
    onIdCardScan: () -> Unit,
    onImageToText: () -> Unit,
    onImagesToPdf: () -> Unit,
    onMergePdf: () -> Unit,
    onSplitPdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAliPdfColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tools_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.tools_hub_title),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.tools_hub_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.tools_section_capture),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            ToolFeatureCard(
                icon = Icons.Filled.DocumentScanner,
                iconBg = colors.scanBg,
                iconTint = colors.scanFg,
                title = stringResource(R.string.tool_scan_pdf_title),
                subtitle = stringResource(R.string.tool_scan_pdf_subtitle),
                testTag = "tool_card_scan_pdf",
                onClick = onScanToPdf
            )
        }

        item {
            ToolFeatureCard(
                icon = Icons.Filled.Badge,
                iconBg = colors.idCardBg,
                iconTint = colors.idCardFg,
                title = stringResource(R.string.tool_id_card_title),
                subtitle = stringResource(R.string.tool_id_card_subtitle),
                testTag = "tool_card_id_card",
                onClick = onIdCardScan
            )
        }

        item {
            ToolFeatureCard(
                icon = Icons.Filled.TextSnippet,
                iconBg = colors.ocrBg,
                iconTint = colors.ocrFg,
                title = stringResource(R.string.tool_ocr_title),
                subtitle = stringResource(R.string.tool_ocr_subtitle),
                testTag = "tool_card_ocr",
                onClick = onImageToText
            )
        }

        item {
            ToolFeatureCard(
                icon = Icons.Filled.PhotoLibrary,
                iconBg = colors.importBg,
                iconTint = colors.importFg,
                title = stringResource(R.string.tool_images_to_pdf_title),
                subtitle = stringResource(R.string.tool_images_to_pdf_subtitle),
                testTag = "tool_card_images_to_pdf",
                onClick = onImagesToPdf
            )
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tools_section_organize),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            ToolFeatureCard(
                icon = Icons.AutoMirrored.Filled.MergeType,
                iconBg = colors.mergeBg,
                iconTint = colors.mergeFg,
                title = stringResource(R.string.merge_title),
                subtitle = stringResource(R.string.tools_merge_subtitle),
                testTag = "tool_card_merge_pdf",
                onClick = onMergePdf
            )
        }

        item {
            ToolFeatureCard(
                icon = Icons.Filled.ContentCut,
                iconBg = colors.splitBg,
                iconTint = colors.splitFg,
                title = stringResource(R.string.tools_split_title),
                subtitle = stringResource(R.string.tools_split_subtitle),
                testTag = "tool_card_split_pdf",
                onClick = onSplitPdf
            )
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ToolFeatureCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
