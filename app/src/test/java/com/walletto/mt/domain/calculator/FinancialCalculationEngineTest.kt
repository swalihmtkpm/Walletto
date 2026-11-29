package com.walletto.mt.domain.calculator

import com.walletto.mt.core.database.BorrowingEntity
import com.walletto.mt.core.database.BorrowingRepaymentEntity
import com.walletto.mt.core.database.BudgetEntity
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
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinancialCalculationEngineTest {

    private fun rupees(amount: Long): Long = amount * 100L

    @Test
    fun `pending barber earning increases pending but never available wallet balance`() {
        val cash = WalletEntity(id = 1, name = "Cash", initialBalancePaise = rupees(1000))
        val barberFolder = IncomeFolderEntity(id = 1, name = "Barber")
        val earning = EarningEntity(
            id = 10,
            folderId = 1,
            customerName = "Rahim",
            serviceDescription = "Haircut",
            totalAmountPaise = rupees(200),
            dateMillis = 1_000L,
            status = EarningStatus.PENDING
        )

        val snapshot = FinancialCalculationEngine.buildDashboardSnapshot(
            wallets = listOf(cash),
            transactions = emptyList(),
            incomeFolders = listOf(barberFolder),
            earnings = listOf(earning),
            earningPayments = emptyList(),
            expenseCategories = emptyList(),
            lendings = emptyList(),
            lendingRepayments = emptyList(),
            borrowings = emptyList(),
            borrowingRepayments = emptyList(),
            savingsGoals = emptyList(),
            savingsTransactions = emptyList(),
            budgets = emptyList(),
            activeDateRange = DateRange(0L, Long.MAX_VALUE)
        )

        assertEquals(rupees(1000), snapshot.availableWalletBalancePaise)
        assertEquals(rupees(200), snapshot.totalPendingEarningsPaise)
        assertEquals(rupees(0), snapshot.totalIncomeReceivedPaise)
        assertEquals(rupees(200), snapshot.folderSummaries.first().totalEarningsPaise)
    }

    @Test
    fun `multiple partial payments reduce pending and increase wallet accurately`() {
        val cash = WalletEntity(id = 1, name = "Cash", initialBalancePaise = rupees(0))
        val earning = EarningEntity(
            id = 1,
            folderId = 1,
            customerName = "Arjun",
            serviceDescription = "Design Package",
            totalAmountPaise = rupees(500),
            dateMillis = 1_000L,
            status = EarningStatus.PARTIALLY_RECEIVED
        )
        val tx1 = TransactionEntity(id = 1, type = TransactionType.INCOME_RECEIVED, amountPaise = rupees(200), dateMillis = 1_000L, walletId = 1)
        val tx2 = TransactionEntity(id = 2, type = TransactionType.INCOME_RECEIVED, amountPaise = rupees(100), dateMillis = 2_000L, walletId = 1)
        val p1 = EarningPaymentEntity(id = 1, earningId = 1, walletId = 1, transactionId = 1, amountPaise = rupees(200), dateMillis = 1_000L)
        val p2 = EarningPaymentEntity(id = 2, earningId = 1, walletId = 1, transactionId = 2, amountPaise = rupees(100), dateMillis = 2_000L)

        val detail = FinancialCalculationEngine.calculateEarningWithPayments(earning, listOf(p1, p2))
        val walletBal = FinancialCalculationEngine.calculateWalletBalance(cash, listOf(tx1, tx2))

        assertEquals(rupees(300), detail.paidPaise)
        assertEquals(rupees(200), detail.pendingPaise)
        assertEquals(EarningStatus.PARTIALLY_RECEIVED, detail.derivedStatus)
        assertEquals(rupees(300), walletBal)
    }

    @Test
    fun `internal wallet transfer leaves combined balance unchanged and adds zero income or expense`() {
        val cash = WalletEntity(id = 1, name = "Cash", initialBalancePaise = rupees(5000))
        val bank = WalletEntity(id = 2, name = "Bank", initialBalancePaise = rupees(10000))
        val transfer = TransactionEntity(
            id = 1,
            type = TransactionType.WALLET_TRANSFER,
            amountPaise = rupees(2000),
            dateMillis = 1_000L,
            walletId = 1,
            targetWalletId = 2
        )

        assertEquals(rupees(3000), FinancialCalculationEngine.calculateWalletBalance(cash, listOf(transfer)))
        assertEquals(rupees(12000), FinancialCalculationEngine.calculateWalletBalance(bank, listOf(transfer)))
        assertEquals(rupees(15000), FinancialCalculationEngine.calculateCombinedWalletBalance(listOf(cash, bank), listOf(transfer)))
    }

    @Test
    fun `savings transfer is internal transfer and does not double count net worth or expenses`() {
        val bank = WalletEntity(id = 1, name = "Bank", initialBalancePaise = rupees(100_000))
        val laptopGoal = SavingsGoalEntity(id = 1, name = "New Laptop", targetAmountPaise = rupees(60_000))
        val tx = TransactionEntity(
            id = 1,
            type = TransactionType.SAVINGS_CONTRIBUTION,
            amountPaise = rupees(30_000),
            dateMillis = 1_000L,
            walletId = 1
        )
        val savingsTx = SavingsTransactionEntity(
            id = 1,
            goalId = 1,
            walletId = 1,
            transactionId = 1,
            type = SavingsTxType.CONTRIBUTION,
            amountPaise = rupees(30_000),
            dateMillis = 1_000L
        )

        val snapshot = FinancialCalculationEngine.buildDashboardSnapshot(
            wallets = listOf(bank),
            transactions = listOf(tx),
            incomeFolders = emptyList(),
            earnings = emptyList(),
            earningPayments = emptyList(),
            expenseCategories = emptyList(),
            lendings = emptyList(),
            lendingRepayments = emptyList(),
            borrowings = emptyList(),
            borrowingRepayments = emptyList(),
            savingsGoals = listOf(laptopGoal),
            savingsTransactions = listOf(savingsTx),
            budgets = emptyList(),
            activeDateRange = DateRange(0L, Long.MAX_VALUE)
        )

        assertEquals(rupees(70_000), snapshot.availableWalletBalancePaise)
        assertEquals(rupees(30_000), snapshot.totalSavingsPaise)
        assertEquals(rupees(0), snapshot.totalExpensesPaise)
        assertEquals(rupees(100_000), snapshot.netWorthPaise) // Zero double counting!
        assertEquals(50.0, snapshot.savingsSummaries.first().completionPercent, 0.001)
        assertEquals(rupees(30_000), snapshot.savingsSummaries.first().remainingPaise)
    }

    @Test
    fun `lending and borrowing repayments adjust receivables liabilities and wallet without faking income or expenses`() {
        val bank = WalletEntity(id = 1, name = "Bank", initialBalancePaise = rupees(20_000))
        val txLent = TransactionEntity(id = 1, type = TransactionType.LENDING_GIVEN, amountPaise = rupees(5_000), dateMillis = 1_000L, walletId = 1)
        val txLendRep1 = TransactionEntity(id = 2, type = TransactionType.LENDING_REPAYMENT, amountPaise = rupees(2_000), dateMillis = 2_000L, walletId = 1)
        val txLendRep2 = TransactionEntity(id = 3, type = TransactionType.LENDING_REPAYMENT, amountPaise = rupees(1_000), dateMillis = 3_000L, walletId = 1)
        val txBorrow = TransactionEntity(id = 4, type = TransactionType.BORROWING_RECEIVED, amountPaise = rupees(4_000), dateMillis = 4_000L, walletId = 1)
        val txBorrowRep = TransactionEntity(id = 5, type = TransactionType.BORROWING_REPAYMENT, amountPaise = rupees(1_500), dateMillis = 5_000L, walletId = 1)

        val lending = LendingEntity(id = 1, personName = "Kiran", amountPaise = rupees(5_000), walletId = 1, transactionId = 1, lendingDateMillis = 1_000L)
        val lReps = listOf(
            LendingRepaymentEntity(id = 1, lendingId = 1, walletId = 1, transactionId = 2, amountPaise = rupees(2_000), dateMillis = 2_000L),
            LendingRepaymentEntity(id = 2, lendingId = 1, walletId = 1, transactionId = 3, amountPaise = rupees(1_000), dateMillis = 3_000L)
        )
        val borrowing = BorrowingEntity(id = 1, lenderName = "Suresh", amountPaise = rupees(4_000), walletId = 1, transactionId = 4, borrowingDateMillis = 4_000L)
        val bReps = listOf(
            BorrowingRepaymentEntity(id = 1, borrowingId = 1, walletId = 1, transactionId = 5, amountPaise = rupees(1_500), dateMillis = 5_000L)
        )

        val snapshot = FinancialCalculationEngine.buildDashboardSnapshot(
            wallets = listOf(bank),
            transactions = listOf(txLent, txLendRep1, txLendRep2, txBorrow, txBorrowRep),
            incomeFolders = emptyList(),
            earnings = emptyList(),
            earningPayments = emptyList(),
            expenseCategories = emptyList(),
            lendings = listOf(lending),
            lendingRepayments = lReps,
            borrowings = listOf(borrowing),
            borrowingRepayments = bReps,
            savingsGoals = emptyList(),
            savingsTransactions = emptyList(),
            budgets = emptyList(),
            activeDateRange = DateRange(0L, Long.MAX_VALUE)
        )

        // Wallet = 20000 - 5000 + 2000 + 1000 + 4000 - 1500 = 20500
        assertEquals(rupees(20_500), snapshot.availableWalletBalancePaise)
        assertEquals(rupees(2_000), snapshot.outstandingReceivablesPaise)
        assertEquals(rupees(2_500), snapshot.outstandingLiabilitiesPaise)
        assertEquals(rupees(0), snapshot.totalIncomeReceivedPaise)
        assertEquals(rupees(0), snapshot.totalExpensesPaise)
        // Net Worth = (20500 + 0 + 2000) - 2500 = 20000 (unchanged by principal movements!)
        assertEquals(rupees(20_000), snapshot.netWorthPaise)
    }

    @Test
    fun `budget usage triggers correct alert threshold`() {
        val food = ExpenseCategoryEntity(id = 1, name = "Food")
        val budget = BudgetEntity(
            id = 1,
            name = "Food Budget",
            categoryId = 1,
            amountPaise = rupees(3_000),
            startDateMillis = 0L,
            endDateMillis = 10_000L,
            alertThresholdsCsv = "50,75,90,100"
        )
        val expense = TransactionEntity(
            id = 1,
            type = TransactionType.EXPENSE,
            amountPaise = rupees(2_400),
            dateMillis = 5_000L,
            walletId = 1,
            categoryId = 1
        )

        val summary = FinancialCalculationEngine.calculateBudgetSummary(budget, listOf(expense), listOf(food))
        assertEquals(rupees(2_400), summary.spentPaise)
        assertEquals(rupees(600), summary.remainingPaise)
        assertEquals(80.0, summary.usagePercent, 0.001)
        assertEquals(75, summary.highestTriggeredThreshold)
    }

    @Test
    fun `currency formatter and parser handle Indian grouping and exact paise without float error`() {
        assertEquals("₹1,25,000.50", CurrencyFormatter.formatPaise(12_500_050L))
        assertEquals(125_050L, CurrencyFormatter.parseRupeesToPaise("1,250.50"))
        assertEquals(20_000L, CurrencyFormatter.parseRupeesToPaise("200"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("-50"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("abc"))
    }
}
