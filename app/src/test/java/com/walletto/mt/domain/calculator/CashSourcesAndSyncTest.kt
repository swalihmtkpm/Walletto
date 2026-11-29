package com.walletto.mt.domain.calculator

import com.walletto.mt.core.database.CashEarningEntity
import com.walletto.mt.core.database.CashEarningPaymentEntity
import com.walletto.mt.core.database.CashEarningStatus
import com.walletto.mt.core.database.CashSourceEntity
import com.walletto.mt.core.database.SyncStatus
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.data.sync.MergeDecision
import com.walletto.mt.data.sync.SyncConflictResolver
import com.walletto.mt.data.sync.SyncMetadataSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CashSourcesAndSyncTest {

    @Test
    fun teachingPendingEarnings_neverInflateWallet_andMarkAsReceivedCreditsOnce() {
        val now = 1_750_000_000_000L
        val future = now + 5L * 86_400_000L

        val cashWallet = WalletEntity(id = 1L, name = "Cash Wallet", initialBalancePaise = 100_000L) // ₹1,000
        val teachingSource = CashSourceEntity(id = 10L, name = "Teaching")

        // Student 1: ₹500, Student 2: ₹300, Student 3: ₹700 (all initially pending)
        val e1 = CashEarningEntity(
            id = 101L, sourceId = 10L, personName = "Student 1", customerName = "Student 1",
            serviceDescription = "Math tuition", totalAmountPaise = 50_000L,
            dateMillis = now, expectedPaymentDateMillis = future, status = CashEarningStatus.PENDING
        )
        val e2 = CashEarningEntity(
            id = 102L, sourceId = 10L, personName = "Student 2", customerName = "Student 2",
            serviceDescription = "Science tuition", totalAmountPaise = 30_000L,
            dateMillis = now, expectedPaymentDateMillis = future, status = CashEarningStatus.PENDING
        )
        val e3 = CashEarningEntity(
            id = 103L, sourceId = 10L, personName = "Student 3", customerName = "Student 3",
            serviceDescription = "English tuition", totalAmountPaise = 70_000L,
            dateMillis = now, expectedPaymentDateMillis = future, status = CashEarningStatus.PENDING
        )

        val earnings = listOf(e1, e2, e3)

        // Before any payment: Total ₹1,500 | Received ₹0 | Pending ₹1,500 | Wallet STILL ₹1,000
        val initialSummary = FinancialCalculationEngine.calculateCashSourceSummary(
            source = teachingSource,
            cashEarnings = earnings,
            cashPayments = emptyList(),
            nowMillis = now
        )
        assertEquals(150_000L, initialSummary.totalEarningsPaise)
        assertEquals(0L, initialSummary.totalReceivedPaise)
        assertEquals(150_000L, initialSummary.totalPendingPaise)
        assertEquals(3, initialSummary.recordCount)
        assertEquals(100_000L, FinancialCalculationEngine.calculateWalletBalance(cashWallet, emptyList()))

        // Mark Student 1 (₹500) as Received into Cash Wallet
        val tx1 = TransactionEntity(
            id = 501L,
            type = TransactionType.INCOME_RECEIVED,
            amountPaise = 50_000L,
            dateMillis = now,
            walletId = cashWallet.id,
            cashSourceId = teachingSource.id,
            referenceId = e1.id,
            relatedPerson = "Student 1",
            description = "Teaching payment: Math tuition"
        )
        val p1 = CashEarningPaymentEntity(
            id = 601L,
            cashEarningId = e1.id,
            walletId = cashWallet.id,
            transactionId = tx1.id,
            amountPaise = 50_000L,
            paymentDateMillis = now
        )

        val afterSummary = FinancialCalculationEngine.calculateCashSourceSummary(
            source = teachingSource,
            cashEarnings = earnings,
            cashPayments = listOf(p1),
            nowMillis = now
        )
        // Total stays ₹1,500; Received becomes ₹500; Pending drops to ₹1,000; Wallet increases ONCE to ₹1,500
        assertEquals(150_000L, afterSummary.totalEarningsPaise)
        assertEquals(50_000L, afterSummary.totalReceivedPaise)
        assertEquals(100_000L, afterSummary.totalPendingPaise)
        assertEquals(150_000L, FinancialCalculationEngine.calculateWalletBalance(cashWallet, listOf(tx1)))
    }

    @Test
    fun partialPayments_multipleInstallments_maintainAccuratePendingAndHistory() {
        val now = 1_750_000_000_000L
        val earning = CashEarningEntity(
            id = 201L,
            sourceId = 20L,
            personName = "Client A",
            customerName = "Client A",
            serviceDescription = "Logo Design",
            totalAmountPaise = 100_000L, // ₹1,000
            dateMillis = now,
            expectedPaymentDateMillis = now + 10L * 86_400_000L,
            status = CashEarningStatus.PENDING
        )

        // First payment ₹400 + Second payment ₹300 -> Remaining ₹300
        val pay1 = CashEarningPaymentEntity(
            id = 1L, cashEarningId = 201L, walletId = 1L, transactionId = 11L,
            amountPaise = 40_000L, paymentDateMillis = now
        )
        val pay2 = CashEarningPaymentEntity(
            id = 2L, cashEarningId = 201L, walletId = 1L, transactionId = 12L,
            amountPaise = 30_000L, paymentDateMillis = now + 86_400_000L
        )

        val midState = FinancialCalculationEngine.calculateCashEarningWithPayments(
            earning = earning,
            allPayments = listOf(pay1, pay2),
            sourceName = "Designing",
            nowMillis = now
        )
        assertEquals(70_000L, midState.paidPaise)
        assertEquals(30_000L, midState.pendingPaise)
        assertEquals(CashEarningStatus.PARTIALLY_RECEIVED, midState.derivedStatus)
        assertEquals(2, midState.payments.size)
        assertFalse(midState.isOverdue)

        // Final payment ₹300 -> fully RECEIVED
        val pay3 = CashEarningPaymentEntity(
            id = 3L, cashEarningId = 201L, walletId = 1L, transactionId = 13L,
            amountPaise = 30_000L, paymentDateMillis = now + 2L * 86_400_000L
        )
        val settled = FinancialCalculationEngine.calculateCashEarningWithPayments(
            earning = earning,
            allPayments = listOf(pay1, pay2, pay3),
            sourceName = "Designing",
            nowMillis = now
        )
        assertEquals(100_000L, settled.paidPaise)
        assertEquals(0L, settled.pendingPaise)
        assertEquals(CashEarningStatus.RECEIVED, settled.derivedStatus)
        assertEquals(3, settled.payments.size)
    }

    @Test
    fun overdueDetection_marksPastDuePendingCashEarningAsOverdue() {
        val now = 1_750_000_000_000L
        val pastDue = now - 3L * 86_400_000L
        val earning = CashEarningEntity(
            id = 301L,
            sourceId = 30L,
            personName = "Customer X",
            customerName = "Customer X",
            serviceDescription = "Wedding shoot",
            totalAmountPaise = 250_000L,
            dateMillis = pastDue - 86_400_000L,
            expectedPaymentDateMillis = pastDue,
            status = CashEarningStatus.PENDING
        )
        val result = FinancialCalculationEngine.calculateCashEarningWithPayments(
            earning = earning,
            allPayments = emptyList(),
            sourceName = "Photography",
            nowMillis = now
        )
        assertTrue(result.isOverdue)
        assertEquals(CashEarningStatus.OVERDUE, result.derivedStatus)
    }

    @Test
    fun syncConflictResolver_neverOverwritesNewerLocalRecord_andDeduplicatesBySyncId() {
        // Newer local record must beat older remote record
        val localNewer = SyncMetadataSnapshot("sync-1", version = 3, updatedAtMillis = 2000L, syncStatus = SyncStatus.PENDING_UPLOAD, isDeleted = false)
        assertEquals(MergeDecision.KEEP_LOCAL, SyncConflictResolver.resolve(localNewer, remoteVersion = 2, remoteUpdatedAtMillis = 1000L))

        // Remote newer record must merge into local cleanly
        val localOlder = SyncMetadataSnapshot("sync-2", version = 1, updatedAtMillis = 1000L, syncStatus = SyncStatus.SYNCED, isDeleted = false)
        assertEquals(MergeDecision.APPLY_REMOTE, SyncConflictResolver.resolve(localOlder, remoteVersion = 2, remoteUpdatedAtMillis = 3000L))

        // Deduplication prevents duplicate transactions with the same syncId
        val duplicates = listOf(
            TransactionEntity(id = 1L, syncId = "dup-1", type = TransactionType.EXPENSE, amountPaise = 5000L, dateMillis = 100L, walletId = 1L, version = 1, updatedAt = 100L),
            TransactionEntity(id = 2L, syncId = "dup-1", type = TransactionType.EXPENSE, amountPaise = 5000L, dateMillis = 100L, walletId = 1L, version = 2, updatedAt = 200L),
            TransactionEntity(id = 3L, syncId = "uniq-2", type = TransactionType.INCOME_RECEIVED, amountPaise = 9000L, dateMillis = 150L, walletId = 1L, version = 1, updatedAt = 150L)
        )
        val deduped = SyncConflictResolver.deduplicateBySyncId(duplicates, { it.syncId }, { it.version }, { it.updatedAt })
        assertEquals(2, deduped.size)
        assertEquals(200L, deduped.first { it.syncId == "dup-1" }.updatedAt)
    }
}
