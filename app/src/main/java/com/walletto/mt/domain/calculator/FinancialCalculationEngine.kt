package com.walletto.mt.domain.calculator

import com.walletto.mt.core.database.BorrowingEntity
import com.walletto.mt.core.database.BorrowingRepaymentEntity
import com.walletto.mt.core.database.BudgetEntity
import com.walletto.mt.core.database.CashEarningEntity
import com.walletto.mt.core.database.CashEarningPaymentEntity
import com.walletto.mt.core.database.CashEarningStatus
import com.walletto.mt.core.database.CashSourceEntity
import com.walletto.mt.core.database.EarningEntity
import com.walletto.mt.core.database.EarningPaymentEntity
import com.walletto.mt.core.database.EarningStatus
import com.walletto.mt.core.database.ExpenseCategoryEntity
import com.walletto.mt.core.database.IncomeFolderEntity
import com.walletto.mt.core.database.LendingEntity
import com.walletto.mt.core.database.LendingRepaymentEntity
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.SavingsTransactionEntity
import com.walletto.mt.core.database.SavingsTxType
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.utils.DateFilterPeriod
import com.walletto.mt.core.utils.DateRange
import com.walletto.mt.core.utils.DateUtils
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WalletSummary(
    val wallet: WalletEntity,
    val balancePaise: Long,
    val totalInPaise: Long,
    val totalOutPaise: Long
)

data class EarningWithPayments(
    val earning: EarningEntity,
    val payments: List<EarningPaymentEntity>,
    val paidPaise: Long,
    val pendingPaise: Long,
    val derivedStatus: String,
    val isOverdue: Boolean
)

data class IncomeFolderSummary(
    val folder: IncomeFolderEntity,
    val totalEarningsPaise: Long,
    val totalReceivedPaise: Long,
    val totalPendingPaise: Long,
    val monthlyEarningsPaise: Long,
    val earningCount: Int,
    val overdueCount: Int
)

data class CashEarningWithPayments(
    val earning: CashEarningEntity,
    val sourceName: String,
    val sourceColorHex: String,
    val payments: List<CashEarningPaymentEntity>,
    val paidPaise: Long,
    val pendingPaise: Long,
    val derivedStatus: String,
    val isOverdue: Boolean
)

data class CashSourceSummary(
    val source: CashSourceEntity,
    val totalEarningsPaise: Long,
    val totalReceivedPaise: Long,
    val totalPendingPaise: Long,
    val overdueEarningsPaise: Long,
    val monthlyEarningsPaise: Long,
    val recordCount: Int,
    val overdueCount: Int,
    val recentPayments: List<CashEarningPaymentEntity>
)

data class LendingSummaryItem(
    val lending: LendingEntity,
    val repayments: List<LendingRepaymentEntity>,
    val receivedBackPaise: Long,
    val remainingPaise: Long,
    val isSettled: Boolean,
    val isOverdue: Boolean
)

data class BorrowingSummaryItem(
    val borrowing: BorrowingEntity,
    val repayments: List<BorrowingRepaymentEntity>,
    val repaidPaise: Long,
    val remainingPaise: Long,
    val isSettled: Boolean,
    val isOverdue: Boolean
)

data class SavingsGoalSummary(
    val goal: SavingsGoalEntity,
    val transactions: List<SavingsTransactionEntity>,
    val currentSavedPaise: Long,
    val remainingPaise: Long,
    val completionPercent: Double,
    val monthlyGrowthPaise: Long
)

data class BudgetSummary(
    val budget: BudgetEntity,
    val categoryName: String,
    val categoryColorHex: String,
    val spentPaise: Long,
    val remainingPaise: Long,
    val usagePercent: Double,
    val highestTriggeredThreshold: Int?
)

data class CategoryBreakdown(
    val categoryId: Long?,
    val name: String,
    val colorHex: String,
    val amountPaise: Long,
    val sharePercent: Double
)

data class MonthlyChartPoint(
    val label: String,
    val yearMonth: YearMonth,
    val incomePaise: Long,
    val expensePaise: Long,
    val savingsPaise: Long,
    val netCashFlowPaise: Long
)

data class DailySpendingPoint(
    val label: String,
    val date: LocalDate,
    val expensePaise: Long
)

data class FinancialDashboardSnapshot(
    val availableWalletBalancePaise: Long,
    val totalIncomeReceivedPaise: Long,
    val totalExpensesPaise: Long,
    val totalSavingsPaise: Long,
    val totalPendingEarningsPaise: Long,
    val totalCashSourcesEarnedPaise: Long,
    val totalCashSourcesReceivedPaise: Long,
    val totalCashSourcesPendingPaise: Long,
    val totalCashSourcesOverduePaise: Long,
    val totalMoneyLentPaise: Long,
    val totalMoneyBorrowedPaise: Long,
    val outstandingReceivablesPaise: Long,
    val outstandingLiabilitiesPaise: Long,
    val netWorthPaise: Long,
    val periodIncomePaise: Long,
    val periodExpensePaise: Long,
    val dailyExpensePaise: Long,
    val overduePendingEarningsPaise: Long,
    val overdueLendingPaise: Long,
    val overdueBorrowingPaise: Long,
    val walletSummaries: List<WalletSummary>,
    val folderSummaries: List<IncomeFolderSummary>,
    val earningDetails: List<EarningWithPayments>,
    val cashSourceSummaries: List<CashSourceSummary>,
    val cashEarningDetails: List<CashEarningWithPayments>,
    val lendingItems: List<LendingSummaryItem>,
    val borrowingItems: List<BorrowingSummaryItem>,
    val savingsSummaries: List<SavingsGoalSummary>,
    val budgetSummaries: List<BudgetSummary>,
    val expenseBreakdown: List<CategoryBreakdown>,
    val monthlySeries: List<MonthlyChartPoint>,
    val weeklySpending: List<DailySpendingPoint>
)

/**
 * Centralized, pure, deterministic Financial Calculation Engine.
 * Single Source of Truth for all balances, Cash Sources, receivables, liabilities, savings, and net worth.
 * Operates exclusively in integer paise (Long) — zero floating-point currency math.
 */
object FinancialCalculationEngine {

    /**
     * Formula A: Available Wallet Balance for a single wallet.
     * Pending earnings (Income Folders or Cash Sources) NEVER affect Available Wallet Balance.
     * Only received payments recorded as INCOME_RECEIVED transactions increase the wallet balance once.
     */
    fun calculateWalletBalance(
        wallet: WalletEntity,
        transactions: List<TransactionEntity>
    ): Long {
        var balance = wallet.initialBalancePaise
        for (tx in transactions) {
            if (tx.isDeleted) continue
            when (tx.type) {
                TransactionType.INCOME_RECEIVED,
                TransactionType.BORROWING_RECEIVED,
                TransactionType.LENDING_REPAYMENT,
                TransactionType.SAVINGS_WITHDRAWAL -> {
                    if (tx.walletId == wallet.id) balance += tx.amountPaise
                }
                TransactionType.EXPENSE,
                TransactionType.LENDING_GIVEN,
                TransactionType.BORROWING_REPAYMENT,
                TransactionType.SAVINGS_CONTRIBUTION -> {
                    if (tx.walletId == wallet.id) balance -= tx.amountPaise
                }
                TransactionType.WALLET_TRANSFER -> {
                    if (tx.walletId == wallet.id) balance -= tx.amountPaise
                    if (tx.targetWalletId == wallet.id) balance += tx.amountPaise
                }
            }
        }
        return balance
    }

    fun calculateCombinedWalletBalance(
        wallets: List<WalletEntity>,
        transactions: List<TransactionEntity>
    ): Long = wallets.filterNot { it.isDeleted }.sumOf { calculateWalletBalance(it, transactions) }

    fun calculateEarningWithPayments(
        earning: EarningEntity,
        allPayments: List<EarningPaymentEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): EarningWithPayments {
        val payments = allPayments.filter { !it.isDeleted && it.earningId == earning.id }
        val paid = payments.sumOf { it.amountPaise }
        val pending = (earning.totalAmountPaise - paid).coerceAtLeast(0L)
        val status = when {
            pending == 0L && earning.totalAmountPaise > 0L -> EarningStatus.RECEIVED
            paid > 0L && pending > 0L -> EarningStatus.PARTIALLY_RECEIVED
            else -> EarningStatus.PENDING
        }
        val overdue = pending > 0L && DateUtils.isOverdue(earning.expectedPaymentDateMillis, nowMillis)
        return EarningWithPayments(
            earning = earning,
            payments = payments,
            paidPaise = paid,
            pendingPaise = pending,
            derivedStatus = status,
            isOverdue = overdue
        )
    }

    fun calculateTotalPendingEarnings(
        earnings: List<EarningEntity>,
        earningPayments: List<EarningPaymentEntity>
    ): Long = earnings.filterNot { it.isDeleted }.sumOf { earning ->
        val paid = earningPayments.filter { !it.isDeleted && it.earningId == earning.id }.sumOf { it.amountPaise }
        (earning.totalAmountPaise - paid).coerceAtLeast(0L)
    }

    /**
     * Cash Sources Calculation:
     * - Paid = Sum of all CashEarningPaymentEntity for this earning
     * - Pending = (Total - Paid).coerceAtLeast(0)
     * - Status = RECEIVED | PARTIALLY_RECEIVED | OVERDUE | PENDING
     * - Never increases available wallet balance while pending.
     */
    fun calculateCashEarningWithPayments(
        earning: CashEarningEntity,
        allPayments: List<CashEarningPaymentEntity>,
        sourceName: String = "",
        sourceColorHex: String = "#00B04F",
        nowMillis: Long = System.currentTimeMillis()
    ): CashEarningWithPayments {
        val payments = allPayments
            .filter { !it.isDeleted && it.cashEarningId == earning.id }
            .sortedByDescending { it.paymentDateMillis }
        val paid = payments.sumOf { it.amountPaise }
        val pending = (earning.totalAmountPaise - paid).coerceAtLeast(0L)
        val overdue = pending > 0L && (
            DateUtils.isOverdue(earning.expectedPaymentDateMillis, nowMillis) ||
                earning.status == CashEarningStatus.OVERDUE
            )
        val derivedStatus = when {
            pending == 0L && earning.totalAmountPaise > 0L -> CashEarningStatus.RECEIVED
            paid > 0L && pending > 0L -> CashEarningStatus.PARTIALLY_RECEIVED
            overdue -> CashEarningStatus.OVERDUE
            else -> CashEarningStatus.PENDING
        }
        return CashEarningWithPayments(
            earning = earning,
            sourceName = sourceName,
            sourceColorHex = sourceColorHex,
            payments = payments,
            paidPaise = paid,
            pendingPaise = pending,
            derivedStatus = derivedStatus,
            isOverdue = overdue
        )
    }

    fun calculateCashSourceSummary(
        source: CashSourceEntity,
        cashEarnings: List<CashEarningEntity>,
        cashPayments: List<CashEarningPaymentEntity>,
        currentMonthRange: DateRange = DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH),
        nowMillis: Long = System.currentTimeMillis()
    ): CashSourceSummary {
        val details = cashEarnings
            .filter { !it.isDeleted && it.sourceId == source.id }
            .map { calculateCashEarningWithPayments(it, cashPayments, source.name, source.colorHex, nowMillis) }
        val earningIds = details.map { it.earning.id }.toSet()
        val recentPayments = cashPayments
            .filter { !it.isDeleted && it.cashEarningId in earningIds }
            .sortedByDescending { it.paymentDateMillis }
            .take(15)
        return CashSourceSummary(
            source = source,
            totalEarningsPaise = details.sumOf { it.earning.totalAmountPaise },
            totalReceivedPaise = details.sumOf { it.paidPaise },
            totalPendingPaise = details.sumOf { it.pendingPaise },
            overdueEarningsPaise = details.filter { it.isOverdue }.sumOf { it.pendingPaise },
            monthlyEarningsPaise = details
                .filter { currentMonthRange.contains(it.earning.dateMillis) }
                .sumOf { it.earning.totalAmountPaise },
            recordCount = details.size,
            overdueCount = details.count { it.isOverdue },
            recentPayments = recentPayments
        )
    }

    fun calculateLendingSummary(
        lending: LendingEntity,
        allRepayments: List<LendingRepaymentEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): LendingSummaryItem {
        val repayments = allRepayments.filter { !it.isDeleted && it.lendingId == lending.id }
        val receivedBack = repayments.sumOf { it.amountPaise }
        val remaining = (lending.amountPaise - receivedBack).coerceAtLeast(0L)
        val settled = remaining == 0L
        val overdue = !settled && DateUtils.isOverdue(lending.expectedReturnDateMillis, nowMillis)
        return LendingSummaryItem(
            lending = lending,
            repayments = repayments,
            receivedBackPaise = receivedBack,
            remainingPaise = remaining,
            isSettled = settled,
            isOverdue = overdue
        )
    }

    fun calculateOutstandingReceivables(
        lendings: List<LendingEntity>,
        repayments: List<LendingRepaymentEntity>
    ): Long = lendings.filterNot { it.isDeleted }.sumOf { l ->
        val paid = repayments.filter { !it.isDeleted && it.lendingId == l.id }.sumOf { it.amountPaise }
        (l.amountPaise - paid).coerceAtLeast(0L)
    }

    fun calculateBorrowingSummary(
        borrowing: BorrowingEntity,
        allRepayments: List<BorrowingRepaymentEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): BorrowingSummaryItem {
        val repayments = allRepayments.filter { !it.isDeleted && it.borrowingId == borrowing.id }
        val repaid = repayments.sumOf { it.amountPaise }
        val remaining = (borrowing.amountPaise - repaid).coerceAtLeast(0L)
        val settled = remaining == 0L
        val overdue = !settled && DateUtils.isOverdue(borrowing.expectedRepaymentDateMillis, nowMillis)
        return BorrowingSummaryItem(
            borrowing = borrowing,
            repayments = repayments,
            repaidPaise = repaid,
            remainingPaise = remaining,
            isSettled = settled,
            isOverdue = overdue
        )
    }

    fun calculateOutstandingLiabilities(
        borrowings: List<BorrowingEntity>,
        repayments: List<BorrowingRepaymentEntity>
    ): Long = borrowings.filterNot { it.isDeleted }.sumOf { b ->
        val paid = repayments.filter { !it.isDeleted && it.borrowingId == b.id }.sumOf { it.amountPaise }
        (b.amountPaise - paid).coerceAtLeast(0L)
    }

    fun calculateSavingsGoalSummary(
        goal: SavingsGoalEntity,
        allSavingsTxns: List<SavingsTransactionEntity>,
        currentMonthRange: DateRange = DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH)
    ): SavingsGoalSummary {
        val txns = allSavingsTxns.filter { !it.isDeleted && it.goalId == goal.id }
        val netDelta = txns.sumOf { tx ->
            if (tx.type == SavingsTxType.CONTRIBUTION) tx.amountPaise else -tx.amountPaise
        }
        val current = (goal.initialAmountPaise + netDelta).coerceAtLeast(0L)
        val remaining = (goal.targetAmountPaise - current).coerceAtLeast(0L)
        val percent = if (goal.targetAmountPaise > 0L) {
            (current.toDouble() / goal.targetAmountPaise.toDouble()) * 100.0
        } else {
            0.0
        }
        val monthlyGrowth = txns
            .filter { currentMonthRange.contains(it.dateMillis) }
            .sumOf { tx ->
                if (tx.type == SavingsTxType.CONTRIBUTION) tx.amountPaise else -tx.amountPaise
            }
        return SavingsGoalSummary(
            goal = goal,
            transactions = txns,
            currentSavedPaise = current,
            remainingPaise = remaining,
            completionPercent = percent,
            monthlyGrowthPaise = monthlyGrowth
        )
    }

    fun calculateTotalSavings(
        goals: List<SavingsGoalEntity>,
        savingsTxns: List<SavingsTransactionEntity>
    ): Long = goals.filterNot { it.isDeleted }.sumOf { calculateSavingsGoalSummary(it, savingsTxns).currentSavedPaise }

    fun calculateNetWorth(
        availableWalletBalancePaise: Long,
        totalSavingsPaise: Long,
        outstandingReceivablesPaise: Long,
        outstandingLiabilitiesPaise: Long
    ): Long = (availableWalletBalancePaise + totalSavingsPaise + outstandingReceivablesPaise) - outstandingLiabilitiesPaise

    fun calculateBudgetSummary(
        budget: BudgetEntity,
        transactions: List<TransactionEntity>,
        categories: List<ExpenseCategoryEntity>
    ): BudgetSummary {
        val spent = transactions
            .filter { tx ->
                !tx.isDeleted &&
                    tx.type == TransactionType.EXPENSE &&
                    tx.dateMillis in budget.startDateMillis..budget.endDateMillis &&
                    (budget.categoryId == null || tx.categoryId == budget.categoryId)
            }
            .sumOf { it.amountPaise }
        val remaining = budget.amountPaise - spent
        val usagePercent = if (budget.amountPaise > 0L) {
            (spent.toDouble() / budget.amountPaise.toDouble()) * 100.0
        } else {
            0.0
        }
        val thresholds = budget.alertThresholdsCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .sorted()
        val triggered = thresholds.lastOrNull { usagePercent >= it.toDouble() }
        val category = categories.firstOrNull { it.id == budget.categoryId }
        return BudgetSummary(
            budget = budget,
            categoryName = category?.name ?: "All Expenses",
            categoryColorHex = category?.colorHex ?: "#00B04F",
            spentPaise = spent,
            remainingPaise = remaining,
            usagePercent = usagePercent,
            highestTriggeredThreshold = triggered
        )
    }

    fun buildDashboardSnapshot(
        wallets: List<WalletEntity>,
        transactions: List<TransactionEntity>,
        incomeFolders: List<IncomeFolderEntity>,
        earnings: List<EarningEntity>,
        earningPayments: List<EarningPaymentEntity>,
        expenseCategories: List<ExpenseCategoryEntity>,
        lendings: List<LendingEntity>,
        lendingRepayments: List<LendingRepaymentEntity>,
        borrowings: List<BorrowingEntity>,
        borrowingRepayments: List<BorrowingRepaymentEntity>,
        savingsGoals: List<SavingsGoalEntity>,
        savingsTransactions: List<SavingsTransactionEntity>,
        budgets: List<BudgetEntity>,
        activeDateRange: DateRange,
        cashSources: List<CashSourceEntity> = emptyList(),
        cashEarnings: List<CashEarningEntity> = emptyList(),
        cashEarningPayments: List<CashEarningPaymentEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): FinancialDashboardSnapshot {
        val activeTxns = transactions.filterNot { it.isDeleted }
        val walletSummaries = wallets.filterNot { it.isDeleted }.map { wallet ->
            val balance = calculateWalletBalance(wallet, activeTxns)
            val totalIn = activeTxns.sumOf { tx ->
                when (tx.type) {
                    TransactionType.INCOME_RECEIVED,
                    TransactionType.BORROWING_RECEIVED,
                    TransactionType.LENDING_REPAYMENT,
                    TransactionType.SAVINGS_WITHDRAWAL -> if (tx.walletId == wallet.id) tx.amountPaise else 0L
                    TransactionType.WALLET_TRANSFER -> if (tx.targetWalletId == wallet.id) tx.amountPaise else 0L
                    else -> 0L
                }
            }
            val totalOut = activeTxns.sumOf { tx ->
                when (tx.type) {
                    TransactionType.EXPENSE,
                    TransactionType.LENDING_GIVEN,
                    TransactionType.BORROWING_REPAYMENT,
                    TransactionType.SAVINGS_CONTRIBUTION,
                    TransactionType.WALLET_TRANSFER -> if (tx.walletId == wallet.id) tx.amountPaise else 0L
                    else -> 0L
                }
            }
            WalletSummary(wallet, balance, totalIn, totalOut)
        }

        val availableWalletBalance = walletSummaries.sumOf { it.balancePaise }

        val periodTxns = activeTxns.filter { activeDateRange.contains(it.dateMillis) }
        val periodIncome = periodTxns
            .filter { it.type == TransactionType.INCOME_RECEIVED }
            .sumOf { it.amountPaise }
        val periodExpense = periodTxns
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountPaise }

        val totalIncomeReceived = activeTxns
            .filter { it.type == TransactionType.INCOME_RECEIVED }
            .sumOf { it.amountPaise }
        val totalExpenses = activeTxns
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountPaise }

        val todayRange = DateUtils.rangeForPeriod(DateFilterPeriod.TODAY)
        val dailyExpense = activeTxns
            .filter { it.type == TransactionType.EXPENSE && todayRange.contains(it.dateMillis) }
            .sumOf { it.amountPaise }

        val earningDetails = earnings.filterNot { it.isDeleted }.map {
            calculateEarningWithPayments(it, earningPayments, nowMillis)
        }
        val currentMonthRange = DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH)
        val folderSummaries = incomeFolders.filterNot { it.isDeleted }.map { folder ->
            val folderEarnings = earningDetails.filter { it.earning.folderId == folder.id }
            IncomeFolderSummary(
                folder = folder,
                totalEarningsPaise = folderEarnings.sumOf { it.earning.totalAmountPaise },
                totalReceivedPaise = folderEarnings.sumOf { it.paidPaise },
                totalPendingPaise = folderEarnings.sumOf { it.pendingPaise },
                monthlyEarningsPaise = folderEarnings
                    .filter { currentMonthRange.contains(it.earning.dateMillis) }
                    .sumOf { it.earning.totalAmountPaise },
                earningCount = folderEarnings.size,
                overdueCount = folderEarnings.count { it.isOverdue }
            )
        }

        // Cash Sources calculations
        val activeCashSources = cashSources.filterNot { it.isDeleted }
        val sourceMap = activeCashSources.associateBy { it.id }
        val cashEarningDetails = cashEarnings.filterNot { it.isDeleted }.map { ce ->
            val src = sourceMap[ce.sourceId]
            calculateCashEarningWithPayments(
                earning = ce,
                allPayments = cashEarningPayments,
                sourceName = src?.name ?: "Cash Source",
                sourceColorHex = src?.colorHex ?: "#00B04F",
                nowMillis = nowMillis
            )
        }
        val cashSourceSummaries = activeCashSources.map { src ->
            calculateCashSourceSummary(src, cashEarnings, cashEarningPayments, currentMonthRange, nowMillis)
        }
        val totalCashSourcesEarned = cashEarningDetails.sumOf { it.earning.totalAmountPaise }
        val totalCashSourcesReceived = cashEarningDetails.sumOf { it.paidPaise }
        val totalCashSourcesPending = cashEarningDetails.sumOf { it.pendingPaise }
        val totalCashSourcesOverdue = cashEarningDetails.filter { it.isOverdue }.sumOf { it.pendingPaise }

        val totalPendingEarnings = earningDetails.sumOf { it.pendingPaise } + totalCashSourcesPending
        val overduePendingEarnings = earningDetails.filter { it.isOverdue }.sumOf { it.pendingPaise } + totalCashSourcesOverdue

        val lendingItems = lendings.filterNot { it.isDeleted }.map { calculateLendingSummary(it, lendingRepayments, nowMillis) }
        val totalMoneyLent = lendings.filterNot { it.isDeleted }.sumOf { it.amountPaise }
        val outstandingReceivables = lendingItems.sumOf { it.remainingPaise }
        val overdueLending = lendingItems.filter { it.isOverdue }.sumOf { it.remainingPaise }

        val borrowingItems = borrowings.filterNot { it.isDeleted }.map { calculateBorrowingSummary(it, borrowingRepayments, nowMillis) }
        val totalMoneyBorrowed = borrowings.filterNot { it.isDeleted }.sumOf { it.amountPaise }
        val outstandingLiabilities = borrowingItems.sumOf { it.remainingPaise }
        val overdueBorrowing = borrowingItems.filter { it.isOverdue }.sumOf { it.remainingPaise }

        val savingsSummaries = savingsGoals.filterNot { it.isDeleted }.map { calculateSavingsGoalSummary(it, savingsTransactions, currentMonthRange) }
        val totalSavings = savingsSummaries.sumOf { it.currentSavedPaise }

        val netWorth = calculateNetWorth(
            availableWalletBalancePaise = availableWalletBalance,
            totalSavingsPaise = totalSavings,
            outstandingReceivablesPaise = outstandingReceivables,
            outstandingLiabilitiesPaise = outstandingLiabilities
        )

        val budgetSummaries = budgets.filterNot { it.isDeleted }.map { calculateBudgetSummary(it, activeTxns, expenseCategories) }

        val periodExpenseTxns = periodTxns.filter { it.type == TransactionType.EXPENSE }
        val categoryMap = expenseCategories.associateBy { it.id }
        val expenseBreakdown = periodExpenseTxns
            .groupBy { it.categoryId }
            .map { (catId, list) ->
                val amount = list.sumOf { it.amountPaise }
                val cat = catId?.let { categoryMap[it] }
                CategoryBreakdown(
                    categoryId = catId,
                    name = cat?.name ?: "Uncategorized",
                    colorHex = cat?.colorHex ?: "#78909C",
                    amountPaise = amount,
                    sharePercent = if (periodExpense > 0L) (amount.toDouble() / periodExpense.toDouble()) * 100.0 else 0.0
                )
            }
            .sortedByDescending { it.amountPaise }

        val currentYm = YearMonth.from(DateUtils.millisToLocalDate(nowMillis))
        val monthShortFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
        val monthlySeries = (5 downTo 0).map { offset ->
            val ym = currentYm.minusMonths(offset.toLong())
            val start = DateUtils.localDateToStartMillis(ym.atDay(1))
            val end = DateUtils.localDateToEndMillis(ym.atEndOfMonth())
            val mTxns = activeTxns.filter { it.dateMillis in start..end }
            val inc = mTxns.filter { it.type == TransactionType.INCOME_RECEIVED }.sumOf { it.amountPaise }
            val exp = mTxns.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
            val sav = savingsTransactions
                .filter { !it.isDeleted && it.dateMillis in start..end }
                .sumOf { if (it.type == SavingsTxType.CONTRIBUTION) it.amountPaise else -it.amountPaise }
            MonthlyChartPoint(
                label = ym.format(monthShortFmt),
                yearMonth = ym,
                incomePaise = inc,
                expensePaise = exp,
                savingsPaise = sav,
                netCashFlowPaise = inc - exp
            )
        }

        val today = DateUtils.millisToLocalDate(nowMillis)
        val dayFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
        val weeklySpending = (6 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            val s = DateUtils.localDateToStartMillis(day)
            val e = DateUtils.localDateToEndMillis(day)
            val exp = activeTxns
                .filter { it.type == TransactionType.EXPENSE && it.dateMillis in s..e }
                .sumOf { it.amountPaise }
            DailySpendingPoint(
                label = day.format(dayFmt),
                date = day,
                expensePaise = exp
            )
        }

        return FinancialDashboardSnapshot(
            availableWalletBalancePaise = availableWalletBalance,
            totalIncomeReceivedPaise = totalIncomeReceived,
            totalExpensesPaise = totalExpenses,
            totalSavingsPaise = totalSavings,
            totalPendingEarningsPaise = totalPendingEarnings,
            totalCashSourcesEarnedPaise = totalCashSourcesEarned,
            totalCashSourcesReceivedPaise = totalCashSourcesReceived,
            totalCashSourcesPendingPaise = totalCashSourcesPending,
            totalCashSourcesOverduePaise = totalCashSourcesOverdue,
            totalMoneyLentPaise = totalMoneyLent,
            totalMoneyBorrowedPaise = totalMoneyBorrowed,
            outstandingReceivablesPaise = outstandingReceivables,
            outstandingLiabilitiesPaise = outstandingLiabilities,
            netWorthPaise = netWorth,
            periodIncomePaise = periodIncome,
            periodExpensePaise = periodExpense,
            dailyExpensePaise = dailyExpense,
            overduePendingEarningsPaise = overduePendingEarnings,
            overdueLendingPaise = overdueLending,
            overdueBorrowingPaise = overdueBorrowing,
            walletSummaries = walletSummaries,
            folderSummaries = folderSummaries,
            earningDetails = earningDetails,
            cashSourceSummaries = cashSourceSummaries,
            cashEarningDetails = cashEarningDetails,
            lendingItems = lendingItems,
            borrowingItems = borrowingItems,
            savingsSummaries = savingsSummaries,
            budgetSummaries = budgetSummaries,
            expenseBreakdown = expenseBreakdown,
            monthlySeries = monthlySeries,
            weeklySpending = weeklySpending
        )
    }
}
