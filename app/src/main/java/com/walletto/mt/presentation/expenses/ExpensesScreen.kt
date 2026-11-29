package com.walletto.mt.presentation.expenses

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.ExpenseCategoryEntity
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.CategoryDonutChart
import com.walletto.mt.core.design.ColorPickerRow
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.IconCatalog
import com.walletto.mt.core.design.IconPickerRow
import com.walletto.mt.core.design.SectionHeader
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.localization.localizedPeriodLabel
import com.walletto.mt.presentation.WallettoUiState
import com.walletto.mt.presentation.dashboard.TransactionRowCard

@Composable
fun ExpensesScreen(
    state: WallettoUiState,
    onBack: () -> Unit,
    onAddExpense: () -> Unit,
    onSaveCategory: (ExpenseCategoryEntity) -> Unit,
    onDeleteCategory: (ExpenseCategoryEntity, Long?) -> Unit
) {
    val s = LocalAppStrings.current
    val hidden = state.preferences.hideBalances
    val snapshot = state.snapshot
    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }
    val expenseTxns = remember(state.transactions) {
        state.transactions.filter { it.type == TransactionType.EXPENSE }
    }

    var showCreateCat by remember { mutableStateOf(false) }
    var editingCat by remember { mutableStateOf<ExpenseCategoryEntity?>(null) }
    var deletingCat by remember { mutableStateOf<ExpenseCategoryEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = s.navExpenses,
            subtitle = s.expensesSubtitle,
            onBack = onBack,
            actions = {
                IconButton(onClick = onAddExpense, modifier = Modifier.testTag("add_expense_top_btn")) {
                    Icon(Icons.Filled.Add, contentDescription = s.addExpense, tint = WallettoColors.NegativeRed)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary KPI Card
            item {
                WallettoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(s.allTimeExpenses, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(snapshot.totalExpensesPaise, hidden = hidden, color = WallettoColors.NegativeRed, fontSize = 18.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(localizedPeriodLabel(state.selectedPeriod, s), style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(snapshot.periodExpensePaise, hidden = hidden, fontSize = 16.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(s.today, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(snapshot.dailyExpensePaise, hidden = hidden, fontSize = 16.sp)
                        }
                    }
                }
            }

            // Spending Distribution Chart
            item {
                WallettoCard {
                    Text("Spending Distribution (${state.selectedPeriod.label})", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(12.dp))
                    CategoryDonutChart(
                        items = snapshot.expenseBreakdown,
                        totalPaise = snapshot.periodExpensePaise,
                        hideBalances = hidden
                    )
                }
            }

            // Custom Expense Categories Management
            item {
                SectionHeader("Expense Categories", "+ New Category", onActionClick = { showCreateCat = true })
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.expenseCategories.forEach { cat ->
                        val catSpent = expenseTxns.filter { it.categoryId == cat.id }.sumOf { it.amountPaise }
                        val color = IconCatalog.colorFromHex(cat.colorHex)
                        WallettoCard(contentPadding = PaddingValues(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier.size(38.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(IconCatalog.iconForKey(cat.iconKey), contentDescription = cat.name, tint = color, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, style = MaterialTheme.typography.titleSmall)
                                    if (cat.description.isNotBlank()) {
                                        Text(cat.description, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText, maxLines = 1)
                                    }
                                }
                                AmountText(catSpent, hidden = hidden, fontSize = 13.sp, dropZeroDecimals = true)
                                IconButton(onClick = { editingCat = cat }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit category", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deletingCat = cat }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete category", tint = WallettoColors.NegativeRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Expense History
            item {
                SectionHeader("Expense History (${expenseTxns.size})")
            }
            if (expenseTxns.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.ReceiptLong,
                        title = "No Expenses Yet",
                        subtitle = "Record an expense to track category spending and budgets.",
                        actionLabel = "Add Expense",
                        onActionClick = onAddExpense
                    )
                }
            } else {
                items(expenseTxns, key = { it.id }) { tx ->
                    TransactionRowCard(
                        tx = tx,
                        walletName = walletMap[tx.walletId]?.name ?: "Wallet",
                        hidden = hidden,
                        onClick = {}
                    )
                }
            }
        }
    }

    if (showCreateCat || editingCat != null) {
        var name by remember(editingCat) { mutableStateOf(editingCat?.name ?: "") }
        var desc by remember(editingCat) { mutableStateOf(editingCat?.description ?: "") }
        var iconKey by remember(editingCat) { mutableStateOf(editingCat?.iconKey ?: "shopping") }
        var colorHex by remember(editingCat) { mutableStateOf(editingCat?.colorHex ?: "#EF5350") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreateCat = false; editingCat = null },
            title = { Text(if (editingCat == null) "New Expense Category" else "Edit Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("Category Name *") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                    IconPickerRow(iconKey) { iconKey = it }
                    ColorPickerRow(colorHex) { colorHex = it }
                    if (err != null) Text(err!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isBlank()) { err = "Name required."; return@Button }
                        onSaveCategory(
                            (editingCat ?: ExpenseCategoryEntity(name = name.trim(), sortOrder = state.expenseCategories.size)).copy(
                                name = name.trim(),
                                description = desc.trim(),
                                iconKey = iconKey,
                                colorHex = colorHex
                            )
                        )
                        showCreateCat = false
                        editingCat = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCreateCat = false; editingCat = null }) { Text("Cancel") } }
        )
    }

    deletingCat?.let { cat ->
        val fallback = state.expenseCategories.firstOrNull { it.id != cat.id }
        AlertDialog(
            onDismissRequest = { deletingCat = null },
            title = { Text("Delete '${cat.name}'?") },
            text = {
                Text(
                    if (fallback != null) "Any existing expenses in '${cat.name}' will be safely reassigned to '${fallback.name}'."
                    else "Cannot delete the last remaining category."
                )
            },
            confirmButton = {
                if (fallback != null) {
                    TextButton(onClick = {
                        onDeleteCategory(cat, fallback.id)
                        deletingCat = null
                    }) { Text("Reassign & Delete", color = WallettoColors.NegativeRed) }
                }
            },
            dismissButton = { TextButton(onClick = { deletingCat = null }) { Text("Cancel") } }
        )
    }
}
