package com.walletto.mt.presentation.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.AnimatedEmeraldProgressBar
import com.walletto.mt.core.design.DateFilterChipsRow
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.EmptyStateCard
import com.walletto.mt.core.design.IncomeVsExpenseChart
import com.walletto.mt.core.design.SectionHeader
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoLogoMark
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.utils.DateFilterPeriod
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun DashboardScreen(
    state: WallettoUiState,
    onToggleHideBalances: () -> Unit,
    onSelectPeriod: (DateFilterPeriod) -> Unit,
    onSetCustomRange: (Long, Long) -> Unit,
    onOpenCashSources: () -> Unit,
    onOpenIncomeFolders: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenWallets: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenSavings: () -> Unit,
    onOpenDebts: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenProfile: () -> Unit,
    onQuickAddClick: () -> Unit
) {
    val snapshot = state.snapshot
    val hidden = state.preferences.hideBalances
    var showCustomRangeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Branded Header + Live Sync Status Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WallettoLogoMark(size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Wallettoᵐᵗ",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "YOUR MONEY. YOUR CONTROL.",
                            style = MaterialTheme.typography.labelSmall,
                            color = WallettoColors.PrimaryGreenBright,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Compact Online / Offline / Sync Pill
                    val syncColor = when {
                        !state.preferences.isGoogleSignedIn -> WallettoThemeTokens.colors.secondaryText
                        state.syncState.isSyncing -> WallettoColors.TransferBlue
                        state.syncState.lastError != null -> WallettoColors.NegativeRed
                        state.syncState.isOnline -> WallettoColors.PrimaryGreenBright
                        else -> WallettoColors.WarningAmber
                    }
                    val syncIcon = when {
                        state.syncState.isSyncing -> Icons.Filled.CloudSync
                        state.preferences.isGoogleSignedIn && state.syncState.isOnline -> Icons.Filled.CloudDone
                        else -> Icons.Filled.CloudOff
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = syncColor.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenProfile)
                            .testTag("dashboard_sync_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(syncIcon, contentDescription = "Sync status", tint = syncColor, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = when {
                                    !state.preferences.isGoogleSignedIn -> "Local"
                                    state.syncState.isSyncing -> "Syncing"
                                    state.syncState.isOnline -> if (state.syncState.pendingCount > 0) "${state.syncState.pendingCount}" else "Synced"
                                    else -> "Offline"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = syncColor,
                                fontSize = 10.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleHideBalances,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_hide_balance")
                    ) {
                        Icon(
                            imageVector = if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle balance visibility",
                            tint = WallettoThemeTokens.colors.secondaryText
                        )
                    }
                    IconButton(
                        onClick = onOpenCalendar,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_calendar_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = "Financial Calendar",
                            tint = WallettoThemeTokens.colors.secondaryText
                        )
                    }
                }
            }
        }

        // Hero Balance + Net Worth Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, WallettoColors.PrimaryGreen.copy(alpha = 0.4f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = if (WallettoThemeTokens.colors.isDark) {
                                    listOf(Color(0xFF0A140E), Color(0xFF13261C), Color(0xFF0D0D0D))
                                } else {
                                    listOf(Color(0xFF0E2A1B), Color(0xFF153E28), Color(0xFF0F2419))
                                }
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "AVAILABLE WALLET BALANCE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFAAB5AE),
                                letterSpacing = 1.sp
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = WallettoColors.PrimaryGreen.copy(alpha = 0.18f),
                                modifier = Modifier.clickable(onClick = onOpenWallets)
                            ) {
                                Text(
                                    text = "${state.wallets.size} Wallets",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WallettoColors.PrimaryGreenBright,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        AmountText(
                            amountPaise = snapshot.availableWalletBalancePaise,
                            hidden = hidden,
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("NET WORTH", style = MaterialTheme.typography.labelSmall, color = Color(0xFFAAB5AE))
                                AmountText(
                                    amountPaise = snapshot.netWorthPaise,
                                    hidden = hidden,
                                    color = WallettoColors.PrimaryGreenBright,
                                    fontSize = 15.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${state.selectedPeriod.label} In", style = MaterialTheme.typography.labelSmall, color = Color(0xFFAAB5AE))
                                    AmountText(
                                        amountPaise = snapshot.periodIncomePaise,
                                        hidden = hidden,
                                        color = WallettoColors.PositiveGreen,
                                        fontSize = 14.sp,
                                        compact = true
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${state.selectedPeriod.label} Out", style = MaterialTheme.typography.labelSmall, color = Color(0xFFAAB5AE))
                                    AmountText(
                                        amountPaise = snapshot.periodExpensePaise,
                                        hidden = hidden,
                                        color = WallettoColors.NegativeRed,
                                        fontSize = 14.sp,
                                        compact = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Date Filter Row
        item {
            DateFilterChipsRow(
                selectedPeriod = state.selectedPeriod,
                onSelectPeriod = { period ->
                    if (period == DateFilterPeriod.CUSTOM) showCustomRangeDialog = true
                    else onSelectPeriod(period)
                }
            )
        }

        // Quick Module Shortcuts (including dedicated Cash Sources)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickModulePill("Cash Sources", Icons.Filled.WorkOutline, WallettoColors.PrimaryGreenBright, onOpenCashSources, "shortcut_cash_sources")
                QuickModulePill("Income Folders", Icons.Filled.FolderSpecial, WallettoColors.PrimaryGreen, onOpenIncomeFolders, "shortcut_income")
                QuickModulePill("Expenses", Icons.Filled.ReceiptLong, WallettoColors.NegativeRed, onOpenExpenses, "shortcut_expenses")
                QuickModulePill("Wallets", Icons.Filled.AccountBalanceWallet, WallettoColors.TransferBlue, onOpenWallets, "shortcut_wallets")
                QuickModulePill("Budgets", Icons.Filled.PieChart, WallettoColors.WarningAmber, onOpenBudgets, "shortcut_budgets")
                QuickModulePill("Analytics", Icons.Filled.TrendingUp, WallettoColors.InfoTeal, onOpenAnalytics, "shortcut_analytics")
                QuickModulePill("Calendar", Icons.Filled.CalendarMonth, Color(0xFFAB47BC), onOpenCalendar, "shortcut_calendar")
            }
        }

        // Cash Sources Overview Card
        item {
            SectionHeader("Cash Sources", "Manage", onOpenCashSources)
            Spacer(Modifier.height(8.dp))
            WallettoCard(onClick = onOpenCashSources, modifier = Modifier.testTag("dashboard_cash_sources_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.WorkOutline, contentDescription = "Cash Sources", tint = WallettoColors.PrimaryGreenBright, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.cashSources.isEmpty()) "Create Custom Cash Sources" else "${state.cashSources.size} Active Cash Sources",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (snapshot.totalCashSourcesOverduePaise > 0L) {
                        StatusBadge("OVERDUE", WallettoColors.NegativeRed)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Total Earned", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                        AmountText(snapshot.totalCashSourcesEarnedPaise, hidden = hidden, fontSize = 14.sp, dropZeroDecimals = true)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Received", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                        AmountText(snapshot.totalCashSourcesReceivedPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 14.sp, dropZeroDecimals = true)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Pending", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                        AmountText(snapshot.totalCashSourcesPendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 14.sp, dropZeroDecimals = true)
                    }
                }
            }
        }

        // 8-KPI Financial Cards Grid (2-column structured layout)
        item {
            SectionHeader("Financial Overview")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiGridCard(
                        title = "Income Received",
                        amountPaise = snapshot.totalIncomeReceivedPaise,
                        accent = WallettoColors.PositiveGreen,
                        hidden = hidden,
                        onClick = onOpenIncomeFolders,
                        modifier = Modifier.weight(1f)
                    )
                    KpiGridCard(
                        title = "Total Expenses",
                        amountPaise = snapshot.totalExpensesPaise,
                        accent = WallettoColors.NegativeRed,
                        hidden = hidden,
                        onClick = onOpenExpenses,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiGridCard(
                        title = "Total Savings",
                        amountPaise = snapshot.totalSavingsPaise,
                        accent = WallettoColors.InfoTeal,
                        hidden = hidden,
                        onClick = onOpenSavings,
                        modifier = Modifier.weight(1f)
                    )
                    KpiGridCard(
                        title = "Pending Earnings",
                        amountPaise = snapshot.totalPendingEarningsPaise,
                        accent = WallettoColors.WarningAmber,
                        hidden = hidden,
                        onClick = onOpenCashSources,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiGridCard(
                        title = "Money Lent",
                        amountPaise = snapshot.totalMoneyLentPaise,
                        accent = WallettoColors.TransferBlue,
                        hidden = hidden,
                        onClick = onOpenDebts,
                        modifier = Modifier.weight(1f)
                    )
                    KpiGridCard(
                        title = "Money Borrowed",
                        amountPaise = snapshot.totalMoneyBorrowedPaise,
                        accent = Color(0xFFAB47BC),
                        hidden = hidden,
                        onClick = onOpenDebts,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiGridCard(
                        title = "Outstanding Receivables",
                        amountPaise = snapshot.outstandingReceivablesPaise,
                        accent = WallettoColors.PositiveGreen,
                        hidden = hidden,
                        onClick = onOpenDebts,
                        modifier = Modifier.weight(1f)
                    )
                    KpiGridCard(
                        title = "Outstanding Liabilities",
                        amountPaise = snapshot.outstandingLiabilitiesPaise,
                        accent = WallettoColors.NegativeRed,
                        hidden = hidden,
                        onClick = onOpenDebts,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Income vs Expense Chart
        item {
            WallettoCard(onClick = onOpenAnalytics) {
                SectionHeader("Income vs Expense (6M)", "Analytics", onOpenAnalytics)
                Spacer(Modifier.height(10.dp))
                IncomeVsExpenseChart(points = snapshot.monthlySeries)
            }
        }

        // Pending Earnings Overview (Cash Sources + Income Folders)
        item {
            val pendingCash = snapshot.cashEarningDetails.filter { it.pendingPaise > 0L }
            val pendingFolders = snapshot.earningDetails.filter { it.pendingPaise > 0L }
            SectionHeader("Pending Earnings", "Manage", if (pendingCash.isNotEmpty()) onOpenCashSources else onOpenIncomeFolders)
            Spacer(Modifier.height(8.dp))
            if (pendingCash.isEmpty() && pendingFolders.isEmpty()) {
                WallettoCard(onClick = onOpenCashSources) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.HourglassBottom, contentDescription = null, tint = WallettoColors.PrimaryGreen)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("All earnings settled", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Pending Cash Sources & invoices appear here without inflating your wallet balance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WallettoThemeTokens.colors.secondaryText
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pendingCash.take(3).forEach { item ->
                        WallettoCard(onClick = onOpenCashSources, contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.sourceName} • ${item.earning.customerName.ifBlank { item.earning.personName }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.earning.serviceDescription,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WallettoThemeTokens.colors.secondaryText,
                                        maxLines = 1
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    AmountText(item.pendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 14.sp, dropZeroDecimals = true)
                                    if (item.isOverdue) {
                                        StatusBadge("OVERDUE", WallettoColors.NegativeRed)
                                    } else {
                                        StatusBadge("PENDING", WallettoColors.WarningAmber)
                                    }
                                }
                            }
                        }
                    }
                    pendingFolders.take(2).forEach { item ->
                        WallettoCard(onClick = onOpenIncomeFolders, contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.earning.customerName.ifBlank { item.earning.serviceDescription },
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        item.earning.serviceDescription,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WallettoThemeTokens.colors.secondaryText,
                                        maxLines = 1
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    AmountText(item.pendingPaise, hidden = hidden, color = WallettoColors.WarningAmber, fontSize = 14.sp, dropZeroDecimals = true)
                                    if (item.isOverdue) {
                                        StatusBadge("OVERDUE", WallettoColors.NegativeRed)
                                    } else {
                                        StatusBadge("PENDING", WallettoColors.WarningAmber)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Savings Goals Overview
        item {
            SectionHeader("Savings Goals", "View All", onOpenSavings)
            Spacer(Modifier.height(8.dp))
            if (snapshot.savingsSummaries.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Filled.Savings,
                    title = "No Savings Goals Yet",
                    subtitle = "Create custom folders like Emergency Fund, New Laptop, or Travel.",
                    actionLabel = "Open Savings",
                    onActionClick = onOpenSavings
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.savingsSummaries.take(2).forEach { s ->
                        WallettoCard(onClick = onOpenSavings, contentPadding = PaddingValues(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(s.goal.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${String.format("%.0f", s.completionPercent)}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WallettoColors.PrimaryGreen
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            AnimatedEmeraldProgressBar(progress = (s.completionPercent / 100.0).toFloat())
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                AmountText(s.currentSavedPaise, hidden = hidden, fontSize = 13.sp, color = WallettoColors.PrimaryGreen)
                                AmountText(s.goal.targetAmountPaise, hidden = hidden, fontSize = 12.sp, color = WallettoThemeTokens.colors.secondaryText)
                            }
                        }
                    }
                }
            }
        }

        // Budget Overview
        if (snapshot.budgetSummaries.isNotEmpty()) {
            item {
                SectionHeader("Budgets", "Manage", onOpenBudgets)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.budgetSummaries.take(2).forEach { b ->
                        val barColor = when {
                            b.usagePercent >= 100 -> WallettoColors.NegativeRed
                            b.usagePercent >= 75 -> WallettoColors.WarningAmber
                            else -> WallettoColors.PrimaryGreen
                        }
                        WallettoCard(onClick = onOpenBudgets, contentPadding = PaddingValues(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(b.budget.name, style = MaterialTheme.typography.titleSmall)
                                Text("${String.format("%.0f", b.usagePercent)}%", style = MaterialTheme.typography.labelMedium, color = barColor)
                            }
                            Spacer(Modifier.height(8.dp))
                            AnimatedEmeraldProgressBar(progress = (b.usagePercent / 100.0).toFloat(), barColor = barColor)
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                AmountText(b.spentPaise, hidden = hidden, fontSize = 12.sp, color = barColor)
                                AmountText(b.budget.amountPaise, hidden = hidden, fontSize = 12.sp, color = WallettoThemeTokens.colors.secondaryText)
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            SectionHeader("Recent Transactions", "View All", onOpenTransactions)
            Spacer(Modifier.height(8.dp))
            if (state.transactions.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Filled.SwapHoriz,
                    title = "No Transactions Yet",
                    subtitle = "Tap the green + button below to add income, expenses, lending, or savings.",
                    actionLabel = "Quick Add",
                    onActionClick = onQuickAddClick
                )
            } else {
                val walletMap = state.wallets.associateBy { it.id }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.transactions.take(5).forEach { tx ->
                        TransactionRowCard(
                            tx = tx,
                            walletName = walletMap[tx.walletId]?.name ?: "Wallet",
                            hidden = hidden,
                            onClick = onOpenTransactions
                        )
                    }
                }
            }
        }
    }

    if (showCustomRangeDialog) {
        var startMillis by remember { mutableLongStateOf(state.customStartMillis ?: DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH).startMillis) }
        var endMillis by remember { mutableLongStateOf(state.customEndMillis ?: System.currentTimeMillis()) }
        AlertDialog(
            onDismissRequest = { showCustomRangeDialog = false },
            title = { Text("Custom Date Range") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DatePickerFieldButton("Start Date", startMillis, onDateSelected = { if (it != null) startMillis = it })
                    DatePickerFieldButton("End Date", endMillis, onDateSelected = { if (it != null) endMillis = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetCustomRange(startMillis, endMillis)
                    showCustomRangeDialog = false
                }) { Text("Apply", color = WallettoColors.PrimaryGreen) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRangeDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun QuickModulePill(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = WallettoThemeTokens.colors.cardBackground,
        border = BorderStroke(1.dp, WallettoThemeTokens.colors.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun KpiGridCard(
    title: String,
    amountPaise: Long,
    accent: Color,
    hidden: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    WallettoCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = WallettoThemeTokens.colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        AmountText(
            amountPaise = amountPaise,
            hidden = hidden,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
            dropZeroDecimals = true
        )
    }
}

@Composable
fun TransactionRowCard(
    tx: TransactionEntity,
    walletName: String,
    hidden: Boolean,
    onClick: () -> Unit
) {
    val (icon, color, isCredit) = when (tx.type) {
        TransactionType.INCOME_RECEIVED -> Triple(Icons.Filled.ArrowDownward, WallettoColors.PositiveGreen, true)
        TransactionType.EXPENSE -> Triple(Icons.Filled.ArrowUpward, WallettoColors.NegativeRed, false)
        TransactionType.WALLET_TRANSFER -> Triple(Icons.Filled.SwapHoriz, WallettoColors.TransferBlue, null)
        TransactionType.LENDING_GIVEN -> Triple(Icons.Filled.ArrowUpward, WallettoColors.WarningAmber, false)
        TransactionType.LENDING_REPAYMENT -> Triple(Icons.Filled.ArrowDownward, WallettoColors.PositiveGreen, true)
        TransactionType.BORROWING_RECEIVED -> Triple(Icons.Filled.ArrowDownward, Color(0xFFAB47BC), true)
        TransactionType.BORROWING_REPAYMENT -> Triple(Icons.Filled.ArrowUpward, Color(0xFFAB47BC), false)
        TransactionType.SAVINGS_CONTRIBUTION -> Triple(Icons.Filled.Savings, WallettoColors.InfoTeal, false)
        TransactionType.SAVINGS_WITHDRAWAL -> Triple(Icons.Filled.Savings, WallettoColors.InfoTeal, true)
        else -> Triple(Icons.Filled.SwapHoriz, WallettoColors.PrimaryGreen, null)
    }

    WallettoCard(onClick = onClick, contentPadding = PaddingValues(13.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = tx.type, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.description.ifBlank { tx.type.replace("_", " ") },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildString {
                    append(walletName)
                    if (tx.relatedPerson.isNotBlank()) append(" • ${tx.relatedPerson}")
                    append(" • ${DateUtils.formatShortDate(tx.dateMillis)}")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = WallettoThemeTokens.colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                val signedAmount = when (isCredit) {
                    true -> tx.amountPaise
                    false -> -tx.amountPaise
                    null -> tx.amountPaise
                }
                AmountText(
                    amountPaise = signedAmount,
                    hidden = hidden,
                    color = when (isCredit) {
                        true -> WallettoColors.PositiveGreen
                        false -> WallettoColors.NegativeRed
                        null -> WallettoColors.TransferBlue
                    },
                    fontSize = 14.sp,
                    showSign = isCredit != null,
                    dropZeroDecimals = true
                )
                Text(
                    text = tx.type.replace("_", " "),
                    style = MaterialTheme.typography.labelSmall,
                    color = WallettoThemeTokens.colors.secondaryText,
                    fontSize = 9.sp
                )
            }
        }
    }
}
