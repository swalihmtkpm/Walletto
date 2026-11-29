package com.walletto.mt.data.repository

import androidx.room.withTransaction
import com.walletto.mt.core.database.AppSettingsEntity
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
import com.walletto.mt.core.database.ReminderEntity
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.SavingsTransactionEntity
import com.walletto.mt.core.database.SavingsTxType
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.database.WallettoDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Atomic Repository coordinating all 15 Room tables.
 * Every financial mutation runs inside database.withTransaction { ... } to keep
 * domain records and transaction ledger 100% consistent.
 */
class WallettoRepository(private val db: WallettoDatabase) {

    val walletsFlow: Flow<List<WalletEntity>> = db.walletDao().observeActiveWallets()
    val transactionsFlow: Flow<List<TransactionEntity>> = db.transactionDao().observeAll()
    val incomeFoldersFlow: Flow<List<IncomeFolderEntity>> = db.incomeFolderDao().observeAll()
    val earningsFlow: Flow<List<EarningEntity>> = db.earningDao().observeAll()
    val earningPaymentsFlow: Flow<List<EarningPaymentEntity>> = db.earningPaymentDao().observeAll()
    val expenseCategoriesFlow: Flow<List<ExpenseCategoryEntity>> = db.expenseCategoryDao().observeAll()
    val lendingsFlow: Flow<List<LendingEntity>> = db.lendingDao().observeAll()
    val lendingRepaymentsFlow: Flow<List<LendingRepaymentEntity>> = db.lendingRepaymentDao().observeAll()
    val borrowingsFlow: Flow<List<BorrowingEntity>> = db.borrowingDao().observeAll()
    val borrowingRepaymentsFlow: Flow<List<BorrowingRepaymentEntity>> = db.borrowingRepaymentDao().observeAll()
    val savingsGoalsFlow: Flow<List<SavingsGoalEntity>> = db.savingsGoalDao().observeAll()
    val savingsTransactionsFlow: Flow<List<SavingsTransactionEntity>> = db.savingsTransactionDao().observeAll()
    val budgetsFlow: Flow<List<BudgetEntity>> = db.budgetDao().observeAll()
    val remindersFlow: Flow<List<ReminderEntity>> = db.reminderDao().observeAll()

    // --- WALLETS ---

    suspend fun saveWallet(wallet: WalletEntity): Long = db.withTransaction {
        if (wallet.id == 0L) db.walletDao().insert(wallet)
        else {
            db.walletDao().update(wallet)
            wallet.id
        }
    }

    suspend fun deleteWalletSafely(wallet: WalletEntity): Result<Unit> = db.withTransaction {
        val txCount = db.walletDao().countTransactionsForWallet(wallet.id)
        if (txCount > 0) {
            Result.failure(IllegalStateException("Wallet has $txCount linked transactions. Archive or move them first."))
        } else {
            val all = db.walletDao().getAllWalletsSync().filter { !it.isArchived }
            if (all.size <= 1) {
                Result.failure(IllegalStateException("At least one active wallet is required."))
            } else {
                db.walletDao().delete(wallet)
                Result.success(Unit)
            }
        }
    }

    suspend fun transferBetweenWallets(
        fromWalletId: Long,
        toWalletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        description: String,
        notes: String
    ): Result<Long> {
        if (fromWalletId == toWalletId) {
            return Result.failure(IllegalArgumentException("Source and destination wallets must be different."))
        }
        if (amountPaise <= 0L) {
            return Result.failure(IllegalArgumentException("Transfer amount must be greater than zero."))
        }
        return Result.success(
            db.withTransaction {
                val fromName = db.walletDao().getById(fromWalletId)?.name ?: "Wallet"
                val toName = db.walletDao().getById(toWalletId)?.name ?: "Wallet"
                db.transactionDao().insert(
                    TransactionEntity(
                        type = TransactionType.WALLET_TRANSFER,
                        amountPaise = amountPaise,
                        dateMillis = dateMillis,
                        walletId = fromWalletId,
                        targetWalletId = toWalletId,
                        description = description.ifBlank { "Transfer: $fromName → $toName" },
                        notes = notes
                    )
                )
            }
        )
    }

    // --- INCOME FOLDERS & EARNINGS (WITH PENDING + PARTIAL PAYMENTS) ---

    suspend fun saveIncomeFolder(folder: IncomeFolderEntity): Long = db.withTransaction {
        if (folder.id == 0L) db.incomeFolderDao().insert(folder)
        else {
            db.incomeFolderDao().update(folder)
            folder.id
        }
    }

    suspend fun reorderIncomeFolders(folders: List<IncomeFolderEntity>) = db.withTransaction {
        folders.forEachIndexed { idx, folder ->
            db.incomeFolderDao().update(folder.copy(sortOrder = idx))
        }
    }

    suspend fun deleteIncomeFolderSafely(folder: IncomeFolderEntity): Result<Unit> = db.withTransaction {
        val count = db.incomeFolderDao().countEarningsInFolder(folder.id)
        if (count > 0) {
            Result.failure(IllegalStateException("Folder has $count earning records. Delete or move them before removing the folder."))
        } else {
            db.incomeFolderDao().delete(folder)
            Result.success(Unit)
        }
    }

    /**
     * Records a new Earning inside an Income Folder.
     * - RECEIVED: creates earning + full EarningPayment + INCOME_RECEIVED transaction -> increases wallet balance.
     * - PENDING: creates earning ONLY -> increases Total Earnings & Pending Earnings, does NOT affect wallet balance.
     * - PARTIALLY_RECEIVED: creates earning + initial EarningPayment + INCOME_RECEIVED transaction for initialPaidPaise ONLY.
     */
    suspend fun addEarning(
        folderId: Long,
        customerName: String,
        serviceDescription: String,
        totalAmountPaise: Long,
        initialPaidPaise: Long,
        status: String,
        walletId: Long?,
        dateMillis: Long,
        expectedPaymentDateMillis: Long?,
        paymentMethod: String,
        notes: String,
        attachmentUri: String?
    ): Result<Long> {
        if (totalAmountPaise <= 0L) return Result.failure(IllegalArgumentException("Amount must be positive."))
        val actualPaid = when (status) {
            EarningStatus.RECEIVED -> totalAmountPaise
            EarningStatus.PENDING -> 0L
            EarningStatus.PARTIALLY_RECEIVED -> initialPaidPaise.coerceIn(0L, totalAmountPaise)
            else -> 0L
        }
        if (actualPaid > 0L && walletId == null) {
            return Result.failure(IllegalArgumentException("Please select a wallet to receive the payment."))
        }
        val derivedStatus = when {
            actualPaid >= totalAmountPaise -> EarningStatus.RECEIVED
            actualPaid > 0L -> EarningStatus.PARTIALLY_RECEIVED
            else -> EarningStatus.PENDING
        }

        return Result.success(
            db.withTransaction {
                val now = System.currentTimeMillis()
                val earningId = db.earningDao().insert(
                    EarningEntity(
                        folderId = folderId,
                        customerName = customerName.trim(),
                        serviceDescription = serviceDescription.trim(),
                        totalAmountPaise = totalAmountPaise,
                        dateMillis = dateMillis,
                        expectedPaymentDateMillis = expectedPaymentDateMillis,
                        status = derivedStatus,
                        paymentMethod = paymentMethod,
                        notes = notes.trim(),
                        attachmentUri = attachmentUri,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (actualPaid > 0L && walletId != null) {
                    val folderName = db.incomeFolderDao().getById(folderId)?.name ?: "Income"
                    val txId = db.transactionDao().insert(
                        TransactionEntity(
                            type = TransactionType.INCOME_RECEIVED,
                            amountPaise = actualPaid,
                            dateMillis = dateMillis,
                            walletId = walletId,
                            folderId = folderId,
                            referenceId = earningId,
                            relatedPerson = customerName.trim(),
                            description = serviceDescription.trim().ifBlank { "$folderName earning" },
                            notes = notes.trim(),
                            paymentMethod = paymentMethod,
                            attachmentUri = attachmentUri,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    db.earningPaymentDao().insert(
                        EarningPaymentEntity(
                            earningId = earningId,
                            walletId = walletId,
                            transactionId = txId,
                            amountPaise = actualPaid,
                            dateMillis = dateMillis,
                            paymentMethod = paymentMethod,
                            notes = if (actualPaid < totalAmountPaise) "Initial partial payment" else "Full payment",
                            createdAt = now
                        )
                    )
                }
                if (derivedStatus != EarningStatus.RECEIVED && expectedPaymentDateMillis != null) {
                    db.reminderDao().insert(
                        ReminderEntity(
                            title = "Pending payment: ${customerName.trim().ifBlank { serviceDescription.trim() }}",
                            message = serviceDescription.trim(),
                            type = "PENDING_EARNING",
                            referenceId = earningId,
                            dueDateMillis = expectedPaymentDateMillis
                        )
                    )
                }
                earningId
            }
        )
    }

    /**
     * Records a subsequent partial or full payment against an existing pending/partial earning.
     * Atomically creates EarningPayment + INCOME_RECEIVED transaction and updates earning status.
     */
    suspend fun recordEarningPayment(
        earningId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        paymentMethod: String,
        notes: String
    ): Result<Unit> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Payment amount must be positive."))
        return db.withTransaction {
            val earning = db.earningDao().getById(earningId)
                ?: return@withTransaction Result.failure(IllegalStateException("Earning record not found."))
            val existingPaid = db.earningPaymentDao().getByEarningId(earningId).sumOf { it.amountPaise }
            val remaining = (earning.totalAmountPaise - existingPaid).coerceAtLeast(0L)
            if (amountPaise > remaining) {
                return@withTransaction Result.failure(IllegalArgumentException("Payment exceeds remaining pending amount."))
            }

            val now = System.currentTimeMillis()
            val txId = db.transactionDao().insert(
                TransactionEntity(
                    type = TransactionType.INCOME_RECEIVED,
                    amountPaise = amountPaise,
                    dateMillis = dateMillis,
                    walletId = walletId,
                    folderId = earning.folderId,
                    referenceId = earningId,
                    relatedPerson = earning.customerName,
                    description = "Payment: ${earning.serviceDescription}",
                    notes = notes.trim(),
                    paymentMethod = paymentMethod,
                    createdAt = now,
                    updatedAt = now
                )
            )
            db.earningPaymentDao().insert(
                EarningPaymentEntity(
                    earningId = earningId,
                    walletId = walletId,
                    transactionId = txId,
                    amountPaise = amountPaise,
                    dateMillis = dateMillis,
                    paymentMethod = paymentMethod,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            val newPaid = existingPaid + amountPaise
            val newStatus = if (newPaid >= earning.totalAmountPaise) EarningStatus.RECEIVED else EarningStatus.PARTIALLY_RECEIVED
            db.earningDao().update(earning.copy(status = newStatus, updatedAt = now))
            Result.success(Unit)
        }
    }

    suspend fun updateEarningMetadata(earning: EarningEntity) = db.withTransaction {
        val existingPaid = db.earningPaymentDao().getByEarningId(earning.id).sumOf { it.amountPaise }
        val derivedStatus = when {
            existingPaid >= earning.totalAmountPaise -> EarningStatus.RECEIVED
            existingPaid > 0L -> EarningStatus.PARTIALLY_RECEIVED
            else -> EarningStatus.PENDING
        }
        db.earningDao().update(earning.copy(status = derivedStatus, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteEarning(earningId: Long) = db.withTransaction {
        val payments = db.earningPaymentDao().getByEarningId(earningId)
        payments.forEach { payment ->
            db.transactionDao().deleteById(payment.transactionId)
        }
        db.earningDao().deleteById(earningId)
    }

    // --- EXPENSE CATEGORIES & EXPENSES ---

    suspend fun saveExpenseCategory(category: ExpenseCategoryEntity): Long = db.withTransaction {
        if (category.id == 0L) db.expenseCategoryDao().insert(category)
        else {
            db.expenseCategoryDao().update(category)
            category.id
        }
    }

    suspend fun reorderExpenseCategories(categories: List<ExpenseCategoryEntity>) = db.withTransaction {
        categories.forEachIndexed { index, cat ->
            db.expenseCategoryDao().update(cat.copy(sortOrder = index))
        }
    }

    suspend fun deleteExpenseCategorySafely(
        category: ExpenseCategoryEntity,
        reassignToCategoryId: Long? = null
    ): Result<Unit> = db.withTransaction {
        val count = db.transactionDao().countByCategory(category.id)
        if (count > 0 && reassignToCategoryId == null) {
            return@withTransaction Result.failure(
                IllegalStateException("Category has $count expenses. Reassign them before deleting.")
            )
        }
        if (count > 0 && reassignToCategoryId != null) {
            db.transactionDao().reassignCategory(category.id, reassignToCategoryId)
        }
        db.expenseCategoryDao().delete(category)
        Result.success(Unit)
    }

    suspend fun addExpense(
        title: String,
        amountPaise: Long,
        categoryId: Long,
        walletId: Long,
        dateMillis: Long,
        paymentMethod: String,
        description: String,
        notes: String,
        receiptUri: String?
    ): Result<Long> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Expense amount must be positive."))
        return Result.success(
            db.withTransaction {
                val now = System.currentTimeMillis()
                db.transactionDao().insert(
                    TransactionEntity(
                        type = TransactionType.EXPENSE,
                        amountPaise = amountPaise,
                        dateMillis = dateMillis,
                        walletId = walletId,
                        categoryId = categoryId,
                        description = title.trim().ifBlank { description.trim().ifBlank { "Expense" } },
                        notes = buildString {
                            if (description.isNotBlank() && description != title) append(description.trim())
                            if (notes.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(notes.trim())
                            }
                        },
                        paymentMethod = paymentMethod,
                        attachmentUri = receiptUri,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        )
    }

    // --- LENDING (MONEY I LENT) ---

    suspend fun addLending(
        personName: String,
        amountPaise: Long,
        walletId: Long,
        lendingDateMillis: Long,
        expectedReturnDateMillis: Long?,
        description: String,
        notes: String
    ): Result<Long> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Amount must be positive."))
        if (personName.isBlank()) return Result.failure(IllegalArgumentException("Person name is required."))
        return Result.success(
            db.withTransaction {
                val now = System.currentTimeMillis()
                val txId = db.transactionDao().insert(
                    TransactionEntity(
                        type = TransactionType.LENDING_GIVEN,
                        amountPaise = amountPaise,
                        dateMillis = lendingDateMillis,
                        walletId = walletId,
                        relatedPerson = personName.trim(),
                        description = description.trim().ifBlank { "Lent to ${personName.trim()}" },
                        notes = notes.trim(),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                val lendingId = db.lendingDao().insert(
                    LendingEntity(
                        personName = personName.trim(),
                        amountPaise = amountPaise,
                        walletId = walletId,
                        transactionId = txId,
                        lendingDateMillis = lendingDateMillis,
                        expectedReturnDateMillis = expectedReturnDateMillis,
                        description = description.trim(),
                        notes = notes.trim(),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.transactionDao().getById(txId)?.let {
                    db.transactionDao().update(it.copy(referenceId = lendingId))
                }
                if (expectedReturnDateMillis != null) {
                    db.reminderDao().insert(
                        ReminderEntity(
                            title = "Lending return due: ${personName.trim()}",
                            message = description.trim(),
                            type = "LENDING_DUE",
                            referenceId = lendingId,
                            dueDateMillis = expectedReturnDateMillis
                        )
                    )
                }
                lendingId
            }
        )
    }

    suspend fun recordLendingRepayment(
        lendingId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        notes: String
    ): Result<Unit> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Repayment must be positive."))
        return db.withTransaction {
            val lending = db.lendingDao().getById(lendingId)
                ?: return@withTransaction Result.failure(IllegalStateException("Lending record not found."))
            val received = db.lendingRepaymentDao().getByLendingId(lendingId).sumOf { it.amountPaise }
            val remaining = (lending.amountPaise - received).coerceAtLeast(0L)
            if (amountPaise > remaining) {
                return@withTransaction Result.failure(IllegalArgumentException("Repayment exceeds remaining receivable."))
            }
            val now = System.currentTimeMillis()
            val txId = db.transactionDao().insert(
                TransactionEntity(
                    type = TransactionType.LENDING_REPAYMENT,
                    amountPaise = amountPaise,
                    dateMillis = dateMillis,
                    walletId = walletId,
                    referenceId = lendingId,
                    relatedPerson = lending.personName,
                    description = "Repayment from ${lending.personName}",
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now
                )
            )
            db.lendingRepaymentDao().insert(
                LendingRepaymentEntity(
                    lendingId = lendingId,
                    walletId = walletId,
                    transactionId = txId,
                    amountPaise = amountPaise,
                    dateMillis = dateMillis,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            Result.success(Unit)
        }
    }

    suspend fun deleteLending(lendingId: Long) = db.withTransaction {
        val lending = db.lendingDao().getById(lendingId) ?: return@withTransaction
        val repayments = db.lendingRepaymentDao().getByLendingId(lendingId)
        repayments.forEach { db.transactionDao().deleteById(it.transactionId) }
        db.transactionDao().deleteById(lending.transactionId)
        db.lendingDao().deleteById(lendingId)
    }

    // --- BORROWING (MONEY I BORROWED) ---

    suspend fun addBorrowing(
        lenderName: String,
        amountPaise: Long,
        walletId: Long,
        borrowingDateMillis: Long,
        expectedRepaymentDateMillis: Long?,
        description: String,
        notes: String
    ): Result<Long> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Amount must be positive."))
        if (lenderName.isBlank()) return Result.failure(IllegalArgumentException("Lender name is required."))
        return Result.success(
            db.withTransaction {
                val now = System.currentTimeMillis()
                val txId = db.transactionDao().insert(
                    TransactionEntity(
                        type = TransactionType.BORROWING_RECEIVED,
                        amountPaise = amountPaise,
                        dateMillis = borrowingDateMillis,
                        walletId = walletId,
                        relatedPerson = lenderName.trim(),
                        description = description.trim().ifBlank { "Borrowed from ${lenderName.trim()}" },
                        notes = notes.trim(),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                val borrowingId = db.borrowingDao().insert(
                    BorrowingEntity(
                        lenderName = lenderName.trim(),
                        amountPaise = amountPaise,
                        walletId = walletId,
                        transactionId = txId,
                        borrowingDateMillis = borrowingDateMillis,
                        expectedRepaymentDateMillis = expectedRepaymentDateMillis,
                        description = description.trim(),
                        notes = notes.trim(),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.transactionDao().getById(txId)?.let {
                    db.transactionDao().update(it.copy(referenceId = borrowingId))
                }
                if (expectedRepaymentDateMillis != null) {
                    db.reminderDao().insert(
                        ReminderEntity(
                            title = "Debt repayment due: ${lenderName.trim()}",
                            message = description.trim(),
                            type = "BORROWING_DUE",
                            referenceId = borrowingId,
                            dueDateMillis = expectedRepaymentDateMillis
                        )
                    )
                }
                borrowingId
            }
        )
    }

    suspend fun recordBorrowingRepayment(
        borrowingId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        notes: String
    ): Result<Unit> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Repayment must be positive."))
        return db.withTransaction {
            val borrowing = db.borrowingDao().getById(borrowingId)
                ?: return@withTransaction Result.failure(IllegalStateException("Borrowing record not found."))
            val paid = db.borrowingRepaymentDao().getByBorrowingId(borrowingId).sumOf { it.amountPaise }
            val remaining = (borrowing.amountPaise - paid).coerceAtLeast(0L)
            if (amountPaise > remaining) {
                return@withTransaction Result.failure(IllegalArgumentException("Repayment exceeds remaining debt."))
            }
            val now = System.currentTimeMillis()
            val txId = db.transactionDao().insert(
                TransactionEntity(
                    type = TransactionType.BORROWING_REPAYMENT,
                    amountPaise = amountPaise,
                    dateMillis = dateMillis,
                    walletId = walletId,
                    referenceId = borrowingId,
                    relatedPerson = borrowing.lenderName,
                    description = "Repaid ${borrowing.lenderName}",
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now
                )
            )
            db.borrowingRepaymentDao().insert(
                BorrowingRepaymentEntity(
                    borrowingId = borrowingId,
                    walletId = walletId,
                    transactionId = txId,
                    amountPaise = amountPaise,
                    dateMillis = dateMillis,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            Result.success(Unit)
        }
    }

    suspend fun deleteBorrowing(borrowingId: Long) = db.withTransaction {
        val borrowing = db.borrowingDao().getById(borrowingId) ?: return@withTransaction
        val repayments = db.borrowingRepaymentDao().getByBorrowingId(borrowingId)
        repayments.forEach { db.transactionDao().deleteById(it.transactionId) }
        db.transactionDao().deleteById(borrowing.transactionId)
        db.borrowingDao().deleteById(borrowingId)
    }

    // --- SAVINGS GOALS & INTERNAL TRANSFERS ---

    suspend fun createSavingsGoal(
        goal: SavingsGoalEntity,
        initialContributionPaise: Long = 0L,
        sourceWalletId: Long? = null
    ): Result<Long> {
        if (goal.name.isBlank()) return Result.failure(IllegalArgumentException("Goal name is required."))
        if (goal.targetAmountPaise <= 0L) return Result.failure(IllegalArgumentException("Target amount must be positive."))
        return Result.success(
            db.withTransaction {
                val goalId = db.savingsGoalDao().insert(goal)
                if (initialContributionPaise > 0L && sourceWalletId != null) {
                    insertSavingsTransferInternal(
                        goalId = goalId,
                        goalName = goal.name,
                        walletId = sourceWalletId,
                        type = SavingsTxType.CONTRIBUTION,
                        amountPaise = initialContributionPaise,
                        dateMillis = goal.startDateMillis,
                        description = "Initial contribution to ${goal.name}"
                    )
                }
                goalId
            }
        )
    }

    suspend fun updateSavingsGoal(goal: SavingsGoalEntity) = db.withTransaction {
        db.savingsGoalDao().update(goal)
    }

    suspend fun addSavingsContribution(
        goalId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        description: String
    ): Result<Unit> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Contribution must be positive."))
        return db.withTransaction {
            val goal = db.savingsGoalDao().getById(goalId)
                ?: return@withTransaction Result.failure(IllegalStateException("Savings goal not found."))
            insertSavingsTransferInternal(
                goalId = goalId,
                goalName = goal.name,
                walletId = walletId,
                type = SavingsTxType.CONTRIBUTION,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                description = description.trim().ifBlank { "Saved to ${goal.name}" }
            )
            Result.success(Unit)
        }
    }

    suspend fun withdrawFromSavings(
        goalId: Long,
        targetWalletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        description: String
    ): Result<Unit> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Withdrawal must be positive."))
        return db.withTransaction {
            val goal = db.savingsGoalDao().getById(goalId)
                ?: return@withTransaction Result.failure(IllegalStateException("Savings goal not found."))
            val txns = db.savingsTransactionDao().getByGoalId(goalId)
            val currentSaved = goal.initialAmountPaise + txns.sumOf {
                if (it.type == SavingsTxType.CONTRIBUTION) it.amountPaise else -it.amountPaise
            }
            if (amountPaise > currentSaved) {
                return@withTransaction Result.failure(IllegalArgumentException("Insufficient balance in ${goal.name}."))
            }
            insertSavingsTransferInternal(
                goalId = goalId,
                goalName = goal.name,
                walletId = targetWalletId,
                type = SavingsTxType.WITHDRAWAL,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                description = description.trim().ifBlank { "Withdrawn from ${goal.name}" }
            )
            Result.success(Unit)
        }
    }

    private suspend fun insertSavingsTransferInternal(
        goalId: Long,
        goalName: String,
        walletId: Long,
        type: String,
        amountPaise: Long,
        dateMillis: Long,
        description: String
    ) {
        val now = System.currentTimeMillis()
        val txType = if (type == SavingsTxType.CONTRIBUTION) {
            TransactionType.SAVINGS_CONTRIBUTION
        } else {
            TransactionType.SAVINGS_WITHDRAWAL
        }
        val txId = db.transactionDao().insert(
            TransactionEntity(
                type = txType,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                walletId = walletId,
                referenceId = goalId,
                description = description.ifBlank { goalName },
                createdAt = now,
                updatedAt = now
            )
        )
        db.savingsTransactionDao().insert(
            SavingsTransactionEntity(
                goalId = goalId,
                walletId = walletId,
                transactionId = txId,
                type = type,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                description = description,
                createdAt = now
            )
        )
    }

    suspend fun deleteSavingsTransaction(savingsTx: SavingsTransactionEntity) = db.withTransaction {
        db.transactionDao().deleteById(savingsTx.transactionId)
        db.savingsTransactionDao().deleteById(savingsTx.id)
    }

    suspend fun deleteSavingsGoal(goalId: Long) = db.withTransaction {
        val txns = db.savingsTransactionDao().getByGoalId(goalId)
        txns.forEach { db.transactionDao().deleteById(it.transactionId) }
        db.savingsGoalDao().deleteById(goalId)
    }

    // --- BUDGETS ---

    suspend fun saveBudget(budget: BudgetEntity): Long = db.withTransaction {
        if (budget.id == 0L) db.budgetDao().insert(budget)
        else {
            db.budgetDao().update(budget)
            budget.id
        }
    }

    suspend fun deleteBudget(budgetId: Long) = db.withTransaction {
        db.budgetDao().deleteById(budgetId)
    }

    // --- CENTRAL TRANSACTION EDIT & ATOMIC DELETE ---

    suspend fun updateTransaction(updated: TransactionEntity) = db.withTransaction {
        val now = System.currentTimeMillis()
        db.transactionDao().update(updated.copy(updatedAt = now))
        // Sync linked records if applicable
        when (updated.type) {
            TransactionType.INCOME_RECEIVED -> {
                db.earningPaymentDao().getByTransactionId(updated.id)?.let { ep ->
                    db.earningPaymentDao().update(
                        ep.copy(
                            amountPaise = updated.amountPaise,
                            walletId = updated.walletId,
                            dateMillis = updated.dateMillis,
                            notes = updated.notes
                        )
                    )
                    db.earningDao().getById(ep.earningId)?.let { earning ->
                        val totalPaid = db.earningPaymentDao().getByEarningId(earning.id).sumOf { it.amountPaise }
                        val newStatus = when {
                            totalPaid >= earning.totalAmountPaise -> EarningStatus.RECEIVED
                            totalPaid > 0L -> EarningStatus.PARTIALLY_RECEIVED
                            else -> EarningStatus.PENDING
                        }
                        db.earningDao().update(earning.copy(status = newStatus, updatedAt = now))
                    }
                }
            }
            TransactionType.SAVINGS_CONTRIBUTION, TransactionType.SAVINGS_WITHDRAWAL -> {
                db.savingsTransactionDao().getByTransactionId(updated.id)?.let { st ->
                    db.savingsTransactionDao().update(
                        st.copy(
                            amountPaise = updated.amountPaise,
                            walletId = updated.walletId,
                            dateMillis = updated.dateMillis,
                            description = updated.description
                        )
                    )
                }
            }
        }
    }

    suspend fun deleteTransactionAtomically(tx: TransactionEntity) = db.withTransaction {
        when (tx.type) {
            TransactionType.INCOME_RECEIVED -> {
                db.earningPaymentDao().getByTransactionId(tx.id)?.let { ep ->
                    db.earningPaymentDao().deleteById(ep.id)
                    db.earningDao().getById(ep.earningId)?.let { earning ->
                        val totalPaid = db.earningPaymentDao().getByEarningId(earning.id).sumOf { it.amountPaise }
                        val newStatus = when {
                            totalPaid >= earning.totalAmountPaise -> EarningStatus.RECEIVED
                            totalPaid > 0L -> EarningStatus.PARTIALLY_RECEIVED
                            else -> EarningStatus.PENDING
                        }
                        db.earningDao().update(earning.copy(status = newStatus, updatedAt = System.currentTimeMillis()))
                    }
                }
                db.transactionDao().deleteById(tx.id)
            }
            TransactionType.LENDING_GIVEN -> {
                val lending = db.lendingDao().getByTransactionId(tx.id)
                if (lending != null) {
                    val reps = db.lendingRepaymentDao().getByLendingId(lending.id)
                    reps.forEach { db.transactionDao().deleteById(it.transactionId) }
                    db.lendingDao().deleteById(lending.id)
                }
                db.transactionDao().deleteById(tx.id)
            }
            TransactionType.LENDING_REPAYMENT -> {
                db.lendingRepaymentDao().getByTransactionId(tx.id)?.let {
                    db.lendingRepaymentDao().deleteById(it.id)
                }
                db.transactionDao().deleteById(tx.id)
            }
            TransactionType.BORROWING_RECEIVED -> {
                val borrowing = db.borrowingDao().getByTransactionId(tx.id)
                if (borrowing != null) {
                    val reps = db.borrowingRepaymentDao().getByBorrowingId(borrowing.id)
                    reps.forEach { db.transactionDao().deleteById(it.transactionId) }
                    db.borrowingDao().deleteById(borrowing.id)
                }
                db.transactionDao().deleteById(tx.id)
            }
            TransactionType.BORROWING_REPAYMENT -> {
                db.borrowingRepaymentDao().getByTransactionId(tx.id)?.let {
                    db.borrowingRepaymentDao().deleteById(it.id)
                }
                db.transactionDao().deleteById(tx.id)
            }
            TransactionType.SAVINGS_CONTRIBUTION, TransactionType.SAVINGS_WITHDRAWAL -> {
                db.savingsTransactionDao().getByTransactionId(tx.id)?.let {
                    db.savingsTransactionDao().deleteById(it.id)
                }
                db.transactionDao().deleteById(tx.id)
            }
            else -> {
                db.transactionDao().deleteById(tx.id)
            }
        }
    }

    suspend fun upsertAppSettings(settings: AppSettingsEntity) {
        db.appSettingsDao().upsert(settings)
    }
}
