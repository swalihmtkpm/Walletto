package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.walletto.mt.core.database.EarningStatus
import com.walletto.mt.core.database.IncomeFolderEntity
import com.walletto.mt.core.database.PaymentMethod
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.database.WallettoDatabase
import com.walletto.mt.core.security.SecurityManager
import com.walletto.mt.data.repository.WallettoRepository
import com.walletto.mt.domain.calculator.FinancialCalculationEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: WallettoDatabase
    private lateinit var repo: WallettoRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, WallettoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = WallettoRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `app label matches official Walletto branding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Wallettoᵐᵗ", appName)
    }

    @Test
    fun `atomic repository enforces barber pending earning partial payment and wallet balance rules`() = runTest {
        val cashId = repo.saveWallet(WalletEntity(name = "Cash", initialBalancePaise = 100_000L))
        val barberId = repo.saveIncomeFolder(IncomeFolderEntity(name = "Barber"))

        // 1. Add ₹500 pending earning for Rahim
        val earningId = repo.addEarning(
            folderId = barberId,
            customerName = "Rahim",
            serviceDescription = "Haircut + Beard",
            totalAmountPaise = 50_000L,
            initialPaidPaise = 0L,
            status = EarningStatus.PENDING,
            walletId = null,
            dateMillis = 1_000L,
            expectedPaymentDateMillis = 2_000L,
            paymentMethod = PaymentMethod.CASH,
            notes = "",
            attachmentUri = null
        ).getOrThrow()

        var wallets = repo.walletsFlow.first()
        var txns = repo.transactionsFlow.first()
        assertEquals(100_000L, FinancialCalculationEngine.calculateCombinedWalletBalance(wallets, txns))

        // 2. Rahim pays ₹200 partially
        repo.recordEarningPayment(earningId, cashId, 20_000L, 1_500L, PaymentMethod.CASH, "Part 1").getOrThrow()
        // 3. Rahim pays ₹100 partially
        repo.recordEarningPayment(earningId, cashId, 10_000L, 1_800L, PaymentMethod.UPI, "Part 2").getOrThrow()

        wallets = repo.walletsFlow.first()
        txns = repo.transactionsFlow.first()
        val earnings = repo.earningsFlow.first()
        val payments = repo.earningPaymentsFlow.first()

        assertEquals(130_000L, FinancialCalculationEngine.calculateCombinedWalletBalance(wallets, txns))
        assertEquals(20_000L, FinancialCalculationEngine.calculateTotalPendingEarnings(earnings, payments))

        // 4. Create savings goal and transfer ₹300 from Cash
        val goalId = repo.createSavingsGoal(
            SavingsGoalEntity(name = "New Laptop", targetAmountPaise = 60_000L),
            initialContributionPaise = 30_000L,
            sourceWalletId = cashId
        ).getOrThrow()

        wallets = repo.walletsFlow.first()
        txns = repo.transactionsFlow.first()
        val goals = repo.savingsGoalsFlow.first()
        val savingsTx = repo.savingsTransactionsFlow.first()
        assertEquals(100_000L, FinancialCalculationEngine.calculateCombinedWalletBalance(wallets, txns))
        assertEquals(30_000L, FinancialCalculationEngine.calculateTotalSavings(goals, savingsTx))
        assertTrue(goalId > 0L)
    }

    @Test
    fun `security manager hashes PIN with PBKDF2 and encrypts backup with AES-GCM`() {
        val hashed = SecurityManager.hashPin("2580")
        assertTrue(SecurityManager.verifyPin("2580", hashed.hashBase64, hashed.saltBase64))
        assertFalse(SecurityManager.verifyPin("1234", hashed.hashBase64, hashed.saltBase64))

        val payload = """{"app":"Walletto_mt","data":{}}"""
        val encrypted = SecurityManager.encryptBackup(payload, "MyStrongPass123!")
        assertTrue(SecurityManager.isEncryptedBackup(encrypted))
        val decrypted = SecurityManager.decryptBackup(encrypted, "MyStrongPass123!")
        assertNotNull(decrypted)
        assertEquals(payload, decrypted)
    }
}
