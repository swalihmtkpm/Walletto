package com.walletto.mt.presentation.transactions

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.presentation.WallettoUiState
import com.walletto.mt.presentation.dashboard.TransactionRowCard

@Composable
fun TransactionsScreen(
    state: WallettoUiState,
    onUpdateTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (TransactionEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<String?>(null) }
    var selectedWalletId by remember { mutableStateOf<Long?>(null) }
    var sortByAmountDesc by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var deletingTx by remember { mutableStateOf<TransactionEntity?>(null) }

    val s = LocalAppStrings.current
    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }

    val filtered = remember(state.transactions, searchQuery, selectedType, selectedWalletId, sortByAmountDesc) {
        val base = state.transactions.filter { tx ->
            val matchesQuery = searchQuery.isBlank() ||
                tx.description.contains(searchQuery, ignoreCase = true) ||
                tx.relatedPerson.contains(searchQuery, ignoreCase = true) ||
                tx.notes.contains(searchQuery, ignoreCase = true) ||
                tx.type.contains(searchQuery, ignoreCase = true)
            val matchesType = selectedType == null || tx.type == selectedType
            val matchesWallet = selectedWalletId == null || tx.walletId == selectedWalletId || tx.targetWalletId == selectedWalletId
            matchesQuery && matchesType && matchesWallet
        }
        if (sortByAmountDesc) base.sortedByDescending { it.amountPaise }
        else base.sortedByDescending { it.dateMillis }
    }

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
            Column {
                Text(s.navTransactions, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${filtered.size} ${s.recordedOperationsSuffix}",
                    style = MaterialTheme.typography.bodySmall,
                    color = WallettoThemeTokens.colors.secondaryText
                )
            }
            FilterChip(
                selected = sortByAmountDesc,
                onClick = { sortByAmountDesc = !sortByAmountDesc },
                label = { Text(if (sortByAmountDesc) s.highestAmount else s.latest) },
                leadingIcon = { Icon(Icons.Filled.Sort, contentDescription = "Sort") }
            )
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(s.searchTransactionsHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = s.search) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("transactions_search_input")
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val typeFilters = listOf(
                null to s.all,
                TransactionType.INCOME_RECEIVED to s.navIncome,
                TransactionType.EXPENSE to s.navExpenses,
                TransactionType.WALLET_TRANSFER to s.transferMoney,
                TransactionType.LENDING_GIVEN to s.lent,
                TransactionType.BORROWING_RECEIVED to s.borrowed,
                TransactionType.SAVINGS_CONTRIBUTION to s.navSavings
            )
            typeFilters.forEach { (type, label) ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { selectedType = type },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = WallettoColors.PrimaryGreen,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        if (state.wallets.size > 1) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedWalletId == null,
                    onClick = { selectedWalletId = null },
                    label = { Text(s.allWallets) }
                )
                state.wallets.forEach { w ->
                    FilterChip(
                        selected = selectedWalletId == w.id,
                        onClick = { selectedWalletId = w.id },
                        label = { Text(w.name) }
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Filled.SwapHoriz,
                title = "No Matching Transactions",
                subtitle = "Try clearing filters or record a new financial operation with +."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { tx ->
                    TransactionRowCard(
                        tx = tx,
                        walletName = walletMap[tx.walletId]?.name ?: "Wallet",
                        hidden = state.preferences.hideBalances,
                        onClick = { editingTx = tx }
                    )
                }
            }
        }
    }

    editingTx?.let { tx ->
        var desc by remember(tx.id) { mutableStateOf(tx.description) }
        var person by remember(tx.id) { mutableStateOf(tx.relatedPerson) }
        var amountText by remember(tx.id) { mutableStateOf(CurrencyFormatter.paiseToEditableRupees(tx.amountPaise)) }
        var notes by remember(tx.id) { mutableStateOf(tx.notes) }
        var dateMillis by remember(tx.id) { mutableStateOf(tx.dateMillis) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingTx = null },
            title = { Text("Edit Transaction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Type: ${tx.type.replace("_", " ")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = WallettoColors.PrimaryGreen
                    )
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; error = null },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = person, onValueChange = { person = it }, label = { Text("Related Person") }, singleLine = true)
                    DatePickerFieldButton("Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                    if (error != null) Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (paise == null || paise <= 0L) {
                        error = "Enter a valid positive amount."
                        return@TextButton
                    }
                    onUpdateTransaction(
                        tx.copy(
                            description = desc.trim(),
                            relatedPerson = person.trim(),
                            amountPaise = paise,
                            dateMillis = dateMillis,
                            notes = notes.trim()
                        )
                    )
                    editingTx = null
                }) { Text("Save", color = WallettoColors.PrimaryGreen) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        deletingTx = tx
                        editingTx = null
                    }) { Text("Delete", color = WallettoColors.NegativeRed) }
                    TextButton(onClick = { editingTx = null }) { Text("Cancel") }
                }
            }
        )
    }

    deletingTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { deletingTx = null },
            title = { Text("Delete Transaction?") },
            text = {
                Text("Deleting this record will atomically recalculate all affected wallet balances, savings, debts, and earnings.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteTransaction(tx)
                    deletingTx = null
                }) { Text("Delete", color = WallettoColors.NegativeRed) }
            },
            dismissButton = {
                TextButton(onClick = { deletingTx = null }) { Text("Cancel") }
            }
        )
    }
}
