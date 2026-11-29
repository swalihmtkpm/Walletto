package com.walletto.mt.presentation.cashsources

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.CashSourceEntity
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
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun CashSourcesScreen(
    state: WallettoUiState,
    onBack: () -> Unit,
    onOpenSource: (Long) -> Unit,
    onOpenPaymentCalendar: () -> Unit,
    onSaveSource: (CashSourceEntity) -> Unit,
    onMoveSource: (CashSourceEntity, Int) -> Unit,
    onDeleteSource: (CashSourceEntity) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<CashSourceEntity?>(null) }
    var deletingSource by remember { mutableStateOf<CashSourceEntity?>(null) }

    val hidden = state.preferences.hideBalances
    val summaries = state.snapshot.cashSourceSummaries

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = "Cash Sources",
            subtitle = "Dedicated client, student & service earnings",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = onOpenPaymentCalendar,
                    modifier = Modifier.testTag("cash_sources_calendar_btn")
                ) {
                    Icon(
                        Icons.Filled.CalendarMonth,
                        contentDescription = "Expected Payment Calendar",
                        tint = WallettoThemeTokens.colors.secondaryText
                    )
                }
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("add_cash_source_btn")
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = "Create Cash Source",
                        tint = WallettoColors.PrimaryGreen
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Consolidated Cash Sources KPI Summary
            item {
                WallettoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CASH SOURCES SUMMARY",
                            style = MaterialTheme.typography.labelSmall,
                            color = WallettoThemeTokens.colors.secondaryText
                        )
                        StatusBadge(
                            label = "${summaries.size} SOURCES",
                            color = WallettoColors.PrimaryGreen
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Total Earnings", style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(state.snapshot.totalCashSourcesEarnedPaise, hidden = hidden, fontSize = 15.sp, dropZeroDecimals = true)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Received", style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(state.snapshot.totalCashSourcesReceivedPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 15.sp, dropZeroDecimals = true)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Pending", style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(state.snapshot.totalCashSourcesPendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 15.sp, dropZeroDecimals = true)
                        }
                    }
                    if (state.snapshot.totalCashSourcesOverduePaise > 0L) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = WallettoThemeTokens.colors.border.copy(alpha = 0.5f))
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Overdue Pending Earnings", style = MaterialTheme.typography.bodySmall, color = WallettoColors.NegativeRed)
                            AmountText(state.snapshot.totalCashSourcesOverduePaise, hidden = hidden, color = WallettoColors.NegativeRed, fontSize = 14.sp, dropZeroDecimals = true)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("create_cash_source_cta")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Source")
                        }
                        OutlinedButton(
                            onClick = onOpenPaymentCalendar,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("open_expected_calendar_cta")
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Calendar")
                        }
                    }
                }
            }

            if (summaries.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.WorkOutline,
                        title = "Create Your First Cash Source",
                        subtitle = "Track earnings from Teaching, Freelancing, Barber, Designing, Photography, Business, or any custom source — with pending & partial payments.",
                        actionLabel = "Create Cash Source",
                        onActionClick = { showCreateDialog = true }
                    )
                }
            } else {
                itemsIndexed(summaries, key = { _, item -> item.source.id }) { idx, item ->
                    val source = item.source
                    val accent = IconCatalog.colorFromHex(source.colorHex)
                    WallettoCard(
                        onClick = { onOpenSource(source.id) },
                        modifier = Modifier.testTag("cash_source_card_${source.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = IconCatalog.iconForKey(source.iconKey),
                                    contentDescription = source.name,
                                    tint = accent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = source.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.overdueCount > 0) {
                                        StatusBadge("${item.overdueCount} OVERDUE", WallettoColors.NegativeRed)
                                    }
                                }
                                Text(
                                    text = source.description.ifBlank { "${item.recordCount} earning record(s)" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WallettoThemeTokens.colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = { onMoveSource(source, -1) },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveSource(source, 1) },
                                    enabled = idx < summaries.lastIndex
                                ) {
                                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Total", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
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

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = WallettoThemeTokens.colors.border.copy(alpha = 0.45f))
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.recordCount} records • This month: ",
                                style = MaterialTheme.typography.labelSmall,
                                color = WallettoThemeTokens.colors.secondaryText
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AmountText(item.monthlyEarningsPaise, hidden = hidden, fontSize = 12.sp, color = accent, dropZeroDecimals = true)
                                Spacer(Modifier.width(8.dp))
                                IconButton(onClick = { editingSource = source }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit Source", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deletingSource = source }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Source", tint = WallettoColors.NegativeRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingSource != null) {
        CashSourceEditorDialog(
            existing = editingSource,
            sortOrder = state.cashSources.size,
            onDismiss = {
                showCreateDialog = false
                editingSource = null
            },
            onSave = { source ->
                onSaveSource(source)
                showCreateDialog = false
                editingSource = null
            }
        )
    }

    deletingSource?.let { src ->
        AlertDialog(
            onDismissRequest = { deletingSource = null },
            title = { Text("Delete '${src.name}'?") },
            text = { Text("Sources with existing earnings are protected until their records are deleted first.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSource(src)
                    deletingSource = null
                }) { Text("Delete", color = WallettoColors.NegativeRed) }
            },
            dismissButton = {
                TextButton(onClick = { deletingSource = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CashSourceEditorDialog(
    existing: CashSourceEntity?,
    sortOrder: Int,
    onDismiss: () -> Unit,
    onSave: (CashSourceEntity) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: "teaching") }
    var colorHex by remember { mutableStateOf(existing?.colorHex ?: "#00B04F") }
    var error by remember { mutableStateOf<String?>(null) }

    val quickExamples = remember {
        listOf(
            "Teaching" to "teaching",
            "Freelancing" to "laptop",
            "Barber" to "barber",
            "Designing" to "design",
            "Photography" to "camera",
            "Business" to "business"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Cash Source" else "Edit Cash Source") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existing == null) {
                    Text("Quick Suggestions (or type any custom name)", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickExamples.forEach { (label, icon) ->
                            FilterChip(
                                selected = name.equals(label, ignoreCase = true),
                                onClick = {
                                    name = label
                                    iconKey = icon
                                    error = null
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Source Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cash_source_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Custom Icon", style = MaterialTheme.typography.labelMedium)
                IconPickerRow(iconKey, onSelect = { iconKey = it })
                Text("Custom Color", style = MaterialTheme.typography.labelMedium)
                ColorPickerRow(colorHex, onSelect = { colorHex = it })
                if (error != null) {
                    Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Cash source name is required."
                        return@Button
                    }
                    onSave(
                        (existing ?: CashSourceEntity(name = name.trim(), sortOrder = sortOrder)).copy(
                            name = name.trim(),
                            description = description.trim(),
                            iconKey = iconKey,
                            colorHex = colorHex
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                modifier = Modifier.testTag("save_cash_source_btn")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
