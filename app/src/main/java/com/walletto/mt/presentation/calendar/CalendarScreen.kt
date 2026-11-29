package com.walletto.mt.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.LegendDot
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.utils.DateUtils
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
    val color: Color
)

@Composable
fun CalendarScreen(
    state: WallettoUiState,
    onBack: () -> Unit
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    val hidden = state.preferences.hideBalances

    val allEvents = remember(state.transactions, state.snapshot) {
        buildList {
            state.transactions.forEach { tx ->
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
                        color = color
                    )
                )
            }
            state.snapshot.earningDetails.filter { it.pendingPaise > 0L && it.earning.expectedPaymentDateMillis != null }.forEach { e ->
                add(
                    CalendarEventItem(
                        id = "due_earn_${e.earning.id}",
                        date = DateUtils.millisToLocalDate(e.earning.expectedPaymentDateMillis!!),
                        title = "Pending Due: ${e.earning.customerName.ifBlank { e.earning.serviceDescription }}",
                        subtitle = e.earning.serviceDescription,
                        amountPaise = e.pendingPaise,
                        badge = "PENDING DUE",
                        color = WallettoColors.WarningAmber
                    )
                )
            }
            state.snapshot.lendingItems.filter { !it.isSettled && it.lending.expectedReturnDateMillis != null }.forEach { l ->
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

    val eventsByDate = remember(allEvents) { allEvents.groupBy { it.date } }
    val selectedDayEvents = eventsByDate[selectedDate].orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = "Financial Calendar",
            subtitle = "Transactions, due dates & repayments by day",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                    val leadingEmpty = firstDay.dayOfWeek.value - 1 // Monday=1 -> 0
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
                        LegendDot(WallettoColors.PositiveGreen, "Income")
                        LegendDot(WallettoColors.NegativeRed, "Expense/Debt")
                        LegendDot(WallettoColors.WarningAmber, "Pending")
                        LegendDot(WallettoColors.InfoTeal, "Savings")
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
                        subtitle = "Tap any date with colored dots to inspect transactions or upcoming due dates."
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
                            AmountText(ev.amountPaise, hidden = hidden, color = ev.color, fontSize = 15.sp, dropZeroDecimals = true)
                        }
                    }
                }
            }
        }
    }
}
