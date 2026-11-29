package com.walletto.mt.presentation.debts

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.AnimatedEmeraldProgressBar
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.domain.calculator.BorrowingSummaryItem
import com.walletto.mt.domain.calculator.LendingSummaryItem
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun DebtsScreen(
    state: WallettoUiState,
    onAddLendingClick: () -> Unit,
    onAddBorrowingClick: () -> Unit,
    onRecordLendingRepayment: (lendingId: Long, walletId: Long, amountPaise: Long, dateMillis: Long, notes: String) -> Unit,
    onRecordBorrowingRepayment: (borrowingId: Long, walletId: Long, amountPaise: Long, dateMillis: Long, notes: String) -> Unit,
    onDeleteLending: (Long) -> Unit,
    onDeleteBorrowing: (Long) -> Unit
) {
    val s = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Money I Lent, 1 = Money I Borrowed
    val hidden = state.preferences.hideBalances
    val snapshot = state.snapshot
    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }

    var repayingLending by remember { mutableStateOf<LendingSummaryItem?>(null) }
    var repayingBorrowing by remember { mutableStateOf<BorrowingSummaryItem?>(null) }
    var deletingLendingId by remember { mutableStateOf<Long?>(null) }
    var deletingBorrowingId by remember { mutableStateOf<Long?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.lendingAndBorrowing, style = MaterialTheme.typography.headlineSmall)
                Text(
                    s.debtsSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = WallettoThemeTokens.colors.secondaryText
                )
            }
            Button(
                onClick = { if (selectedTab == 0) onAddLendingClick() else onAddBorrowingClick() },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("add_debt_top_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (selectedTab == 0) s.lent else s.borrowed, style = MaterialTheme.typography.labelMedium)
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = WallettoColors.PrimaryGreen,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = WallettoColors.PrimaryGreen
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("${s.moneyILent} (${snapshot.lendingItems.size})") },
                modifier = Modifier.testTag("tab_money_lent")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("${s.moneyIBorrowed} (${snapshot.borrowingItems.size})") },
                modifier = Modifier.testTag("tab_money_borrowed")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedTab == 0) {
                // Lending Dashboard
                item {
                    val totalReceived = snapshot.lendingItems.sumOf { it.receivedBackPaise }
                    val uniquePeople = snapshot.lendingItems.map { it.lending.personName.lowercase() }.distinct().size
                    WallettoCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(s.totalLent, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(snapshot.totalMoneyLentPaise, hidden = hidden, fontSize = 18.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Received Back", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(totalReceived, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 16.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Receivable", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(snapshot.outstandingReceivablesPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 16.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "Overdue: ${CurrencyFormatter.formatPaise(snapshot.overdueLendingPaise, hidden, dropZeroDecimals = true)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (snapshot.overdueLendingPaise > 0) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText
                            )
                            Text(
                                "People: $uniquePeople",
                                style = MaterialTheme.typography.bodySmall,
                                color = WallettoThemeTokens.colors.secondaryText
                            )
                        }
                    }
                }

                if (snapshot.lendingItems.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.CallMade,
                            title = "No Money Lent Recorded",
                            subtitle = "Track loans given to friends or contacts with partial repayments & due reminders.",
                            actionLabel = "Record Lending",
                            onActionClick = onAddLendingClick
                        )
                    }
                } else {
                    items(snapshot.lendingItems, key = { it.lending.id }) { item ->
                        val statusColor = when {
                            item.isSettled -> WallettoColors.PositiveGreen
                            item.isOverdue -> WallettoColors.NegativeRed
                            else -> WallettoColors.WarningAmber
                        }
                        val statusText = when {
                            item.isSettled -> "SETTLED"
                            item.isOverdue -> "OVERDUE"
                            else -> "ACTIVE"
                        }
                        WallettoCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.lending.personName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (item.lending.description.isNotBlank()) {
                                        Text(item.lending.description, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                                    }
                                    Text(
                                        buildString {
                                            append("Lent: ${DateUtils.formatDate(item.lending.lendingDateMillis)}")
                                            item.lending.expectedReturnDateMillis?.let { append(" • Due: ${DateUtils.formatDate(it)}") }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.isOverdue) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText
                                    )
                                }
                                StatusBadge(statusText, statusColor)
                            }
                            Spacer(Modifier.height(10.dp))
                            val pct = if (item.lending.amountPaise > 0) item.receivedBackPaise.toFloat() / item.lending.amountPaise.toFloat() else 0f
                            AnimatedEmeraldProgressBar(progress = pct, barColor = statusColor, height = 6.dp)
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Lent: ${CurrencyFormatter.formatPaise(item.lending.amountPaise, hidden, dropZeroDecimals = true)}", style = MaterialTheme.typography.bodySmall)
                                Text("Back: ${CurrencyFormatter.formatPaise(item.receivedBackPaise, hidden, dropZeroDecimals = true)}", style = MaterialTheme.typography.bodySmall, color = WallettoColors.PositiveGreen)
                                Text("Left: ${CurrencyFormatter.formatPaise(item.remainingPaise, hidden, dropZeroDecimals = true)}", style = MaterialTheme.typography.bodySmall, color = statusColor)
                            }
                            if (item.repayments.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(color = WallettoThemeTokens.colors.border)
                                Spacer(Modifier.height(4.dp))
                                item.repayments.forEach { rep ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${DateUtils.formatShortDate(rep.dateMillis)} • ${walletMap[rep.walletId]?.name ?: "Wallet"}", style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                                        AmountText(rep.amountPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 12.sp, dropZeroDecimals = true)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { deletingLendingId = item.lending.id }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete lending", tint = WallettoColors.NegativeRed)
                                }
                                if (!item.isSettled) {
                                    Button(
                                        onClick = { repayingLending = item },
                                        colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("Record Repayment") }
                                }
                            }
                        }
                    }
                }
            } else {
                // Borrowing Dashboard
                item {
                    val totalRepaid = snapshot.borrowingItems.sumOf { it.repaidPaise }
                    WallettoCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Total Borrowed", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(snapshot.totalMoneyBorrowedPaise, hidden = hidden, fontSize = 18.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Repaid", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(totalRepaid, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 16.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Remaining Debt", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(snapshot.outstandingLiabilitiesPaise, hidden = hidden, color = WallettoColors.NegativeRed, fontSize = 16.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Overdue Debt: ${CurrencyFormatter.formatPaise(snapshot.overdueBorrowingPaise, hidden, dropZeroDecimals = true)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (snapshot.overdueBorrowingPaise > 0) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText
                        )
                    }
                }

                if (snapshot.borrowingItems.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.CallReceived,
                            title = "No Borrowings Recorded",
                            subtitle = "Track borrowed amounts as liabilities and log partial or full repayments.",
                            actionLabel = "Record Borrowing",
                            onActionClick = onAddBorrowingClick
                        )
                    }
                } else {
                    items(snapshot.borrowingItems, key = { it.borrowing.id }) { item ->
                        val statusColor = when {
                            item.isSettled -> WallettoColors.PositiveGreen
                            item.isOverdue -> WallettoColors.NegativeRed
                            else -> WallettoColors.WarningAmber
                        }
                        WallettoCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.borrowing.lenderName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (item.borrowing.description.isNotBlank()) {
                                        Text(item.borrowing.description, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                                    }
                                    Text(
                                        buildString {
                                            append("Borrowed: ${DateUtils.formatDate(item.borrowing.borrowingDateMillis)}")
                                            item.borrowing.expectedRepaymentDateMillis?.let { append(" • Due: ${DateUtils.formatDate(it)}") }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.isOverdue) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText
                                    )
                                }
                                StatusBadge(
                                    if (item.isSettled) "SETTLED" else if (item.isOverdue) "OVERDUE" else "ACTIVE",
                                    statusColor
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            val pct = if (item.borrowing.amountPaise > 0) item.repaidPaise.toFloat() / item.borrowing.amountPaise.toFloat() else 0f
                            AnimatedEmeraldProgressBar(progress = pct, barColor = statusColor, height = 6.dp)
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total: ${CurrencyFormatter.formatPaise(item.borrowing.amountPaise, hidden, dropZeroDecimals = true)}", style = MaterialTheme.typography.bodySmall)
                                Text("Repaid: ${CurrencyFormatter.formatPaise(item.repaidPaise, hidden, dropZeroDecimals = true)}", style = MaterialTheme.typography.bodySmall, color = WallettoColors.PositiveGreen)
                                Text("Left: ${CurrencyFormatter.formatPaise(item.remainingPaise, hidden, dropZeroDecimals = true)}", style = MaterialTheme.typography.bodySmall, color = statusColor)
                            }
                            if (item.repayments.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(color = WallettoThemeTokens.colors.border)
                                Spacer(Modifier.height(4.dp))
                                item.repayments.forEach { rep ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${DateUtils.formatShortDate(rep.dateMillis)} • ${walletMap[rep.walletId]?.name ?: "Wallet"}", style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                                        AmountText(rep.amountPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 12.sp, dropZeroDecimals = true)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { deletingBorrowingId = item.borrowing.id }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete borrowing", tint = WallettoColors.NegativeRed)
                                }
                                if (!item.isSettled) {
                                    Button(
                                        onClick = { repayingBorrowing = item },
                                        colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("Repay Debt") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    repayingLending?.let { item ->
        DebtRepaymentDialog(
            title = "Receive Repayment from ${item.lending.personName}",
            walletLabel = "Deposit To Wallet",
            maxPaise = item.remainingPaise,
            state = state,
            onDismiss = { repayingLending = null },
            onConfirm = { walletId, amt, date, notes ->
                onRecordLendingRepayment(item.lending.id, walletId, amt, date, notes)
                repayingLending = null
            }
        )
    }

    repayingBorrowing?.let { item ->
        DebtRepaymentDialog(
            title = "Repay ${item.borrowing.lenderName}",
            walletLabel = "Pay From Wallet",
            maxPaise = item.remainingPaise,
            state = state,
            onDismiss = { repayingBorrowing = null },
            onConfirm = { walletId, amt, date, notes ->
                onRecordBorrowingRepayment(item.borrowing.id, walletId, amt, date, notes)
                repayingBorrowing = null
            }
        )
    }

    deletingLendingId?.let { id ->
        AlertDialog(
            onDismissRequest = { deletingLendingId = null },
            title = { Text("Delete Lending Record?") },
            text = { Text("This deletes the lending record and reverses all linked wallet transactions.") },
            confirmButton = {
                TextButton(onClick = { onDeleteLending(id); deletingLendingId = null }) {
                    Text("Delete", color = WallettoColors.NegativeRed)
                }
            },
            dismissButton = { TextButton(onClick = { deletingLendingId = null }) { Text("Cancel") } }
        )
    }

    deletingBorrowingId?.let { id ->
        AlertDialog(
            onDismissRequest = { deletingBorrowingId = null },
            title = { Text("Delete Borrowing Record?") },
            text = { Text("This deletes the borrowing record and reverses all linked wallet transactions.") },
            confirmButton = {
                TextButton(onClick = { onDeleteBorrowing(id); deletingBorrowingId = null }) {
                    Text("Delete", color = WallettoColors.NegativeRed)
                }
            },
            dismissButton = { TextButton(onClick = { deletingBorrowingId = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DebtRepaymentDialog(
    title: String,
    walletLabel: String,
    maxPaise: Long,
    state: WallettoUiState,
    onDismiss: () -> Unit,
    onConfirm: (walletId: Long, amountPaise: Long, dateMillis: Long, notes: String) -> Unit
) {
    var amountText by remember { mutableStateOf(CurrencyFormatter.paiseToEditableRupees(maxPaise)) }
    var walletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id ?: 0L) }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Remaining: ${CurrencyFormatter.formatPaise(maxPaise)}", style = MaterialTheme.typography.labelMedium, color = WallettoColors.WarningAmber)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("Repayment Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Text(walletLabel, style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.wallets.forEach { w ->
                        FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                    }
                }
                DatePickerFieldButton("Repayment Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, singleLine = true)
                if (error != null) Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (paise == null || paise <= 0L || paise > maxPaise) {
                        error = "Enter an amount up to ${CurrencyFormatter.formatPaise(maxPaise)}."
                        return@Button
                    }
                    if (walletId == 0L) { error = "Select a wallet."; return@Button }
                    onConfirm(walletId, paise, dateMillis, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
            ) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
