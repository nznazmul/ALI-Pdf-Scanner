package com.example.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.core.UriFileOps
import com.example.data.PdfDocumentItem
import com.example.ui.theme.AppThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileActionsSheet(
    item: PdfDocumentItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDetails: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${Formatters.formatFileSize(item.sizeBytes)} · ${Formatters.formatDate(item.lastModifiedMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(4.dp))

            SheetActionRow(
                icon = Icons.Outlined.Share,
                label = stringResource(R.string.action_share),
                testTag = "sheet_share",
                onClick = {
                    onDismiss()
                    onShare()
                }
            )
            SheetActionRow(
                icon = if (item.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                label = if (item.isFavorite) {
                    stringResource(R.string.action_remove_favorite)
                } else {
                    stringResource(R.string.action_add_favorite)
                },
                testTag = "sheet_favorite",
                onClick = {
                    onDismiss()
                    onToggleFavorite()
                }
            )
            SheetActionRow(
                icon = Icons.Outlined.DriveFileRenameOutline,
                label = stringResource(R.string.action_rename),
                enabled = item.canRename,
                subtitle = if (!item.canRename) stringResource(R.string.rename_unsupported) else null,
                testTag = "sheet_rename",
                onClick = {
                    onDismiss()
                    onRename()
                }
            )
            SheetActionRow(
                icon = Icons.Outlined.Info,
                label = stringResource(R.string.action_details),
                testTag = "sheet_details",
                onClick = {
                    onDismiss()
                    onDetails()
                }
            )
            SheetActionRow(
                icon = Icons.Outlined.Delete,
                label = stringResource(R.string.action_delete),
                enabled = item.canDelete,
                isDestructive = true,
                subtitle = if (!item.canDelete) stringResource(R.string.delete_unsupported) else null,
                testTag = "sheet_delete",
                onClick = {
                    onDismiss()
                    onDelete()
                }
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    subtitle: String? = null
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = tint
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
fun RenameDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val initialBase = remember(currentName) {
        if (currentName.endsWith(".pdf", ignoreCase = true)) {
            currentName.dropLast(4)
        } else {
            currentName
        }
    }
    var text by remember(currentName) { mutableStateOf(initialBase) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        errorRes = null
                    },
                    label = { Text(stringResource(R.string.rename_label)) },
                    suffix = { Text(".pdf") },
                    singleLine = true,
                    isError = errorRes != null,
                    supportingText = {
                        errorRes?.let { Text(stringResource(it)) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = text.trim()
                    when {
                        trimmed.isEmpty() -> errorRes = R.string.rename_empty_error
                        UriFileOps.hasInvalidFileNameChars(trimmed) -> errorRes = R.string.rename_invalid_chars
                        else -> {
                            onConfirm("$trimmed.pdf")
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("rename_confirm_button")
            ) {
                Text(stringResource(R.string.action_confirm))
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
fun DeleteConfirmDialog(
    displayName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title)) },
        text = { Text(stringResource(R.string.delete_message, displayName)) },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("delete_confirm_button")
            ) {
                Text(stringResource(R.string.action_delete))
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
fun FileDetailsDialog(
    item: PdfDocumentItem,
    onDismiss: () -> Unit
) {
    val sourceLabel = when {
        item.isAppManaged -> stringResource(R.string.details_source_library)
        item.uriString.startsWith("content://") -> stringResource(R.string.details_source_content)
        else -> stringResource(R.string.details_source_device)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.details_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailRow(stringResource(R.string.details_name), item.displayName)
                DetailRow(stringResource(R.string.details_size), Formatters.formatFileSize(item.sizeBytes))
                DetailRow(stringResource(R.string.details_modified), Formatters.formatDateTime(item.lastModifiedMs))
                DetailRow(
                    stringResource(R.string.details_pages),
                    when (item.pageCount) {
                        0 -> stringResource(R.string.label_unknown)
                        1 -> stringResource(R.string.label_single_page)
                        else -> stringResource(R.string.label_pages_count, item.pageCount)
                    }
                )
                DetailRow(
                    stringResource(R.string.details_password),
                    if (item.isPasswordProtected) stringResource(R.string.label_yes) else stringResource(R.string.label_no)
                )
                DetailRow(stringResource(R.string.details_location), sourceLabel)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_ok))
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun StorageRationaleDialog(
    isAndroid11OrAbove: Boolean,
    onConfirm: () -> Unit,
    onUsePicker: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.permission_rationale_title)) },
        text = {
            Text(
                text = if (isAndroid11OrAbove) {
                    stringResource(R.string.permission_rationale_message)
                } else {
                    stringResource(R.string.permission_legacy_message)
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("rationale_confirm_button")
            ) {
                Text(
                    if (isAndroid11OrAbove) {
                        stringResource(R.string.permission_rationale_confirm)
                    } else {
                        stringResource(R.string.action_grant_access)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onUsePicker,
                modifier = Modifier.testTag("rationale_picker_button")
            ) {
                Text(stringResource(R.string.permission_rationale_dismiss))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    themeMode: AppThemeMode,
    currentLanguageTag: String, // "", "en", or "bn"
    hasFullStorageAccess: Boolean,
    isPrivacyOptionsRequired: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onLanguageChange: (String) -> Unit,
    onManageStorage: () -> Unit,
    onReplayTour: () -> Unit,
    onOpenPrivacyOptions: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenAbout: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Appearance selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_appearance),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                val themeOptions = listOf(
                    AppThemeMode.SYSTEM to R.string.theme_system,
                    AppThemeMode.LIGHT to R.string.theme_light,
                    AppThemeMode.DARK to R.string.theme_dark
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    themeOptions.forEachIndexed { index, (mode, labelRes) ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, themeOptions.size),
                            modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Per-app Language selector (AppCompat)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                val langOptions = listOf(
                    "" to R.string.lang_system,
                    "en" to R.string.lang_english,
                    "bn" to R.string.lang_bengali
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    langOptions.forEachIndexed { index, (tag, labelRes) ->
                        SegmentedButton(
                            selected = currentLanguageTag == tag,
                            onClick = { onLanguageChange(tag) },
                            shape = SegmentedButtonDefaults.itemShape(index, langOptions.size),
                            modifier = Modifier.testTag("lang_${tag.ifEmpty { "system" }}")
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Storage access row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_storage),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (hasFullStorageAccess) {
                            stringResource(R.string.permission_granted_label)
                        } else {
                            stringResource(R.string.permission_limited_label)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onManageStorage()
                    },
                    modifier = Modifier.testTag("settings_manage_storage")
                ) {
                    Text(stringResource(R.string.settings_manage_storage))
                }
            }

            if (isPrivacyOptionsRequired) {
                SettingsNavRow(
                    icon = Icons.Outlined.PrivacyTip,
                    title = stringResource(R.string.settings_ad_privacy),
                    subtitle = stringResource(R.string.settings_ad_privacy_subtitle),
                    testTag = "settings_ad_privacy",
                    onClick = {
                        onDismiss()
                        onOpenPrivacyOptions()
                    }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = stringResource(R.string.settings_legal_section),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SettingsNavRow(
                icon = Icons.Outlined.Policy,
                title = stringResource(R.string.menu_privacy_policy),
                testTag = "settings_privacy_policy",
                onClick = {
                    onDismiss()
                    onOpenPrivacyPolicy()
                }
            )
            SettingsNavRow(
                icon = Icons.Outlined.Description,
                title = stringResource(R.string.menu_terms_conditions),
                testTag = "settings_terms",
                onClick = {
                    onDismiss()
                    onOpenTerms()
                }
            )
            SettingsNavRow(
                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                title = stringResource(R.string.settings_replay_tour),
                subtitle = stringResource(R.string.settings_replay_tour_subtitle),
                testTag = "settings_replay_tour",
                onClick = {
                    onDismiss()
                    onReplayTour()
                }
            )
            SettingsNavRow(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.menu_about),
                testTag = "settings_about",
                onClick = {
                    onDismiss()
                    onOpenAbout()
                }
            )
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    testTag: String,
    onClick: () -> Unit,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsSheet(
    onOpenMerge: () -> Unit,
    onOpenSplit: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.tools_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            SettingsNavRow(
                icon = Icons.AutoMirrored.Filled.MergeType,
                title = stringResource(R.string.merge_title),
                subtitle = stringResource(R.string.tools_merge_subtitle),
                testTag = "tools_merge_option",
                onClick = {
                    onDismiss()
                    onOpenMerge()
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsNavRow(
                icon = Icons.Filled.ContentCut,
                title = stringResource(R.string.tools_split_title),
                subtitle = stringResource(R.string.tools_split_subtitle),
                testTag = "tools_split_option",
                onClick = {
                    onDismiss()
                    onOpenSplit()
                }
            )
        }
    }
}

@Composable
fun OfflinePromptDialog(
    onTurnOnInternet: () -> Unit,
    onContinueOffline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onContinueOffline,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.WifiOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.offline_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(R.string.offline_dialog_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onTurnOnInternet,
                modifier = Modifier.testTag("offline_turn_on_button")
            ) {
                Text(stringResource(R.string.offline_action_turn_on))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onContinueOffline,
                modifier = Modifier.testTag("offline_continue_button")
            ) {
                Text(stringResource(R.string.offline_action_continue))
            }
        }
    )
}

