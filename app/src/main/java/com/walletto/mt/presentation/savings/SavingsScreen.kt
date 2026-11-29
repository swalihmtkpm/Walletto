package com.walletto.mt.presentation.savings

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Savings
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.SavingsTransactionEntity
import com.walletto.mt.core.database.SavingsTxType
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.AnimatedEmeraldProgressBar
import com.walletto.mt.core.design.ColorPickerRow
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.IconCatalog
import com.walletto.mt.core.design.IconPickerRow
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.presentation.WallettoUiState
import com.walletto.mt.presentation.sheets.AddSavingsContributionSheet

@Composable
fun SavingsScreen(
    state: WallettoUiState,
    onCreateGoal: (SavingsGoalEntity, Long, Long?) -> Unit,
    onUpdateGoal: (SavingsGoalEntity) -> Unit,
    onDeleteGoal: (Long) -> Unit,
    onContribute: (goalId: Long, walletId: Long, amountPaise: Long, dateMillis: Long, desc: String) -> Unit,
    onWithdraw: (goalId: Long, walletId: Long, amountPaise: Long, dateMillis: Long, desc: String) -> Unit,
    onDeleteSavingsTx: (SavingsTransactionEntity) -> Unit
) {
    val s = LocalAppStrings.current
    val hidden = state.preferences.hideBalances
    val summaries = state.snapshot.savingsSummaries
    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }

    var showCreateGoal by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var deletingGoalId by remember { mutableStateOf<Long?>(null) }
    var activeTransferGoal by remember { mutableStateOf<Pair<Long, Boolean>?>(null) } // goalId to isWithdrawal

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.savingsGoals, style = MaterialTheme.typography.headlineSmall)
                Text(
                    s.savingsSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = WallettoThemeTokens.colors.secondaryText
                )
            }
            Button(
                onClick = { showCreateGoal = true },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("create_savings_goal_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = s.newGoal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.newGoal, style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val totalTarget = summaries.sumOf { it.goal.targetAmountPaise }
                val totalSaved = state.snapshot.totalSavingsPaise
                val overallPct = if (totalTarget > 0L) (totalSaved.toDouble() / totalTarget.toDouble()) * 100.0 else 0.0
                WallettoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(s.totalSavings.uppercase(), style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(totalSaved, hidden = hidden, color = WallettoColors.PrimaryGreen, fontSize = 24.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(s.totalTarget, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(totalTarget, hidden = hidden, fontSize = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    AnimatedEmeraldProgressBar(progress = (overallPct / 100.0).toFloat())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${String.format("%.1f", overallPct)}% of combined goals achieved across ${summaries.size} folder(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = WallettoThemeTokens.colors.secondaryText
                    )
                }
            }

            if (summaries.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Savings,
                        title = "Start Your First Savings Goal",
                        subtitle = "Create folders like New Laptop, Emergency Fund, Education, or Travel.",
                        actionLabel = "Create Savings Goal",
                        onActionClick = { showCreateGoal = true }
                    )
                }
            } else {
                items(summaries, key = { it.goal.id }) { s ->
                    val goal = s.goal
                    val color = IconCatalog.colorFromHex(goal.colorHex)
                    WallettoCard {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(IconCatalog.iconForKey(goal.iconKey), contentDescription = goal.name, tint = color, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                val meta = buildString {
                                    if (goal.targetDateMillis != null) append("Target: ${DateUtils.formatDate(goal.targetDateMillis)}")
                                    else append("Started ${DateUtils.formatShortDate(goal.startDateMillis)}")
                                    if (s.monthlyGrowthPaise != 0L) {
                                        append(" • This month: ${CurrencyFormatter.formatPaise(s.monthlyGrowthPaise, hidden, showSign = true, dropZeroDecimals = true)}")
                                    }
                                }
                                Text(meta, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                            }
                            StatusBadge("${String.format("%.0f", s.completionPercent)}%", color)
                            IconButton(onClick = { editingGoal = goal }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit Goal", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deletingGoalId = goal.id }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete Goal", tint = WallettoColors.NegativeRed, modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        AnimatedEmeraldProgressBar(progress = (s.completionPercent / 100.0).toFloat(), barColor = color)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Saved", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(s.currentSavedPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Remaining", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(s.remainingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Target", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(goal.targetAmountPaise, hidden = hidden, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { activeTransferGoal = goal.id to false },
                                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Add Money") }
                            OutlinedButton(
                                onClick = { activeTransferGoal = goal.id to true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Withdraw") }
                        }

                        if (s.transactions.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = WallettoThemeTokens.colors.border)
                            Spacer(Modifier.height(6.dp))
                            Text("Contribution History (${s.transactions.size})", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            s.transactions.take(4).forEach { tx ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${DateUtils.formatShortDate(tx.dateMillis)} • ${walletMap[tx.walletId]?.name ?: "Wallet"} • ${tx.type.lowercase().replaceFirstChar { it.uppercase() }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WallettoThemeTokens.colors.secondaryText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AmountText(
                                        amountPaise = if (tx.type == SavingsTxType.CONTRIBUTION) tx.amountPaise else -tx.amountPaise,
                                        hidden = hidden,
                                        color = if (tx.type == SavingsTxType.CONTRIBUTION) WallettoColors.PositiveGreen else WallettoColors.WarningAmber,
                                        fontSize = 12.sp,
                                        showSign = true,
                                        dropZeroDecimals = true
                                    )
                                    IconButton(onClick = { onDeleteSavingsTx(tx) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete entry", tint = WallettoThemeTokens.colors.secondaryText, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGoal || editingGoal != null) {
        SavingsGoalEditorDialog(
            state = state,
            existing = editingGoal,
            onDismiss = { showCreateGoal = false; editingGoal = null },
            onSaveNew = { goal, initialContrib, walletId ->
                onCreateGoal(goal, initialContrib, walletId)
                showCreateGoal = false
            },
            onSaveEdit = { goal ->
                onUpdateGoal(goal)
                editingGoal = null
            }
        )
    }

    activeTransferGoal?.let { (goalId, isWithdrawal) ->
        AddSavingsContributionSheet(
            state = state,
            preselectedGoalId = goalId,
            isWithdrawal = isWithdrawal,
            onDismiss = { activeTransferGoal = null },
            onSubmit = { gId, wId, amt, date, desc ->
                if (isWithdrawal) onWithdraw(gId, wId, amt, date, desc)
                else onContribute(gId, wId, amt, date, desc)
            }
        )
    }

    deletingGoalId?.let { gId ->
        AlertDialog(
            onDismissRequest = { deletingGoalId = null },
            title = { Text("Delete Savings Goal?") },
            text = { Text("This removes the goal and reverses all linked savings transfers back to their source wallets.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteGoal(gId)
                    deletingGoalId = null
                }) { Text("Delete", color = WallettoColors.NegativeRed) }
            },
            dismissButton = { TextButton(onClick = { deletingGoalId = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SavingsGoalEditorDialog(
    state: WallettoUiState,
    existing: SavingsGoalEntity?,
    onDismiss: () -> Unit,
    onSaveNew: (SavingsGoalEntity, Long, Long?) -> Unit,
    onSaveEdit: (SavingsGoalEntity) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var targetText by remember { mutableStateOf(existing?.let { CurrencyFormatter.paiseToEditableRupees(it.targetAmountPaise) } ?: "") }
    var initialContribText by remember { mutableStateOf("") }
    var sourceWalletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id) }
    var startDateMillis by remember { mutableLongStateOf(existing?.startDateMillis ?: System.currentTimeMillis()) }
    var targetDateMillis by remember { mutableStateOf(existing?.targetDateMillis) }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: "laptop") }
    var colorHex by remember { mutableStateOf(existing?.colorHex ?: "#00B04F") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Savings Goal" else "Edit Savings Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; error = null }, label = { Text("Goal Name (e.g. New Laptop) *") }, singleLine = true)
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it; error = null },
                    label = { Text("Target Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                if (existing == null) {
                    OutlinedTextField(
                        value = initialContribText,
                        onValueChange = { initialContribText = it },
                        label = { Text("Initial Contribution from Wallet (₹, optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    if (initialContribText.isNotBlank()) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.wallets.forEach { w ->
                                FilterChip(selected = sourceWalletId == w.id, onClick = { sourceWalletId = w.id }, label = { Text(w.name) })
                            }
                        }
                    }
                }
                DatePickerFieldButton("Target Date", targetDateMillis, onDateSelected = { targetDateMillis = it }, allowClear = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                IconPickerRow(iconKey) { iconKey = it }
                ColorPickerRow(colorHex) { colorHex = it }
                if (error != null) Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = CurrencyFormatter.parseRupeesToPaise(targetText)
                    if (name.isBlank()) { error = "Goal name required."; return@Button }
                    if (target == null || target <= 0L) { error = "Enter valid target amount."; return@Button }
                    if (existing == null) {
                        val initContrib = if (initialContribText.isBlank()) 0L else {
                            CurrencyFormatter.parseRupeesToPaise(initialContribText) ?: run {
                                error = "Invalid initial contribution."
                                return@Button
                            }
                        }
                        onSaveNew(
                            SavingsGoalEntity(
                                name = name.trim(),
                                targetAmountPaise = target,
                                startDateMillis = startDateMillis,
                                targetDateMillis = targetDateMillis,
                                iconKey = iconKey,
                                colorHex = colorHex,
                                description = desc.trim(),
                                sortOrder = state.snapshot.savingsSummaries.size
                            ),
                            initContrib,
                            sourceWalletId
                        )
                    } else {
                        onSaveEdit(
                            existing.copy(
                                name = name.trim(),
                                targetAmountPaise = target,
                                targetDateMillis = targetDateMillis,
                                iconKey = iconKey,
                                colorHex = colorHex,
                                description = desc.trim()
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
