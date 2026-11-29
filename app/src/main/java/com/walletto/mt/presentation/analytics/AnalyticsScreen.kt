package com.walletto.mt.presentation.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.AnimatedEmeraldProgressBar
import com.walletto.mt.core.design.CategoryDonutChart
import com.walletto.mt.core.design.DateFilterChipsRow
import com.walletto.mt.core.design.IconCatalog
import com.walletto.mt.core.design.IncomeVsExpenseChart
import com.walletto.mt.core.design.LineTrendChart
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.design.WeeklySpendingChart
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.utils.DateFilterPeriod
import com.walletto.mt.presentation.WallettoUiState

@Composable
fun AnalyticsScreen(
    state: WallettoUiState,
    onBack: () -> Unit,
    onSelectPeriod: (DateFilterPeriod) -> Unit
) {
    val s = LocalAppStrings.current
    val snapshot = state.snapshot
    val hidden = state.preferences.hideBalances

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = s.financialAnalytics,
            subtitle = s.analyticsSubtitle,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                DateFilterChipsRow(
                    selectedPeriod = state.selectedPeriod,
                    onSelectPeriod = { if (it != DateFilterPeriod.CUSTOM) onSelectPeriod(it) }
                )
            }

            // 1. Income vs Expense
            item {
                WallettoCard {
                    Text("1. Income vs Expense (6 Months)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    IncomeVsExpenseChart(points = snapshot.monthlySeries)
                }
            }

            // 2. Monthly Income Growth
            item {
                WallettoCard {
                    Text("2. Monthly Income Growth", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    LineTrendChart(
                        labels = snapshot.monthlySeries.map { it.label },
                        valuesPaise = snapshot.monthlySeries.map { it.incomePaise },
                        lineColor = WallettoColors.PrimaryGreen
                    )
                }
            }

            // 3. Weekly Spending
            item {
                WallettoCard {
                    Text("3. Weekly Spending (Last 7 Days)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    WeeklySpendingChart(days = snapshot.weeklySpending)
                }
            }

            // 4. Savings Growth
            item {
                WallettoCard {
                    Text("4. Monthly Savings Net Flow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    LineTrendChart(
                        labels = snapshot.monthlySeries.map { it.label },
                        valuesPaise = snapshot.monthlySeries.map { it.savingsPaise },
                        lineColor = WallettoColors.InfoTeal
                    )
                }
            }

            // 5. Category-wise Expense Distribution
            item {
                WallettoCard {
                    Text("5. Category-wise Expense Distribution", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    CategoryDonutChart(
                        items = snapshot.expenseBreakdown,
                        totalPaise = snapshot.periodExpensePaise,
                        hideBalances = hidden
                    )
                }
            }

            // 6. Income Folder Comparison
            item {
                val maxFolder = (snapshot.folderSummaries.maxOfOrNull { it.totalEarningsPaise } ?: 1L).coerceAtLeast(1L)
                WallettoCard {
                    Text("6. Income Folder Comparison", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    if (snapshot.folderSummaries.isEmpty()) {
                        Text("No income folders yet.", style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            snapshot.folderSummaries.sortedByDescending { it.totalEarningsPaise }.forEach { f ->
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(f.folder.name, style = MaterialTheme.typography.bodyMedium)
                                        AmountText(f.totalEarningsPaise, hidden = hidden, fontSize = 13.sp, dropZeroDecimals = true)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    AnimatedEmeraldProgressBar(
                                        progress = (f.totalEarningsPaise.toFloat() / maxFolder.toFloat()),
                                        barColor = IconCatalog.colorFromHex(f.folder.colorHex),
                                        height = 6.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7, 8, 9. Pending Earnings, Lending & Borrowing Overview
            item {
                WallettoCard {
                    Text("7. Pending Earnings & Debt Position", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    AnalyticsMetricRow(s.pendingEarnings, snapshot.totalPendingEarningsPaise, WallettoColors.WarningAmber, hidden)
                    Spacer(Modifier.height(8.dp))
                    AnalyticsMetricRow("Overdue Pending Earnings", snapshot.overduePendingEarningsPaise, WallettoColors.NegativeRed, hidden)
                    Spacer(Modifier.height(8.dp))
                    AnalyticsMetricRow("Money Lent (Receivables)", snapshot.outstandingReceivablesPaise, WallettoColors.PositiveGreen, hidden)
                    Spacer(Modifier.height(8.dp))
                    AnalyticsMetricRow("Money Borrowed (Liabilities)", snapshot.outstandingLiabilitiesPaise, WallettoColors.NegativeRed, hidden)
                    Spacer(Modifier.height(8.dp))
                    AnalyticsMetricRow("Calculated Net Worth", snapshot.netWorthPaise, WallettoColors.PrimaryGreenBright, hidden)
                }
            }

            // 10. Monthly Cash Flow
            item {
                WallettoCard {
                    Text("8. Monthly Net Cash Flow (Income − Expense)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    LineTrendChart(
                        labels = snapshot.monthlySeries.map { it.label },
                        valuesPaise = snapshot.monthlySeries.map { it.netCashFlowPaise },
                        lineColor = WallettoColors.TransferBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsMetricRow(
    label: String,
    amountPaise: Long,
    accent: androidx.compose.ui.graphics.Color,
    hidden: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = WallettoThemeTokens.colors.secondaryText)
        AmountText(amountPaise = amountPaise, hidden = hidden, color = accent, fontSize = 15.sp, dropZeroDecimals = true)
    }
}
