package com.walletto.mt.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.CashEarningStatus
import com.walletto.mt.core.database.PaymentMethod
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.LegendDot
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.domain.calculator.CashEarningWithPayments
import com.walletto.mt.presentation.WallettoUiState
import java.time.LocalDate
import java.time.YearMonth

data class CalendarEventItem(
    val id: String,
    val date: LocalDate,
    val title: String,
    val subtitle: String,
    val amountPaise: Long,
    val badge: String,
    val color: Color,
    val sourceId: Long? = null,
    val personName: String = "",
    val cashEarningRef: CashEarningWithPayments? = null
)

@Composable
fun CalendarScreen(
    state: WallettoUiState,
    onBack: () -> Unit,
    onMarkCashEarningReceived: (
        cashEarningId: Long,
        walletId: Long,
        amountPaise: Long,
        paymentDateMillis: Long,
        paymentMethod: String,
        notes: String
    ) -> Unit = { _, _, _, _, _, _ -> }
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var mode by remember { mutableStateOf("ALL") } // "ALL" | "EXPECTED_PAYMENTS"
    var selectedSourceId by remember { mutableStateOf<Long?>(null) }
    var personQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL | UPCOMING | PENDING | RECEIVED | OVERDUE
    var markReceivedItem by remember { mutableStateOf<CashEarningWithPayments?>(null) }

    val hidden = state.preferences.hideBalances
    val today = remember { LocalDate.now() }

    val allEvents = remember(state.transactions, state.snapshot, mode, selectedSourceId, personQuery, statusFilter) {
        val q = personQuery.trim()
        buildList {
            // Cash Sources Expected, Pending, Received & Overdue Payments
            state.snapshot.cashEarningDetails.forEach { ce ->
                if (selectedSourceId != null && ce.earning.sourceId != selectedSourceId) return@forEach
                val person = ce.earning.customerName.ifBlank { ce.earning.personName }
                if (q.isNotEmpty() &&
                    !person.contains(q, ignoreCase = true) &&
                    !ce.earning.personName.contains(q, ignoreCase = true) &&
                    !ce.sourceName.contains(q, ignoreCase = true)
                ) return@forEach

                val eventMillis = when {
                    ce.derivedStatus == CashEarningStatus.RECEIVED -> ce.earning.actualPaymentDateMillis ?: ce.earning.expectedPaymentDateMillis ?: ce.earning.dateMillis
                    else -> ce.earning.expectedPaymentDateMillis ?: ce.earning.dateMillis
                }
                val eventDate = DateUtils.millisToLocalDate(eventMillis)
                val isUpcoming = ce.pendingPaise > 0L && !ce.isOverdue && !eventDate.isBefore(today)

                val matchesStatus = when (statusFilter) {
                    "UPCOMING" -> isUpcoming
                    "PENDING" -> ce.pendingPaise > 0L
                    "RECEIVED" -> ce.derivedStatus == CashEarningStatus.RECEIVED
                    "OVERDUE" -> ce.isOverdue
                    else -> true
                }
                if (!matchesStatus) return@forEach

                val (badge, color) = when {
                    ce.derivedStatus == CashEarningStatus.RECEIVED -> "RECEIVED" to WallettoColors.PositiveGreen
                    ce.isOverdue -> "OVERDUE" to WallettoColors.NegativeRed
                    ce.derivedStatus == CashEarningStatus.PARTIALLY_RECEIVED -> "PARTIAL" to WallettoColors.TransferBlue
                    isUpcoming -> "UPCOMING" to WallettoColors.WarningAmber
                    else -> "PENDING" to WallettoColors.WarningAmber
                }

                add(
                    CalendarEventItem(
                        id = "cash_earn_${ce.earning.id}",
                        date = eventDate,
                        title = "${ce.sourceName}: $person",
                        subtitle = ce.earning.serviceDescription,
                        amountPaise = if (ce.pendingPaise > 0L) ce.pendingPaise else ce.earning.totalAmountPaise,
                        badge = badge,
                        color = color,
                        sourceId = ce.earning.sourceId,
                        personName = person,
                        cashEarningRef = if (ce.pendingPaise > 0L) ce else null
                    )
                )
            }

            if (mode == "ALL") {
                state.transactions.forEach { tx ->
                    if (selectedSourceId != null && tx.cashSourceId != selectedSourceId) return@forEach
                    if (q.isNotEmpty() && !tx.relatedPerson.contains(q, ignoreCase = true) && !tx.description.contains(q, ignoreCase = true)) return@forEach
                    val color = when (tx.type) {
                        TransactionType.INCOME_RECEIVED, TransactionType.LENDING_REPAYMENT -> WallettoColors.PositiveGreen
                        TransactionType.EXPENSE, TransactionType.BORROWING_REPAYMENT -> WallettoColors.NegativeRed
                        TransactionType.SAVINGS_CONTRIBUTION, TransactionType.SAVINGS_WITHDRAWAL -> WallettoColors.InfoTeal
                        else -> WallettoColors.TransferBlue
                    }
                    add(
                        CalendarEventItem(
                            id = "tx_${tx.id}",
                            date = DateUtils.millisToLocalDate(tx.dateMillis),
                            title = tx.description.ifBlank { tx.type.replace("_", " ") },
                            subtitle = tx.relatedPerson.ifBlank { tx.paymentMethod },
                            amountPaise = tx.amountPaise,
                            badge = tx.type.replace("_", " "),
                            color = color,
                            personName = tx.relatedPerson
                        )
                    )
                }
                state.snapshot.earningDetails.filter { it.pendingPaise > 0L && it.earning.expectedPaymentDateMillis != null }.forEach { e ->
                    if (selectedSourceId != null) return@forEach
                    if (q.isNotEmpty() && !e.earning.customerName.contains(q, ignoreCase = true)) return@forEach
                    add(
                        CalendarEventItem(
                            id = "due_earn_${e.earning.id}",
                            date = DateUtils.millisToLocalDate(e.earning.expectedPaymentDateMillis!!),
                            title = "Pending Due: ${e.earning.customerName.ifBlank { e.earning.serviceDescription }}",
                            subtitle = e.earning.serviceDescription,
                            amountPaise = e.pendingPaise,
                            badge = if (e.isOverdue) "OVERDUE" else "PENDING DUE",
                            color = if (e.isOverdue) WallettoColors.NegativeRed else WallettoColors.WarningAmber
                        )
                    )
                }
                state.snapshot.lendingItems.filter { !it.isSettled && it.lending.expectedReturnDateMillis != null }.forEach { l ->
                    if (selectedSourceId != null) return@forEach
                    if (q.isNotEmpty() && !l.lending.personName.contains(q, ignoreCase = true)) return@forEach
                    add(
                        CalendarEventItem(
                            id = "due_lend_${l.lending.id}",
                            date = DateUtils.millisToLocalDate(l.lending.expectedReturnDateMillis!!),
                            title = "Lending Return: ${l.lending.personName}",
                            subtitle = l.lending.description.ifBlank { "Expected return" },
                            amountPaise = l.remainingPaise,
                            badge = "RECEIVABLE DUE",
                            color = WallettoColors.TransferBlue
                        )
                    )
                }
                state.snapshot.borrowingItems.filter { !it.isSettled && it.borrowing.expectedRepaymentDateMillis != null }.forEach { b ->
                    if (selectedSourceId != null) return@forEach
                    if (q.isNotEmpty() && !b.borrowing.lenderName.contains(q, ignoreCase = true)) return@forEach
                    add(
                        CalendarEventItem(
                            id = "due_borrow_${b.borrowing.id}",
                            date = DateUtils.millisToLocalDate(b.borrowing.expectedRepaymentDateMillis!!),
                            title = "Debt Repayment: ${b.borrowing.lenderName}",
                            subtitle = b.borrowing.description.ifBlank { "Expected repayment" },
                            amountPaise = b.remainingPaise,
                            badge = "DEBT DUE",
                            color = WallettoColors.NegativeRed
                        )
                    )
                }
            }
        }
    }

    val eventsByDate = remember(allEvents) { allEvents.groupBy { it.date } }
    val selectedDayEvents = eventsByDate[selectedDate].orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = "Financial Calendar",
            subtitle = "Expected payments, transactions & due dates",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode Switch & Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == "ALL",
                            onClick = { mode = "ALL" },
                            label = { Text("All Activity") },
                            modifier = Modifier.testTag("calendar_mode_all")
                        )
                        FilterChip(
                            selected = mode == "EXPECTED_PAYMENTS",
                            onClick = { mode = "EXPECTED_PAYMENTS" },
                            label = { Text("Expected Payments") },
                            modifier = Modifier.testTag("calendar_mode_expected")
                        )
                    }

                    // Person-wise search filter
                    OutlinedTextField(
                        value = personQuery,
                        onValueChange = { personQuery = it },
                        placeholder = { Text("Filter by student, customer or person...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Filter by person") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("calendar_person_filter")
                    )

                    // Source-wise filter chips
                    if (state.cashSources.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedSourceId == null,
                                onClick = { selectedSourceId = null },
                                label = { Text("All Sources") }
                            )
                            state.cashSources.forEach { src ->
                                FilterChip(
                                    selected = selectedSourceId == src.id,
                                    onClick = { selectedSourceId = if (selectedSourceId == src.id) null else src.id },
                                    label = { Text(src.name) }
                                )
                            }
                        }
                    }

                    if (mode == "EXPECTED_PAYMENTS") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to "All",
                                "UPCOMING" to "Upcoming",
                                "PENDING" to "Pending",
                                "OVERDUE" to "Overdue",
                                "RECEIVED" to "Received"
                            ).forEach { (k, label) ->
                                FilterChip(
                                    selected = statusFilter == k,
                                    onClick = { statusFilter = k },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Month Grid Card
            item {
                WallettoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Month")
                        }
                        Text(
                            text = DateUtils.formatMonthYear(displayedMonth),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Month")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                            Text(
                                text = d,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = WallettoThemeTokens.colors.secondaryText
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))

                    val firstDay = displayedMonth.atDay(1)
                    val leadingEmpty = firstDay.dayOfWeek.value - 1
                    val daysInMonth = displayedMonth.lengthOfMonth()
                    val totalCells = leadingEmpty + daysInMonth
                    val rows = (totalCells + 6) / 7

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (r in 0 until rows) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (c in 0..6) {
                                    val dayNum = r * 7 + c - leadingEmpty + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val date = displayedMonth.atDay(dayNum)
                                        val isSelected = date == selectedDate
                                        val dayEvents = eventsByDate[date].orEmpty()
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isSelected) WallettoColors.PrimaryGreen.copy(alpha = 0.22f)
                                                    else Color.Transparent
                                                )
                                                .border(
                                                    width = if (isSelected) 1.5.dp else 0.dp,
                                                    color = if (isSelected) WallettoColors.PrimaryGreen else Color.Transparent,
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .clickable { selectedDate = date },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) WallettoColors.PrimaryGreenBright else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (dayEvents.isNotEmpty()) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        dayEvents.map { it.color }.distinct().take(3).forEach { dotColor ->
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(dotColor)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        LegendDot(WallettoColors.PositiveGreen, "Received")
                        LegendDot(WallettoColors.WarningAmber, "Pending")
                        LegendDot(WallettoColors.NegativeRed, "Overdue/Out")
                        LegendDot(WallettoColors.TransferBlue, "Partial")
                    }
                }
            }

            item {
                Text(
                    text = "Records on ${DateUtils.formatDate(DateUtils.localDateToStartMillis(selectedDate))} (${selectedDayEvents.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (selectedDayEvents.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.CalendarMonth,
                        title = "No Events on This Date",
                        subtitle = "Tap any date with colored dots to inspect expected payments, transactions, or due dates."
                    )
                }
            } else {
                items(selectedDayEvents, key = { it.id }) { ev ->
                    WallettoCard(contentPadding = PaddingValues(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (ev.subtitle.isNotBlank()) {
                                    Text(ev.subtitle, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                                }
                                Spacer(Modifier.height(4.dp))
                                StatusBadge(ev.badge, ev.color)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                AmountText(ev.amountPaise, hidden = hidden, color = ev.color, fontSize = 15.sp, dropZeroDecimals = true)
                                if (ev.cashEarningRef != null) {
                                    Spacer(Modifier.height(6.dp))
                                    TextButton(
                                        onClick = { markReceivedItem = ev.cashEarningRef },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = WallettoColors.PrimaryGreen, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mark Received", color = WallettoColors.PrimaryGreen, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Quick Mark as Received modal directly from Expected Payment Calendar
    markReceivedItem?.let { target ->
        var selectedWalletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id) }
        var paymentDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var paymentMethod by remember { mutableStateOf(target.earning.paymentMethod.ifBlank { PaymentMethod.CASH }) }
        AlertDialog(
            onDismissRequest = { markReceivedItem = null },
            title = { Text("Mark Payment Received") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${target.sourceName} • ${target.earning.customerName.ifBlank { target.earning.personName }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Amount to credit wallet: ${CurrencyFormatter.formatPaise(target.pendingPaise, dropZeroDecimals = true)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WallettoColors.PositiveGreen
                    )
                    DatePickerFieldButton("Actual Payment Date", paymentDateMillis, onDateSelected = { if (it != null) paymentDateMillis = it })
                    Text("Destination Wallet", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.wallets.forEach { w ->
                            FilterChip(selected = selectedWalletId == w.id, onClick = { selectedWalletId = w.id }, label = { Text(w.name) })
                        }
                    }
                    Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMethod.all.forEach { pm ->
                            FilterChip(selected = paymentMethod == pm, onClick = { paymentMethod = pm }, label = { Text(pm) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val wId = selectedWalletId ?: return@Button
                        onMarkCashEarningReceived(
                            target.earning.id,
                            wId,
                            target.pendingPaise,
                            paymentDateMillis,
                            paymentMethod,
                            "Marked received from calendar"
                        )
                        markReceivedItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Confirm Received") }
            },
            dismissButton = {
                TextButton(onClick = { markReceivedItem = null }) { Text("Cancel") }
            }
        )
    }
}
