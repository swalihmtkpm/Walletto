package com.walletto.mt.presentation.income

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.EarningStatus
import com.walletto.mt.core.database.PaymentMethod
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.AnimatedEmeraldProgressBar
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.domain.calculator.EarningWithPayments
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun IncomeFolderDetailScreen(
    folderId: Long,
    state: WallettoUiState,
    onBack: () -> Unit,
    onAddEarningForFolder: (Long) -> Unit,
    onRecordPayment: (earningId: Long, walletId: Long, amountPaise: Long, dateMillis: Long, method: String, notes: String) -> Unit,
    onDeleteEarning: (Long) -> Unit
) {
    val folderSummary = state.snapshot.folderSummaries.firstOrNull { it.folder.id == folderId }
    val hidden = state.preferences.hideBalances
    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var selectedCustomer by remember { mutableStateOf<String?>(null) }
    var payingEarning by remember { mutableStateOf<EarningWithPayments?>(null) }
    var deletingEarning by remember { mutableStateOf<EarningWithPayments?>(null) }

    val folderEarnings = remember(state.snapshot.earningDetails, folderId) {
        state.snapshot.earningDetails.filter { it.earning.folderId == folderId }
    }
    val uniqueCustomers = remember(folderEarnings) {
        folderEarnings.map { it.earning.customerName }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filteredEarnings = remember(folderEarnings, searchQuery, statusFilter, selectedCustomer) {
        folderEarnings.filter { item ->
            val qOk = searchQuery.isBlank() ||
                item.earning.customerName.contains(searchQuery, ignoreCase = true) ||
                item.earning.serviceDescription.contains(searchQuery, ignoreCase = true) ||
                item.earning.notes.contains(searchQuery, ignoreCase = true)
            val sOk = when (statusFilter) {
                null -> true
                "OVERDUE" -> item.isOverdue
                else -> item.derivedStatus == statusFilter
            }
            val cOk = selectedCustomer == null || item.earning.customerName.equals(selectedCustomer, ignoreCase = true)
            qOk && sOk && cOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = folderSummary?.folder?.name ?: "Income Folder",
            subtitle = folderSummary?.folder?.description?.ifBlank { "Folder Dashboard & Partial Payments" },
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { onAddEarningForFolder(folderId) },
                    modifier = Modifier.testTag("add_earning_in_folder_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Earning", tint = WallettoColors.PrimaryGreen)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Individual Folder Dashboard Card
            if (folderSummary != null) {
                item {
                    WallettoCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Total Earnings", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(folderSummary.totalEarningsPaise, hidden = hidden, fontSize = 20.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("This Month", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(folderSummary.monthlyEarningsPaise, hidden = hidden, color = WallettoColors.PrimaryGreen, fontSize = 16.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val progress = if (folderSummary.totalEarningsPaise > 0L) {
                            folderSummary.totalReceivedPaise.toFloat() / folderSummary.totalEarningsPaise.toFloat()
                        } else 0f
                        AnimatedEmeraldProgressBar(progress = progress)
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Received", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(folderSummary.totalReceivedPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 14.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Records", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                Text("${folderSummary.earningCount}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Pending", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(folderSummary.totalPendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }

            // Search & Status Filter + Person-wise Filter
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search customer or service...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        null to "All",
                        EarningStatus.RECEIVED to "Received",
                        EarningStatus.PENDING to "Pending",
                        EarningStatus.PARTIALLY_RECEIVED to "Partial",
                        "OVERDUE" to "Overdue"
                    ).forEach { (code, label) ->
                        FilterChip(
                            selected = statusFilter == code,
                            onClick = { statusFilter = code },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = WallettoColors.PrimaryGreen,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                if (uniqueCustomers.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCustomer == null,
                            onClick = { selectedCustomer = null },
                            label = { Text("All Customers") }
                        )
                        uniqueCustomers.forEach { customer ->
                            FilterChip(
                                selected = selectedCustomer == customer,
                                onClick = { selectedCustomer = customer },
                                label = { Text(customer) }
                            )
                        }
                    }
                }
            }

            if (filteredEarnings.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Payments,
                        title = "No Earnings Recorded",
                        subtitle = "Add received, pending, or partial earnings with customer tracking.",
                        actionLabel = "Add Earning",
                        onActionClick = { onAddEarningForFolder(folderId) }
                    )
                }
            } else {
                items(filteredEarnings, key = { it.earning.id }) { item ->
                    val statusColor = when {
                        item.isOverdue -> WallettoColors.NegativeRed
                        item.derivedStatus == EarningStatus.RECEIVED -> WallettoColors.PositiveGreen
                        item.derivedStatus == EarningStatus.PARTIALLY_RECEIVED -> WallettoColors.TransferBlue
                        else -> WallettoColors.WarningAmber
                    }
                    val statusLabel = when {
                        item.isOverdue -> "OVERDUE"
                        item.derivedStatus == EarningStatus.RECEIVED -> "RECEIVED"
                        item.derivedStatus == EarningStatus.PARTIALLY_RECEIVED -> "PARTIAL"
                        else -> "PENDING"
                    }

                    WallettoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.earning.customerName.ifBlank { "Walk-in / General" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.earning.serviceDescription,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = WallettoThemeTokens.colors.secondaryText
                                )
                                Text(
                                    text = buildString {
                                        append("Date: ${DateUtils.formatDate(item.earning.dateMillis)}")
                                        item.earning.expectedPaymentDateMillis?.let {
                                            append(" • Due: ${DateUtils.formatDate(it)}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.isOverdue) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                AmountText(item.earning.totalAmountPaise, hidden = hidden, fontSize = 16.sp)
                                Spacer(Modifier.height(4.dp))
                                StatusBadge(statusLabel, statusColor)
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        val pct = if (item.earning.totalAmountPaise > 0L) {
                            item.paidPaise.toFloat() / item.earning.totalAmountPaise.toFloat()
                        } else 0f
                        AnimatedEmeraldProgressBar(progress = pct, barColor = statusColor, height = 6.dp)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "Paid: ${CurrencyFormatter.formatPaise(item.paidPaise, hidden, dropZeroDecimals = true)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = WallettoColors.PositiveGreen
                            )
                            Text(
                                "Pending: ${CurrencyFormatter.formatPaise(item.pendingPaise, hidden, dropZeroDecimals = true)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.pendingPaise > 0) WallettoColors.WarningAmber else WallettoThemeTokens.colors.secondaryText
                            )
                        }

                        // Payment history for this earning
                        if (item.payments.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            HorizontalDivider(color = WallettoThemeTokens.colors.border)
                            Spacer(Modifier.height(6.dp))
                            Text("Payment History (${item.payments.size})", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            Spacer(Modifier.height(4.dp))
                            item.payments.forEach { p ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${DateUtils.formatShortDate(p.dateMillis)} • ${walletMap[p.walletId]?.name ?: "Wallet"} (${p.paymentMethod})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WallettoThemeTokens.colors.secondaryText
                                    )
                                    AmountText(p.amountPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 12.sp, dropZeroDecimals = true)
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { deletingEarning = item }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete Earning", tint = WallettoColors.NegativeRed)
                            }
                            if (item.pendingPaise > 0L) {
                                Button(
                                    onClick = { payingEarning = item },
                                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("record_payment_${item.earning.id}")
                                ) {
                                    Text("Record Payment")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Record Partial / Full Payment Dialog
    payingEarning?.let { item ->
        var amountText by remember(item.earning.id) {
            mutableStateOf(CurrencyFormatter.paiseToEditableRupees(item.pendingPaise))
        }
        var walletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id ?: 0L) }
        var method by remember { mutableStateOf(PaymentMethod.CASH) }
        var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var notes by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { payingEarning = null },
            title = { Text("Record Customer Payment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Remaining pending: ${CurrencyFormatter.formatPaise(item.pendingPaise)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = WallettoColors.WarningAmber
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; error = null },
                        label = { Text("Received Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Deposit to Wallet", style = MaterialTheme.typography.labelSmall)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.wallets.forEach { w ->
                            FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMethod.all.forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    DatePickerFieldButton("Payment Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, singleLine = true)
                    if (error != null) Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                        if (paise == null || paise <= 0L || paise > item.pendingPaise) {
                            error = "Amount must be between ₹0.01 and ${CurrencyFormatter.formatPaise(item.pendingPaise)}."
                            return@Button
                        }
                        if (walletId == 0L) { error = "Select a wallet."; return@Button }
                        onRecordPayment(item.earning.id, walletId, paise, dateMillis, method, notes)
                        payingEarning = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Confirm Payment") }
            },
            dismissButton = { TextButton(onClick = { payingEarning = null }) { Text("Cancel") } }
        )
    }

    deletingEarning?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingEarning = null },
            title = { Text("Delete Earning?") },
            text = { Text("This deletes the earning record and reverses any recorded payments from wallet balances.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteEarning(item.earning.id)
                    deletingEarning = null
                }) { Text("Delete", color = WallettoColors.NegativeRed) }
            },
            dismissButton = { TextButton(onClick = { deletingEarning = null }) { Text("Cancel") } }
        )
    }
}
