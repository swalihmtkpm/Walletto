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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.walletto.mt.core.database.CashEarningStatus
import com.walletto.mt.core.database.PaymentMethod
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.IconCatalog
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.domain.calculator.CashEarningWithPayments
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun CashSourceDetailScreen(
    sourceId: Long,
    state: WallettoUiState,
    onBack: () -> Unit,
    onAddCashEarning: (
        sourceId: Long,
        personName: String,
        customerName: String,
        serviceDescription: String,
        totalAmountPaise: Long,
        initialPaidPaise: Long,
        status: String,
        destinationWalletId: Long?,
        dateMillis: Long,
        expectedPaymentDateMillis: Long?,
        actualPaymentDateMillis: Long?,
        paymentMethod: String,
        notes: String
    ) -> Unit,
    onRecordPayment: (
        cashEarningId: Long,
        walletId: Long,
        amountPaise: Long,
        paymentDateMillis: Long,
        paymentMethod: String,
        notes: String
    ) -> Unit,
    onDeleteEarning: (Long) -> Unit
) {
    val s = LocalAppStrings.current
    val summary = state.snapshot.cashSourceSummaries.firstOrNull { it.source.id == sourceId }
    val allSourceEarnings = remember(state.snapshot.cashEarningDetails, sourceId) {
        state.snapshot.cashEarningDetails.filter { it.earning.sourceId == sourceId }
    }
    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }
    val hidden = state.preferences.hideBalances

    var filterTab by remember { mutableStateOf("ALL") }
    var showAddEarningSheet by remember { mutableStateOf(false) }
    var markReceivedTarget by remember { mutableStateOf<CashEarningWithPayments?>(null) }
    var partialPaymentTarget by remember { mutableStateOf<CashEarningWithPayments?>(null) }
    var deleteTarget by remember { mutableStateOf<CashEarningWithPayments?>(null) }

    val filtered = remember(allSourceEarnings, filterTab) {
        when (filterTab) {
            "PENDING" -> allSourceEarnings.filter { it.pendingPaise > 0L }
            "PARTIAL" -> allSourceEarnings.filter { it.derivedStatus == CashEarningStatus.PARTIALLY_RECEIVED }
            "OVERDUE" -> allSourceEarnings.filter { it.isOverdue }
            "RECEIVED" -> allSourceEarnings.filter { it.derivedStatus == CashEarningStatus.RECEIVED }
            else -> allSourceEarnings
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = summary?.source?.name ?: s.navCashSources,
            subtitle = summary?.source?.description?.ifBlank { s.sourceDashboard } ?: s.sourceDashboard,
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showAddEarningSheet = true },
                    modifier = Modifier.testTag("add_cash_earning_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = s.addCashEarning, tint = WallettoColors.PrimaryGreen)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Individual Cash Source Dashboard Card (All 7 required metrics)
            if (summary != null) {
                item {
                    val accent = IconCatalog.colorFromHex(summary.source.colorHex)
                    WallettoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.sourceDashboard, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            StatusBadge("${summary.recordCount} ${s.recordsBadgeSuffix}", accent)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(s.totalEarnings, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(summary.totalEarningsPaise, hidden = hidden, fontSize = 18.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(s.totalReceived, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(summary.totalReceivedPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 18.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(s.totalPending, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(summary.totalPendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 18.sp, dropZeroDecimals = true)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = WallettoThemeTokens.colors.border.copy(alpha = 0.5f))
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(s.monthlyEarnings, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(summary.monthlyEarningsPaise, hidden = hidden, color = accent, fontSize = 14.sp, dropZeroDecimals = true)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(s.overdueEarnings, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                AmountText(
                                    summary.overdueEarningsPaise,
                                    hidden = hidden,
                                    color = if (summary.overdueEarningsPaise > 0L) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText,
                                    fontSize = 14.sp,
                                    dropZeroDecimals = true
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Records", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                                Text("${summary.recordCount}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { showAddEarningSheet = true },
                            colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("add_cash_earning_cta")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Cash Earning")
                        }
                    }
                }
            }

            // Status Filter Chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "ALL" to "All (${allSourceEarnings.size})",
                        "PENDING" to "Pending (${allSourceEarnings.count { it.pendingPaise > 0L }})",
                        "PARTIAL" to "Partial (${allSourceEarnings.count { it.derivedStatus == CashEarningStatus.PARTIALLY_RECEIVED }})",
                        "OVERDUE" to "Overdue (${allSourceEarnings.count { it.isOverdue }})",
                        "RECEIVED" to "Received (${allSourceEarnings.count { it.derivedStatus == CashEarningStatus.RECEIVED }})"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = filterTab == key,
                            onClick = { filterTab = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("cash_source_filter_${key.lowercase()}")
                        )
                    }
                }
            }

            // Earnings List
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.WorkOutline,
                        title = "No Earnings in This View",
                        subtitle = "Add a student, client, or service earning to track received, pending, and partial payments.",
                        actionLabel = "Add Cash Earning",
                        onActionClick = { showAddEarningSheet = true }
                    )
                }
            } else {
                items(filtered, key = { it.earning.id }) { item ->
                    CashEarningCard(
                        item = item,
                        walletMap = walletMap,
                        hidden = hidden,
                        onMarkAsReceived = { markReceivedTarget = item },
                        onAddPartialPayment = { partialPaymentTarget = item },
                        onDelete = { deleteTarget = item }
                    )
                }
            }

            // Recent Activities Section
            if (summary != null && summary.recentPayments.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent Payment Activities",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(summary.recentPayments.take(8), key = { "act_${it.id}" }) { pay ->
                    val parentEarning = allSourceEarnings.firstOrNull { it.earning.id == pay.cashEarningId }?.earning
                    val wName = walletMap[pay.walletId]?.name ?: "Wallet"
                    WallettoCard(contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.History, contentDescription = null, tint = WallettoColors.PositiveGreen, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = parentEarning?.customerName?.ifBlank { parentEarning.personName } ?: "Payment Received",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$wName • ${pay.paymentMethod} • ${DateUtils.formatShortDate(pay.paymentDateMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WallettoThemeTokens.colors.secondaryText
                                    )
                                }
                            }
                            AmountText(pay.amountPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 14.sp, showSign = true, dropZeroDecimals = true)
                        }
                    }
                }
            }
        }
    }

    if (showAddEarningSheet) {
        AddCashEarningSheet(
            sourceId = sourceId,
            sourceName = summary?.source?.name ?: "Cash Source",
            wallets = state.wallets,
            onDismiss = { showAddEarningSheet = false },
            onSave = { person, customer, service, total, initialPaid, status, walletId, date, expectedDate, actualDate, method, notes ->
                onAddCashEarning(
                    sourceId, person, customer, service, total, initialPaid, status,
                    walletId, date, expectedDate, actualDate, method, notes
                )
                showAddEarningSheet = false
            }
        )
    }

    markReceivedTarget?.let { target ->
        CashEarningPaymentDialog(
            title = "Mark as Received",
            subtitle = "Confirm full payment of remaining pending balance for ${target.earning.customerName.ifBlank { target.earning.personName }}.",
            item = target,
            wallets = state.wallets,
            isFullMarkAsReceived = true,
            onDismiss = { markReceivedTarget = null },
            onConfirm = { walletId, amountPaise, dateMillis, method, notes ->
                onRecordPayment(target.earning.id, walletId, amountPaise, dateMillis, method, notes)
                markReceivedTarget = null
            }
        )
    }

    partialPaymentTarget?.let { target ->
        CashEarningPaymentDialog(
            title = "Add Partial Payment",
            subtitle = "Record an installment payment. Remaining pending balance updates automatically.",
            item = target,
            wallets = state.wallets,
            isFullMarkAsReceived = false,
            onDismiss = { partialPaymentTarget = null },
            onConfirm = { walletId, amountPaise, dateMillis, method, notes ->
                onRecordPayment(target.earning.id, walletId, amountPaise, dateMillis, method, notes)
                partialPaymentTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Earning Record?") },
            text = { Text("This will remove the earning and reverse any linked received payment transactions from wallet balances.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteEarning(target.earning.id)
                    deleteTarget = null
                }) { Text("Delete", color = WallettoColors.NegativeRed) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CashEarningCard(
    item: CashEarningWithPayments,
    walletMap: Map<Long, WalletEntity>,
    hidden: Boolean,
    onMarkAsReceived: () -> Unit,
    onAddPartialPayment: () -> Unit,
    onDelete: () -> Unit
) {
    val e = item.earning
    val badgeColor = when (item.derivedStatus) {
        CashEarningStatus.RECEIVED -> WallettoColors.PositiveGreen
        CashEarningStatus.PARTIALLY_RECEIVED -> WallettoColors.TransferBlue
        CashEarningStatus.OVERDUE -> WallettoColors.NegativeRed
        else -> WallettoColors.WarningAmber
    }
    val statusLabel = item.derivedStatus.replace("_", " ")
    val titlePerson = e.customerName.ifBlank { e.personName }.ifBlank { e.serviceDescription }

    WallettoCard(modifier = Modifier.testTag("cash_earning_card_${e.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(titlePerson, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (e.personName.isNotBlank() && e.personName != titlePerson) {
                    Text("Contact: ${e.personName}", style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                }
                if (e.serviceDescription.isNotBlank()) {
                    Text(e.serviceDescription, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(statusLabel, badgeColor)
                    if (e.expectedPaymentDateMillis != null && item.pendingPaise > 0L) {
                        Text(
                            text = "Expected: ${DateUtils.formatShortDate(e.expectedPaymentDateMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isOverdue) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText
                        )
                    } else if (e.actualPaymentDateMillis != null && item.pendingPaise == 0L) {
                        Text(
                            text = "Paid: ${DateUtils.formatShortDate(e.actualPaymentDateMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WallettoColors.PositiveGreen
                        )
                    }
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete Cash Earning", tint = WallettoColors.NegativeRed, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Total", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                AmountText(e.totalAmountPaise, hidden = hidden, fontSize = 14.sp, dropZeroDecimals = true)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Received", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                AmountText(item.paidPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 14.sp, dropZeroDecimals = true)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Pending", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                AmountText(item.pendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 14.sp, dropZeroDecimals = true)
            }
        }

        if (item.payments.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = WallettoThemeTokens.colors.border.copy(alpha = 0.45f))
            Spacer(Modifier.height(8.dp))
            Text("Payment History (${item.payments.size})", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
            Spacer(Modifier.height(4.dp))
            item.payments.forEach { pay ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${DateUtils.formatShortDate(pay.paymentDateMillis)} • ${walletMap[pay.walletId]?.name ?: "Wallet"} (${pay.paymentMethod})",
                        style = MaterialTheme.typography.bodySmall,
                        color = WallettoThemeTokens.colors.secondaryText
                    )
                    AmountText(pay.amountPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 12.sp, dropZeroDecimals = true)
                }
            }
        }

        if (item.pendingPaise > 0L) {
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onMarkAsReceived,
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("mark_as_received_btn_${e.id}")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mark Received", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onAddPartialPayment,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("partial_payment_btn_${e.id}")
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Partial Pay", fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCashEarningSheet(
    sourceId: Long,
    sourceName: String,
    wallets: List<WalletEntity>,
    onDismiss: () -> Unit,
    onSave: (
        personName: String,
        customerName: String,
        serviceDescription: String,
        totalAmountPaise: Long,
        initialPaidPaise: Long,
        status: String,
        destinationWalletId: Long?,
        dateMillis: Long,
        expectedPaymentDateMillis: Long?,
        actualPaymentDateMillis: Long?,
        paymentMethod: String,
        notes: String
    ) -> Unit
) {
    var personName by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var serviceDescription by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(CashEarningStatus.PENDING) }
    var initialPaidText by remember { mutableStateOf("") }
    var selectedWalletId by remember { mutableStateOf(wallets.firstOrNull()?.id) }
    var expectedDateMillis by remember { mutableStateOf<Long?>(System.currentTimeMillis() + 7L * 86_400_000L) }
    var actualPaymentDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WallettoThemeTokens.colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Add Cash Earning", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Cash Source: $sourceName", style = MaterialTheme.typography.bodySmall, color = WallettoColors.PrimaryGreen)

            OutlinedTextField(
                value = customerName,
                onValueChange = { customerName = it; error = null },
                label = { Text("Student / Customer Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cash_earning_customer_input")
            )
            OutlinedTextField(
                value = personName,
                onValueChange = { personName = it },
                label = { Text("Person / Guardian / Contact Name (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = serviceDescription,
                onValueChange = { serviceDescription = it; error = null },
                label = { Text("Work or Service Description *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cash_earning_service_input")
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; error = null },
                label = { Text("Amount (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cash_earning_amount_input")
            )

            Text("Payment Status", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    CashEarningStatus.PENDING to "Pending",
                    CashEarningStatus.RECEIVED to "Received",
                    CashEarningStatus.PARTIALLY_RECEIVED to "Partially Received",
                    CashEarningStatus.OVERDUE to "Overdue"
                ).forEach { (st, label) ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st; error = null },
                        label = { Text(label) }
                    )
                }
            }

            if (status == CashEarningStatus.PARTIALLY_RECEIVED) {
                OutlinedTextField(
                    value = initialPaidText,
                    onValueChange = { initialPaidText = it; error = null },
                    label = { Text("Initial Received Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            DatePickerFieldButton(
                label = "Expected Payment Date",
                dateMillis = expectedDateMillis,
                onDateSelected = { expectedDateMillis = it }
            )

            val requiresWallet = status == CashEarningStatus.RECEIVED || status == CashEarningStatus.PARTIALLY_RECEIVED
            if (requiresWallet) {
                DatePickerFieldButton(
                    label = "Actual Payment Date",
                    dateMillis = actualPaymentDateMillis,
                    onDateSelected = { if (it != null) actualPaymentDateMillis = it }
                )

                Text("Destination Wallet (credited once)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wallets.forEach { w ->
                        FilterChip(
                            selected = selectedWalletId == w.id,
                            onClick = { selectedWalletId = w.id },
                            label = { Text(w.name) }
                        )
                    }
                }
            } else {
                Text(
                    text = "Pending earnings are tracked separately and will NOT increase your available wallet balance until received.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WallettoColors.WarningAmber
                )
            }

            Text("Payment Method", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PaymentMethod.all.forEach { pm ->
                    FilterChip(
                        selected = paymentMethod == pm,
                        onClick = { paymentMethod = pm },
                        label = { Text(pm) }
                    )
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            if (error != null) {
                Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val totalPaise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (customerName.isBlank() && personName.isBlank()) {
                        error = "Enter a Student/Customer or Person name."
                        return@Button
                    }
                    if (totalPaise == null || totalPaise <= 0L) {
                        error = "Enter a valid positive amount."
                        return@Button
                    }
                    val initPaidPaise = when (status) {
                        CashEarningStatus.RECEIVED -> totalPaise
                        CashEarningStatus.PARTIALLY_RECEIVED -> {
                            val p = CurrencyFormatter.parseRupeesToPaise(initialPaidText) ?: 0L
                            if (p <= 0L || p >= totalPaise) {
                                error = "Partial payment must be between ₹1 and total amount."
                                return@Button
                            }
                            p
                        }
                        else -> 0L
                    }
                    if (initPaidPaise > 0L && selectedWalletId == null) {
                        error = "Please select a destination wallet."
                        return@Button
                    }
                    onSave(
                        personName.ifBlank { customerName },
                        customerName.ifBlank { personName },
                        serviceDescription.ifBlank { sourceName },
                        totalPaise,
                        initPaidPaise,
                        status,
                        if (initPaidPaise > 0L) selectedWalletId else null,
                        System.currentTimeMillis(),
                        expectedDateMillis,
                        if (initPaidPaise > 0L) actualPaymentDateMillis else null,
                        paymentMethod,
                        notes
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_cash_earning_btn")
            ) {
                Text("Save Cash Earning", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CashEarningPaymentDialog(
    title: String,
    subtitle: String,
    item: CashEarningWithPayments,
    wallets: List<WalletEntity>,
    isFullMarkAsReceived: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (walletId: Long, amountPaise: Long, paymentDateMillis: Long, method: String, notes: String) -> Unit
) {
    val defaultRupees = remember(item.pendingPaise) {
        val r = item.pendingPaise / 100.0
        if (item.pendingPaise % 100L == 0L) (item.pendingPaise / 100L).toString() else String.format("%.2f", r)
    }
    var amountText by remember { mutableStateOf(if (isFullMarkAsReceived) defaultRupees else "") }
    var selectedWalletId by remember { mutableStateOf(wallets.firstOrNull()?.id) }
    var paymentDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var paymentMethod by remember { mutableStateOf(item.earning.paymentMethod.ifBlank { PaymentMethod.CASH }) }
    var notes by remember { mutableStateOf(if (isFullMarkAsReceived) "Marked as received" else "Partial payment") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                Text(
                    text = "Remaining Pending: ${CurrencyFormatter.formatPaise(item.pendingPaise, dropZeroDecimals = true)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = WallettoColors.WarningAmber,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { if (!isFullMarkAsReceived) { amountText = it; error = null } },
                    readOnly = isFullMarkAsReceived,
                    label = { Text("Payment Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cash_payment_amount_input")
                )
                DatePickerFieldButton(
                    label = "Actual Payment Date",
                    dateMillis = paymentDateMillis,
                    onDateSelected = { if (it != null) paymentDateMillis = it }
                )
                Text("Destination Wallet *", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wallets.forEach { w ->
                        FilterChip(
                            selected = selectedWalletId == w.id,
                            onClick = { selectedWalletId = w.id; error = null },
                            label = { Text(w.name) }
                        )
                    }
                }
                Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.all.forEach { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = { paymentMethod = pm },
                            label = { Text(pm) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val walletId = selectedWalletId
                    if (walletId == null) {
                        error = "Select a destination wallet."
                        return@Button
                    }
                    val paise = if (isFullMarkAsReceived) item.pendingPaise else CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (paise == null || paise <= 0L) {
                        error = "Enter a valid positive amount."
                        return@Button
                    }
                    if (paise > item.pendingPaise) {
                        error = "Payment cannot exceed remaining pending balance."
                        return@Button
                    }
                    onConfirm(walletId, paise, paymentDateMillis, paymentMethod, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                modifier = Modifier.testTag("confirm_cash_payment_btn")
            ) { Text(if (isFullMarkAsReceived) "Confirm Received" else "Save Payment") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
