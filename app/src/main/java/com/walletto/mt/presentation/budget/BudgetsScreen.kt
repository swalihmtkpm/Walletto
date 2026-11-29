package com.walletto.mt.presentation.budget

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.BudgetEntity
import com.walletto.mt.core.database.BudgetPeriod
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.AnimatedEmeraldProgressBar
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateFilterPeriod
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun BudgetsScreen(
    state: WallettoUiState,
    onBack: () -> Unit,
    onSaveBudget: (BudgetEntity) -> Unit,
    onDeleteBudget: (Long) -> Unit
) {
    val s = LocalAppStrings.current
    val hidden = state.preferences.hideBalances
    var showCreate by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = s.navBudgets,
            subtitle = s.budgetsSubtitle,
            onBack = onBack,
            actions = {
                IconButton(onClick = { showCreate = true }, modifier = Modifier.testTag("add_budget_btn")) {
                    Icon(Icons.Filled.Add, contentDescription = s.createBudget, tint = WallettoColors.PrimaryGreen)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.snapshot.budgetSummaries.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.PieChart,
                        title = s.noBudgetsConfigured,
                        subtitle = s.budgetsSubtitle,
                        actionLabel = s.createBudget,
                        onActionClick = { showCreate = true }
                    )
                }
            } else {
                items(state.snapshot.budgetSummaries, key = { it.budget.id }) { item ->
                    val statusColor = when {
                        item.usagePercent >= 100.0 -> WallettoColors.NegativeRed
                        item.usagePercent >= 75.0 -> WallettoColors.WarningAmber
                        else -> WallettoColors.PrimaryGreen
                    }
                    WallettoCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.budget.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${item.categoryName} • ${item.budget.periodType} (${DateUtils.formatShortDate(item.budget.startDateMillis)} – ${DateUtils.formatShortDate(item.budget.endDateMillis)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WallettoThemeTokens.colors.secondaryText
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                item.highestTriggeredThreshold?.let { t ->
                                    StatusBadge("$t% Alert", statusColor)
                                }
                                IconButton(onClick = { onDeleteBudget(item.budget.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Budget", tint = WallettoColors.NegativeRed)
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        AnimatedEmeraldProgressBar(progress = (item.usagePercent / 100.0).toFloat(), barColor = statusColor)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Spent", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(item.spentPaise, hidden = hidden, color = statusColor, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Remaining", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(item.remainingPaise, hidden = hidden, color = if (item.remainingPaise < 0) WallettoColors.NegativeRed else WallettoColors.PositiveGreen, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Budget (${String.format("%.0f", item.usagePercent)}%)", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(item.budget.amountPaise, hidden = hidden, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Alert Thresholds: ${item.budget.alertThresholdsCsv}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = WallettoThemeTokens.colors.secondaryText
                        )
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var selectedCatId by remember { mutableStateOf<Long?>(null) }
        var periodType by remember { mutableStateOf(BudgetPeriod.MONTHLY) }
        var startMillis by remember { mutableLongStateOf(DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH).startMillis) }
        var endMillis by remember { mutableLongStateOf(DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH).endMillis) }
        var thresholdsCsv by remember { mutableStateOf("50,75,90,100") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("Budget Name (e.g. Food Budget) *") }, singleLine = true)
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; err = null },
                        label = { Text("Limit Amount (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Text("Period", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(BudgetPeriod.MONTHLY, BudgetPeriod.WEEKLY, BudgetPeriod.CUSTOM).forEach { p ->
                            FilterChip(
                                selected = periodType == p,
                                onClick = {
                                    periodType = p
                                    val r = when (p) {
                                        BudgetPeriod.WEEKLY -> DateUtils.rangeForPeriod(DateFilterPeriod.THIS_WEEK)
                                        else -> DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH)
                                    }
                                    startMillis = r.startMillis
                                    endMillis = r.endMillis
                                },
                                label = { Text(p) }
                            )
                        }
                    }
                    if (periodType == BudgetPeriod.CUSTOM) {
                        DatePickerFieldButton("Start Date", startMillis, onDateSelected = { if (it != null) startMillis = it })
                        DatePickerFieldButton("End Date", endMillis, onDateSelected = { if (it != null) endMillis = it })
                    }
                    Text("Category Scope", style = MaterialTheme.typography.labelSmall)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = selectedCatId == null, onClick = { selectedCatId = null }, label = { Text("All Expenses") })
                        state.expenseCategories.forEach { c ->
                            FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.name) })
                        }
                    }
                    OutlinedTextField(
                        value = thresholdsCsv,
                        onValueChange = { thresholdsCsv = it },
                        label = { Text("Alert Thresholds % (comma separated)") },
                        singleLine = true
                    )
                    if (err != null) Text(err!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                        if (name.isBlank()) { err = "Enter a budget name."; return@Button }
                        if (paise == null || paise <= 0L) { err = "Enter a valid budget limit."; return@Button }
                        onSaveBudget(
                            BudgetEntity(
                                name = name.trim(),
                                categoryId = selectedCatId,
                                amountPaise = paise,
                                periodType = periodType,
                                startDateMillis = minOf(startMillis, endMillis),
                                endDateMillis = maxOf(startMillis, endMillis),
                                alertThresholdsCsv = thresholdsCsv.ifBlank { "50,75,90,100" }
                            )
                        )
                        showCreate = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}
