package com.walletto.mt.presentation.income

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.walletto.mt.core.database.IncomeFolderEntity
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.ColorPickerRow
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.IconCatalog
import com.walletto.mt.core.design.IconPickerRow
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun IncomeFoldersScreen(
    state: WallettoUiState,
    onBack: () -> Unit,
    onOpenFolder: (Long) -> Unit,
    onSaveFolder: (IncomeFolderEntity) -> Unit,
    onMoveFolder: (IncomeFolderEntity, Int) -> Unit,
    onDeleteFolder: (IncomeFolderEntity) -> Unit
) {
    var editingFolder by remember { mutableStateOf<IncomeFolderEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingFolder by remember { mutableStateOf<IncomeFolderEntity?>(null) }

    val s = LocalAppStrings.current
    val hidden = state.preferences.hideBalances
    val summaries = state.snapshot.folderSummaries
    val totalEarnedAll = summaries.sumOf { it.totalEarningsPaise }
    val totalReceivedAll = summaries.sumOf { it.totalReceivedPaise }
    val totalPendingAll = summaries.sumOf { it.totalPendingPaise }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = s.incomeFolders,
            subtitle = s.incomeFoldersSubtitle,
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("add_income_folder_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Create Income Folder", tint = WallettoColors.PrimaryGreen)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                WallettoCard {
                    Text(s.allIncomeFoldersSummary, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(s.totalEarnings, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(totalEarnedAll, hidden = hidden, fontSize = 15.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s.received, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(totalReceivedAll, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 15.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(s.pending, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(totalPendingAll, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 15.sp)
                        }
                    }
                }
            }

            if (summaries.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.FolderSpecial,
                        title = "No Income Folders",
                        subtitle = "Create folders like Barber, Freelancing, Photography, Teaching, or Business.",
                        actionLabel = "Create Folder",
                        onActionClick = { showCreateDialog = true }
                    )
                }
            } else {
                itemsIndexed(summaries, key = { _, item -> item.folder.id }) { idx, item ->
                    val folder = item.folder
                    val color = IconCatalog.colorFromHex(folder.colorHex)
                    WallettoCard(onClick = { onOpenFolder(folder.id) }) {
                        if (!folder.coverImageUri.isNullOrBlank()) {
                            AsyncImage(
                                model = folder.coverImageUri,
                                contentDescription = "${folder.name} cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(color.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = IconCatalog.iconForKey(folder.iconKey),
                                    contentDescription = folder.name,
                                    tint = color,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(folder.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (item.overdueCount > 0) {
                                        StatusBadge("${item.overdueCount} Overdue", WallettoColors.NegativeRed)
                                    }
                                }
                                if (folder.description.isNotBlank()) {
                                    Text(folder.description, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText, maxLines = 1)
                                }
                            }
                            Row {
                                if (idx > 0) {
                                    IconButton(onClick = { onMoveFolder(folder, -1) }) {
                                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < summaries.lastIndex) {
                                    IconButton(onClick = { onMoveFolder(folder, 1) }) {
                                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { editingFolder = folder }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit Folder", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deletingFolder = folder }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Folder", tint = WallettoColors.NegativeRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Earned (${item.earningCount})", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(item.totalEarningsPaise, hidden = hidden, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Received", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(item.totalReceivedPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Pending", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(item.totalPendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingFolder != null) {
        IncomeFolderEditorDialog(
            existing = editingFolder,
            sortOrder = state.incomeFolders.size,
            onDismiss = {
                showCreateDialog = false
                editingFolder = null
            },
            onSave = { folder ->
                onSaveFolder(folder)
                showCreateDialog = false
                editingFolder = null
            }
        )
    }

    deletingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            title = { Text("Delete '${folder.name}'?") },
            text = { Text("Folders with existing earnings are protected until their records are removed.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFolder(folder)
                    deletingFolder = null
                }) { Text("Delete", color = WallettoColors.NegativeRed) }
            },
            dismissButton = { TextButton(onClick = { deletingFolder = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun IncomeFolderEditorDialog(
    existing: IncomeFolderEntity?,
    sortOrder: Int,
    onDismiss: () -> Unit,
    onSave: (IncomeFolderEntity) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: "barber") }
    var colorHex by remember { mutableStateOf(existing?.colorHex ?: "#00B04F") }
    var coverUri by remember { mutableStateOf(existing?.coverImageUri) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) coverUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Income Folder" else "Edit Income Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Folder Name (e.g. Barber) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("folder_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Icon", style = MaterialTheme.typography.labelMedium)
                IconPickerRow(iconKey, onSelect = { iconKey = it })
                Text("Color", style = MaterialTheme.typography.labelMedium)
                ColorPickerRow(colorHex, onSelect = { colorHex = it })
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Image, contentDescription = "Cover image")
                    Spacer(Modifier.width(8.dp))
                    Text(if (coverUri != null) "Cover Selected" else "Optional Cover Image")
                }
                if (error != null) Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) { error = "Folder name is required."; return@Button }
                    onSave(
                        (existing ?: IncomeFolderEntity(name = name.trim(), sortOrder = sortOrder)).copy(
                            name = name.trim(),
                            description = description.trim(),
                            iconKey = iconKey,
                            colorHex = colorHex,
                            coverImageUri = coverUri
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                modifier = Modifier.testTag("save_folder_btn")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
