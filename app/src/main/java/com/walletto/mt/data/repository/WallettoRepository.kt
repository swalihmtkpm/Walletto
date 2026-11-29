package com.walletto.mt.data.repository

import androidx.room.withTransaction
import com.walletto.mt.core.database.AppSettingsEntity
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
import com.walletto.mt.core.database.ReminderEntity
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.SavingsTransactionEntity
import com.walletto.mt.core.database.SavingsTxType
import com.walletto.mt.core.database.SyncOperation
import com.walletto.mt.core.database.SyncQueueEntity
import com.walletto.mt.core.database.SyncStatus
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.database.UserScope
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.database.WallettoDatabase
import com.walletto.mt.data.sync.SyncCollections
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Atomic, Offline-First, Account-Isolated Repository coordinating all Room tables.
 * - All reads/writes are strictly scoped to activeUserId ("guest" or Firebase UID).
 * - Signing out or switching accounts NEVER deletes local SQLite data.
 * - Every mutation atomically marks sync metadata and enqueues sync work for signed-in users.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WallettoRepository(private val db: WallettoDatabase) {

    private val _activeUserId = MutableStateFlow(UserScope.GUEST)
    val activeUserIdFlow: StateFlow<String> = _activeUserId.asStateFlow()

    val currentUserId: String get() = _activeUserId.value

    suspend fun setActiveUser(userId: String) {
        val safeUid = userId.ifBlank { UserScope.GUEST }
        _activeUserId.value = safeUid
        WallettoDatabase.seedInitialStructure(db, safeUid)
    }

    private fun pendingStatusFor(userId: String): String =
        if (userId == UserScope.GUEST) SyncStatus.LOCAL_ONLY else SyncStatus.PENDING_UPLOAD

    private suspend fun enqueueIfCloudUser(
        userId: String,
        collection: String,
        syncId: String,
        localRowId: Long,
        operation: String = SyncOperation.UPSERT
    ) {
        if (userId == UserScope.GUEST) return
        val existing = db.syncQueueDao().findItem(userId, collection, syncId)
        db.syncQueueDao().upsert(
            SyncQueueEntity(
                id = existing?.id ?: 0L,
                userId = userId,
                collectionName = collection,
                syncId = syncId,
                localRowId = localRowId,
                operation = operation,
                status = SyncStatus.PENDING_UPLOAD,
                retryCount = 0,
                lastError = "",
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    val walletsFlow: Flow<List<WalletEntity>> = _activeUserId.flatMapLatest { db.walletDao().observeActiveWallets(it) }
    val transactionsFlow: Flow<List<TransactionEntity>> = _activeUserId.flatMapLatest { db.transactionDao().observeAll(it) }
    val cashSourcesFlow: Flow<List<CashSourceEntity>> = _activeUserId.flatMapLatest { db.cashSourceDao().observeAll(it) }
    val cashEarningsFlow: Flow<List<CashEarningEntity>> = _activeUserId.flatMapLatest { db.cashEarningDao().observeAll(it) }
    val cashEarningPaymentsFlow: Flow<List<CashEarningPaymentEntity>> = _activeUserId.flatMapLatest { db.cashEarningPaymentDao().observeAll(it) }
    val incomeFoldersFlow: Flow<List<IncomeFolderEntity>> = _activeUserId.flatMapLatest { db.incomeFolderDao().observeAll(it) }
    val earningsFlow: Flow<List<EarningEntity>> = _activeUserId.flatMapLatest { db.earningDao().observeAll(it) }
    val earningPaymentsFlow: Flow<List<EarningPaymentEntity>> = _activeUserId.flatMapLatest { db.earningPaymentDao().observeAll(it) }
    val expenseCategoriesFlow: Flow<List<ExpenseCategoryEntity>> = _activeUserId.flatMapLatest { db.expenseCategoryDao().observeAll(it) }
    val lendingsFlow: Flow<List<LendingEntity>> = _activeUserId.flatMapLatest { db.lendingDao().observeAll(it) }
    val lendingRepaymentsFlow: Flow<List<LendingRepaymentEntity>> = _activeUserId.flatMapLatest { db.lendingRepaymentDao().observeAll(it) }
    val borrowingsFlow: Flow<List<BorrowingEntity>> = _activeUserId.flatMapLatest { db.borrowingDao().observeAll(it) }
    val borrowingRepaymentsFlow: Flow<List<BorrowingRepaymentEntity>> = _activeUserId.flatMapLatest { db.borrowingRepaymentDao().observeAll(it) }
    val savingsGoalsFlow: Flow<List<SavingsGoalEntity>> = _activeUserId.flatMapLatest { db.savingsGoalDao().observeAll(it) }
    val savingsTransactionsFlow: Flow<List<SavingsTransactionEntity>> = _activeUserId.flatMapLatest { db.savingsTransactionDao().observeAll(it) }
    val budgetsFlow: Flow<List<BudgetEntity>> = _activeUserId.flatMapLatest { db.budgetDao().observeAll(it) }
    val remindersFlow: Flow<List<ReminderEntity>> = _activeUserId.flatMapLatest { db.reminderDao().observeAll(it) }
    val pendingSyncCountFlow: Flow<Int> = _activeUserId.flatMapLatest { db.syncQueueDao().observePendingCount(it) }

    suspend fun hasGuestLocalData(): Boolean {
        val tx = db.transactionDao().getAllSync(UserScope.GUEST)
        val cashSrc = db.cashSourceDao().getAllSync(UserScope.GUEST)
        val earn = db.earningDao().getAllSync(UserScope.GUEST)
        return tx.isNotEmpty() || cashSrc.isNotEmpty() || earn.isNotEmpty()
    }

    /**
     * Migrates local guest records into a newly signed-in Google account when user chooses to keep guest data.
     */
    suspend fun migrateGuestDataToUser(targetUserId: String) = db.withTransaction {
        if (targetUserId == UserScope.GUEST || targetUserId.isBlank()) return@withTransaction
        db.walletDao().migrateUser(UserScope.GUEST, targetUserId)
        db.transactionDao().migrateUser(UserScope.GUEST, targetUserId)
        db.cashSourceDao().migrateUser(UserScope.GUEST, targetUserId)
        db.cashEarningDao().migrateUser(UserScope.GUEST, targetUserId)
        db.cashEarningPaymentDao().migrateUser(UserScope.GUEST, targetUserId)
        db.incomeFolderDao().migrateUser(UserScope.GUEST, targetUserId)
        db.earningDao().migrateUser(UserScope.GUEST, targetUserId)
        db.earningPaymentDao().migrateUser(UserScope.GUEST, targetUserId)
        db.expenseCategoryDao().migrateUser(UserScope.GUEST, targetUserId)
        db.lendingDao().migrateUser(UserScope.GUEST, targetUserId)
        db.lendingRepaymentDao().migrateUser(UserScope.GUEST, targetUserId)
        db.borrowingDao().migrateUser(UserScope.GUEST, targetUserId)
        db.borrowingRepaymentDao().migrateUser(UserScope.GUEST, targetUserId)
        db.savingsGoalDao().migrateUser(UserScope.GUEST, targetUserId)
        db.savingsTransactionDao().migrateUser(UserScope.GUEST, targetUserId)
        db.budgetDao().migrateUser(UserScope.GUEST, targetUserId)
        db.reminderDao().migrateUser(UserScope.GUEST, targetUserId)
    }

    // --- DEDICATED CASH SOURCES MANAGEMENT ---

    suspend fun saveCashSource(source: CashSourceEntity): Long = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val prepared = source.copy(
            userId = uid,
            updatedAt = now,
            syncStatus = pendingStatusFor(uid),
            version = if (source.id == 0L) 1 else source.version + 1
        )
        val rowId = if (prepared.id == 0L) db.cashSourceDao().insert(prepared)
        else {
            db.cashSourceDao().update(prepared)
            prepared.id
        }
        enqueueIfCloudUser(uid, SyncCollections.CASH_SOURCES, prepared.syncId, rowId)
        rowId
    }

    suspend fun reorderCashSources(sources: List<CashSourceEntity>) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        sources.forEachIndexed { idx, src ->
            val updated = src.copy(
                sortOrder = idx,
                updatedAt = now,
                syncStatus = pendingStatusFor(uid),
                version = src.version + 1
            )
            db.cashSourceDao().update(updated)
            enqueueIfCloudUser(uid, SyncCollections.CASH_SOURCES, updated.syncId, updated.id)
        }
    }

    suspend fun deleteCashSourceSafely(source: CashSourceEntity): Result<Unit> = db.withTransaction {
        val count = db.cashSourceDao().countEarningsInSource(source.id)
        if (count > 0) {
            Result.failure(IllegalStateException("Cash source has $count earning records. Delete them first."))
        } else {
            val uid = currentUserId
            val softDeleted = source.copy(
                isDeleted = true,
                updatedAt = System.currentTimeMillis(),
                syncStatus = pendingStatusFor(uid),
                version = source.version + 1
            )
            db.cashSourceDao().update(softDeleted)
            enqueueIfCloudUser(uid, SyncCollections.CASH_SOURCES, softDeleted.syncId, softDeleted.id, SyncOperation.DELETE)
            Result.success(Unit)
        }
    }

    /**
     * Records a new Cash Earning under a Cash Source.
     * - PENDING / OVERDUE: increases Total Earnings & Pending Earnings ONLY. NEVER increases Available Wallet Balance.
     * - RECEIVED: creates earning + 1 CashEarningPaymentEntity + 1 INCOME_RECEIVED Transaction -> credits wallet ONCE.
     * - PARTIALLY_RECEIVED: credits wallet ONCE for initialPaidPaise ONLY.
     */
    suspend fun addCashEarning(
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
    ): Result<Long> {
        if (totalAmountPaise <= 0L) return Result.failure(IllegalArgumentException("Amount must be positive."))
        val actualPaid = when (status) {
            CashEarningStatus.RECEIVED -> totalAmountPaise
            CashEarningStatus.PENDING, CashEarningStatus.OVERDUE -> 0L
            CashEarningStatus.PARTIALLY_RECEIVED -> initialPaidPaise.coerceIn(0L, totalAmountPaise)
            else -> 0L
        }
        if (actualPaid > 0L && destinationWalletId == null) {
            return Result.failure(IllegalArgumentException("Please select a destination wallet."))
        }
        val derivedStatus = when {
            actualPaid >= totalAmountPaise -> CashEarningStatus.RECEIVED
            actualPaid > 0L -> CashEarningStatus.PARTIALLY_RECEIVED
            status == CashEarningStatus.OVERDUE -> CashEarningStatus.OVERDUE
            else -> CashEarningStatus.PENDING
        }

        return Result.success(
            db.withTransaction {
                val uid = currentUserId
                val now = System.currentTimeMillis()
                val syncState = pendingStatusFor(uid)
                val cleanPerson = personName.trim().ifBlank { customerName.trim() }
                val cleanCustomer = customerName.trim().ifBlank { cleanPerson }
                val payDate = actualPaymentDateMillis ?: dateMillis

                val earningEntity = CashEarningEntity(
                    sourceId = sourceId,
                    personName = cleanPerson,
                    customerName = cleanCustomer,
                    serviceDescription = serviceDescription.trim(),
                    totalAmountPaise = totalAmountPaise,
                    dateMillis = dateMillis,
                    expectedPaymentDateMillis = expectedPaymentDateMillis,
                    actualPaymentDateMillis = if (actualPaid > 0L) payDate else null,
                    status = derivedStatus,
                    destinationWalletId = if (actualPaid > 0L) destinationWalletId else null,
                    paymentMethod = paymentMethod,
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now,
                    userId = uid,
                    syncStatus = syncState
                )
                val earningId = db.cashEarningDao().insert(earningEntity)
                enqueueIfCloudUser(uid, SyncCollections.CASH_EARNINGS, earningEntity.syncId, earningId)

                if (actualPaid > 0L && destinationWalletId != null) {
                    val sourceName = db.cashSourceDao().getById(sourceId)?.name ?: "Cash Source"
                    val tx = TransactionEntity(
                        type = TransactionType.INCOME_RECEIVED,
                        amountPaise = actualPaid,
                        dateMillis = payDate,
                        walletId = destinationWalletId,
                        cashSourceId = sourceId,
                        referenceId = earningId,
                        relatedPerson = cleanCustomer.ifBlank { cleanPerson },
                        description = "$sourceName: ${serviceDescription.trim()}",
                        notes = notes.trim(),
                        paymentMethod = paymentMethod,
                        createdAt = now,
                        updatedAt = now,
                        userId = uid,
                        syncStatus = syncState
                    )
                    val txId = db.transactionDao().insert(tx)
                    enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, txId)

                    val payment = CashEarningPaymentEntity(
                        cashEarningId = earningId,
                        walletId = destinationWalletId,
                        transactionId = txId,
                        amountPaise = actualPaid,
                        paymentDateMillis = payDate,
                        paymentMethod = paymentMethod,
                        notes = if (actualPaid < totalAmountPaise) "Initial partial payment" else "Received in full",
                        createdAt = now,
                        updatedAt = now,
                        userId = uid,
                        syncStatus = syncState
                    )
                    val payId = db.cashEarningPaymentDao().insert(payment)
                    enqueueIfCloudUser(uid, SyncCollections.CASH_EARNING_PAYMENTS, payment.syncId, payId)
                }

                if (derivedStatus != CashEarningStatus.RECEIVED && expectedPaymentDateMillis != null) {
                    db.reminderDao().insert(
                        ReminderEntity(
                            title = "Expected payment: ${cleanCustomer.ifBlank { serviceDescription.trim() }}",
                            message = serviceDescription.trim(),
                            type = "CASH_SOURCE_DUE",
                            referenceId = earningId,
                            dueDateMillis = expectedPaymentDateMillis,
                            userId = uid
                        )
                    )
                }
                earningId
            }
        )
    }

    /**
     * Records a full (MARK AS RECEIVED) or partial payment against a Cash Earning.
     * Atomically:
     * - Pending Earnings decreases by amountPaise
     * - Received Earnings increases by amountPaise
     * - Selected Wallet Balance increases by amountPaise EXACTLY ONCE
     * - Total Earnings remains UNCHANGED
     */
    suspend fun recordCashEarningPayment(
        cashEarningId: Long,
        walletId: Long,
        amountPaise: Long,
        paymentDateMillis: Long,
        paymentMethod: String,
        notes: String
    ): Result<Unit> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Payment amount must be positive."))
        return db.withTransaction {
            val earning = db.cashEarningDao().getById(cashEarningId)
                ?: return@withTransaction Result.failure(IllegalStateException("Cash earning record not found."))
            val existingPaid = db.cashEarningPaymentDao().getByEarningId(cashEarningId).sumOf { it.amountPaise }
            val remaining = (earning.totalAmountPaise - existingPaid).coerceAtLeast(0L)
            if (remaining == 0L) {
                return@withTransaction Result.failure(IllegalStateException("This earning is already fully received."))
            }
            if (amountPaise > remaining) {
                return@withTransaction Result.failure(IllegalArgumentException("Payment exceeds remaining pending balance."))
            }

            val uid = currentUserId
            val now = System.currentTimeMillis()
            val syncState = pendingStatusFor(uid)
            val sourceName = db.cashSourceDao().getById(earning.sourceId)?.name ?: "Cash Source"
            val labelPerson = earning.customerName.ifBlank { earning.personName }

            val tx = TransactionEntity(
                type = TransactionType.INCOME_RECEIVED,
                amountPaise = amountPaise,
                dateMillis = paymentDateMillis,
                walletId = walletId,
                cashSourceId = earning.sourceId,
                referenceId = cashEarningId,
                relatedPerson = labelPerson,
                description = "$sourceName payment: ${earning.serviceDescription}",
                notes = notes.trim(),
                paymentMethod = paymentMethod,
                createdAt = now,
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val txId = db.transactionDao().insert(tx)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, txId)

            val payment = CashEarningPaymentEntity(
                cashEarningId = cashEarningId,
                walletId = walletId,
                transactionId = txId,
                amountPaise = amountPaise,
                paymentDateMillis = paymentDateMillis,
                paymentMethod = paymentMethod,
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val payId = db.cashEarningPaymentDao().insert(payment)
            enqueueIfCloudUser(uid, SyncCollections.CASH_EARNING_PAYMENTS, payment.syncId, payId)

            val newPaid = existingPaid + amountPaise
            val newStatus = if (newPaid >= earning.totalAmountPaise) {
                CashEarningStatus.RECEIVED
            } else {
                CashEarningStatus.PARTIALLY_RECEIVED
            }
            val updatedEarning = earning.copy(
                status = newStatus,
                actualPaymentDateMillis = paymentDateMillis,
                destinationWalletId = walletId,
                updatedAt = now,
                syncStatus = syncState,
                version = earning.version + 1
            )
            db.cashEarningDao().update(updatedEarning)
            enqueueIfCloudUser(uid, SyncCollections.CASH_EARNINGS, updatedEarning.syncId, updatedEarning.id)
            Result.success(Unit)
        }
    }

    suspend fun deleteCashEarning(cashEarningId: Long) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        val earning = db.cashEarningDao().getById(cashEarningId) ?: return@withTransaction
        val payments = db.cashEarningPaymentDao().getByEarningId(cashEarningId)
        payments.forEach { payment ->
            db.transactionDao().getById(payment.transactionId)?.let { tx ->
                val delTx = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
                db.transactionDao().update(delTx)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, delTx.syncId, delTx.id, SyncOperation.DELETE)
            }
            val delPay = payment.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = payment.version + 1)
            db.cashEarningPaymentDao().update(delPay)
            enqueueIfCloudUser(uid, SyncCollections.CASH_EARNING_PAYMENTS, delPay.syncId, delPay.id, SyncOperation.DELETE)
        }
        val delEarn = earning.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = earning.version + 1)
        db.cashEarningDao().update(delEarn)
        enqueueIfCloudUser(uid, SyncCollections.CASH_EARNINGS, delEarn.syncId, delEarn.id, SyncOperation.DELETE)
    }

    // --- WALLETS ---

    suspend fun saveWallet(wallet: WalletEntity): Long = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val prepared = wallet.copy(
            userId = uid,
            updatedAt = now,
            syncStatus = pendingStatusFor(uid),
            version = if (wallet.id == 0L) 1 else wallet.version + 1
        )
        val rowId = if (prepared.id == 0L) db.walletDao().insert(prepared)
        else {
            db.walletDao().update(prepared)
            prepared.id
        }
        enqueueIfCloudUser(uid, SyncCollections.WALLETS, prepared.syncId, rowId)
        rowId
    }

    suspend fun deleteWalletSafely(wallet: WalletEntity): Result<Unit> = db.withTransaction {
        val txCount = db.walletDao().countTransactionsForWallet(wallet.id)
        if (txCount > 0) {
            Result.failure(IllegalStateException("Wallet has $txCount linked transactions. Archive or move them first."))
        } else {
            val all = db.walletDao().getAllWalletsSync(currentUserId).filter { !it.isArchived }
            if (all.size <= 1) {
                Result.failure(IllegalStateException("At least one active wallet is required."))
            } else {
                val uid = currentUserId
                val del = wallet.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), syncStatus = pendingStatusFor(uid), version = wallet.version + 1)
                db.walletDao().update(del)
                enqueueIfCloudUser(uid, SyncCollections.WALLETS, del.syncId, del.id, SyncOperation.DELETE)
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
                val uid = currentUserId
                val now = System.currentTimeMillis()
                val fromName = db.walletDao().getById(fromWalletId)?.name ?: "Wallet"
                val toName = db.walletDao().getById(toWalletId)?.name ?: "Wallet"
                val tx = TransactionEntity(
                    type = TransactionType.WALLET_TRANSFER,
                    amountPaise = amountPaise,
                    dateMillis = dateMillis,
                    walletId = fromWalletId,
                    targetWalletId = toWalletId,
                    description = description.ifBlank { "Transfer: $fromName → $toName" },
                    notes = notes,
                    createdAt = now,
                    updatedAt = now,
                    userId = uid,
                    syncStatus = pendingStatusFor(uid)
                )
                val id = db.transactionDao().insert(tx)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, id)
                id
            }
        )
    }

    // --- INCOME FOLDERS & EARNINGS ---

    suspend fun saveIncomeFolder(folder: IncomeFolderEntity): Long = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val prepared = folder.copy(
            userId = uid,
            updatedAt = now,
            syncStatus = pendingStatusFor(uid),
            version = if (folder.id == 0L) 1 else folder.version + 1
        )
        val rowId = if (prepared.id == 0L) db.incomeFolderDao().insert(prepared)
        else {
            db.incomeFolderDao().update(prepared)
            prepared.id
        }
        enqueueIfCloudUser(uid, SyncCollections.INCOME_FOLDERS, prepared.syncId, rowId)
        rowId
    }

    suspend fun reorderIncomeFolders(folders: List<IncomeFolderEntity>) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        folders.forEachIndexed { idx, folder ->
            val updated = folder.copy(sortOrder = idx, updatedAt = now, syncStatus = pendingStatusFor(uid), version = folder.version + 1)
            db.incomeFolderDao().update(updated)
            enqueueIfCloudUser(uid, SyncCollections.INCOME_FOLDERS, updated.syncId, updated.id)
        }
    }

    suspend fun deleteIncomeFolderSafely(folder: IncomeFolderEntity): Result<Unit> = db.withTransaction {
        val count = db.incomeFolderDao().countEarningsInFolder(folder.id)
        if (count > 0) {
            Result.failure(IllegalStateException("Folder has $count earning records. Delete or move them before removing the folder."))
        } else {
            val uid = currentUserId
            val del = folder.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), syncStatus = pendingStatusFor(uid), version = folder.version + 1)
            db.incomeFolderDao().update(del)
            enqueueIfCloudUser(uid, SyncCollections.INCOME_FOLDERS, del.syncId, del.id, SyncOperation.DELETE)
            Result.success(Unit)
        }
    }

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
                val uid = currentUserId
                val now = System.currentTimeMillis()
                val syncState = pendingStatusFor(uid)
                val earningEntity = EarningEntity(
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
                    updatedAt = now,
                    userId = uid,
                    syncStatus = syncState
                )
                val earningId = db.earningDao().insert(earningEntity)
                enqueueIfCloudUser(uid, SyncCollections.EARNINGS, earningEntity.syncId, earningId)
                if (actualPaid > 0L && walletId != null) {
                    val folderName = db.incomeFolderDao().getById(folderId)?.name ?: "Income"
                    val tx = TransactionEntity(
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
                        updatedAt = now,
                        userId = uid,
                        syncStatus = syncState
                    )
                    val txId = db.transactionDao().insert(tx)
                    enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, txId)

                    val ep = EarningPaymentEntity(
                        earningId = earningId,
                        walletId = walletId,
                        transactionId = txId,
                        amountPaise = actualPaid,
                        dateMillis = dateMillis,
                        paymentMethod = paymentMethod,
                        notes = if (actualPaid < totalAmountPaise) "Initial partial payment" else "Full payment",
                        createdAt = now,
                        updatedAt = now,
                        userId = uid,
                        syncStatus = syncState
                    )
                    val epId = db.earningPaymentDao().insert(ep)
                    enqueueIfCloudUser(uid, SyncCollections.EARNING_PAYMENTS, ep.syncId, epId)
                }
                if (derivedStatus != EarningStatus.RECEIVED && expectedPaymentDateMillis != null) {
                    db.reminderDao().insert(
                        ReminderEntity(
                            title = "Pending payment: ${customerName.trim().ifBlank { serviceDescription.trim() }}",
                            message = serviceDescription.trim(),
                            type = "PENDING_EARNING",
                            referenceId = earningId,
                            dueDateMillis = expectedPaymentDateMillis,
                            userId = uid
                        )
                    )
                }
                earningId
            }
        )
    }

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

            val uid = currentUserId
            val now = System.currentTimeMillis()
            val syncState = pendingStatusFor(uid)
            val tx = TransactionEntity(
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
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val txId = db.transactionDao().insert(tx)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, txId)

            val ep = EarningPaymentEntity(
                earningId = earningId,
                walletId = walletId,
                transactionId = txId,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                paymentMethod = paymentMethod,
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val epId = db.earningPaymentDao().insert(ep)
            enqueueIfCloudUser(uid, SyncCollections.EARNING_PAYMENTS, ep.syncId, epId)

            val newPaid = existingPaid + amountPaise
            val newStatus = if (newPaid >= earning.totalAmountPaise) EarningStatus.RECEIVED else EarningStatus.PARTIALLY_RECEIVED
            val updated = earning.copy(status = newStatus, updatedAt = now, syncStatus = syncState, version = earning.version + 1)
            db.earningDao().update(updated)
            enqueueIfCloudUser(uid, SyncCollections.EARNINGS, updated.syncId, updated.id)
            Result.success(Unit)
        }
    }

    suspend fun updateEarningMetadata(earning: EarningEntity) = db.withTransaction {
        val uid = currentUserId
        val existingPaid = db.earningPaymentDao().getByEarningId(earning.id).sumOf { it.amountPaise }
        val derivedStatus = when {
            existingPaid >= earning.totalAmountPaise -> EarningStatus.RECEIVED
            existingPaid > 0L -> EarningStatus.PARTIALLY_RECEIVED
            else -> EarningStatus.PENDING
        }
        val updated = earning.copy(
            status = derivedStatus,
            updatedAt = System.currentTimeMillis(),
            syncStatus = pendingStatusFor(uid),
            version = earning.version + 1
        )
        db.earningDao().update(updated)
        enqueueIfCloudUser(uid, SyncCollections.EARNINGS, updated.syncId, updated.id)
    }

    suspend fun deleteEarning(earningId: Long) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        val earning = db.earningDao().getById(earningId) ?: return@withTransaction
        val payments = db.earningPaymentDao().getByEarningId(earningId)
        payments.forEach { payment ->
            db.transactionDao().getById(payment.transactionId)?.let { tx ->
                val delTx = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
                db.transactionDao().update(delTx)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, delTx.syncId, delTx.id, SyncOperation.DELETE)
            }
            val delP = payment.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = payment.version + 1)
            db.earningPaymentDao().update(delP)
            enqueueIfCloudUser(uid, SyncCollections.EARNING_PAYMENTS, delP.syncId, delP.id, SyncOperation.DELETE)
        }
        val delE = earning.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = earning.version + 1)
        db.earningDao().update(delE)
        enqueueIfCloudUser(uid, SyncCollections.EARNINGS, delE.syncId, delE.id, SyncOperation.DELETE)
    }

    // --- EXPENSE CATEGORIES & EXPENSES ---

    suspend fun saveExpenseCategory(category: ExpenseCategoryEntity): Long = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val prepared = category.copy(
            userId = uid,
            updatedAt = now,
            syncStatus = pendingStatusFor(uid),
            version = if (category.id == 0L) 1 else category.version + 1
        )
        val id = if (prepared.id == 0L) db.expenseCategoryDao().insert(prepared)
        else {
            db.expenseCategoryDao().update(prepared)
            prepared.id
        }
        enqueueIfCloudUser(uid, SyncCollections.EXPENSE_CATEGORIES, prepared.syncId, id)
        id
    }

    suspend fun reorderExpenseCategories(categories: List<ExpenseCategoryEntity>) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        categories.forEachIndexed { index, cat ->
            val u = cat.copy(sortOrder = index, updatedAt = now, syncStatus = pendingStatusFor(uid), version = cat.version + 1)
            db.expenseCategoryDao().update(u)
            enqueueIfCloudUser(uid, SyncCollections.EXPENSE_CATEGORIES, u.syncId, u.id)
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
        val uid = currentUserId
        val del = category.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), syncStatus = pendingStatusFor(uid), version = category.version + 1)
        db.expenseCategoryDao().update(del)
        enqueueIfCloudUser(uid, SyncCollections.EXPENSE_CATEGORIES, del.syncId, del.id, SyncOperation.DELETE)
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
                val uid = currentUserId
                val now = System.currentTimeMillis()
                val tx = TransactionEntity(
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
                    updatedAt = now,
                    userId = uid,
                    syncStatus = pendingStatusFor(uid)
                )
                val id = db.transactionDao().insert(tx)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, id)
                id
            }
        )
    }

    // --- LENDING ---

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
                val uid = currentUserId
                val now = System.currentTimeMillis()
                val syncState = pendingStatusFor(uid)
                val tx = TransactionEntity(
                    type = TransactionType.LENDING_GIVEN,
                    amountPaise = amountPaise,
                    dateMillis = lendingDateMillis,
                    walletId = walletId,
                    relatedPerson = personName.trim(),
                    description = description.trim().ifBlank { "Lent to ${personName.trim()}" },
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now,
                    userId = uid,
                    syncStatus = syncState
                )
                val txId = db.transactionDao().insert(tx)
                val lending = LendingEntity(
                    personName = personName.trim(),
                    amountPaise = amountPaise,
                    walletId = walletId,
                    transactionId = txId,
                    lendingDateMillis = lendingDateMillis,
                    expectedReturnDateMillis = expectedReturnDateMillis,
                    description = description.trim(),
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now,
                    userId = uid,
                    syncStatus = syncState
                )
                val lendingId = db.lendingDao().insert(lending)
                val linkedTx = tx.copy(id = txId, referenceId = lendingId)
                db.transactionDao().update(linkedTx)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, linkedTx.syncId, txId)
                enqueueIfCloudUser(uid, SyncCollections.LENDINGS, lending.syncId, lendingId)
                if (expectedReturnDateMillis != null) {
                    db.reminderDao().insert(
                        ReminderEntity(
                            title = "Lending return due: ${personName.trim()}",
                            message = description.trim(),
                            type = "LENDING_DUE",
                            referenceId = lendingId,
                            dueDateMillis = expectedReturnDateMillis,
                            userId = uid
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
            val uid = currentUserId
            val now = System.currentTimeMillis()
            val syncState = pendingStatusFor(uid)
            val tx = TransactionEntity(
                type = TransactionType.LENDING_REPAYMENT,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                walletId = walletId,
                referenceId = lendingId,
                relatedPerson = lending.personName,
                description = "Repayment from ${lending.personName}",
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val txId = db.transactionDao().insert(tx)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, txId)

            val rep = LendingRepaymentEntity(
                lendingId = lendingId,
                walletId = walletId,
                transactionId = txId,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val repId = db.lendingRepaymentDao().insert(rep)
            enqueueIfCloudUser(uid, SyncCollections.LENDING_REPAYMENTS, rep.syncId, repId)
            Result.success(Unit)
        }
    }

    suspend fun deleteLending(lendingId: Long) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        val lending = db.lendingDao().getById(lendingId) ?: return@withTransaction
        val repayments = db.lendingRepaymentDao().getByLendingId(lendingId)
        repayments.forEach { rep ->
            db.transactionDao().getById(rep.transactionId)?.let { tx ->
                val d = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
                db.transactionDao().update(d)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, d.syncId, d.id, SyncOperation.DELETE)
            }
            val dr = rep.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = rep.version + 1)
            db.lendingRepaymentDao().update(dr)
            enqueueIfCloudUser(uid, SyncCollections.LENDING_REPAYMENTS, dr.syncId, dr.id, SyncOperation.DELETE)
        }
        db.transactionDao().getById(lending.transactionId)?.let { tx ->
            val d = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
            db.transactionDao().update(d)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, d.syncId, d.id, SyncOperation.DELETE)
        }
        val dl = lending.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = lending.version + 1)
        db.lendingDao().update(dl)
        enqueueIfCloudUser(uid, SyncCollections.LENDINGS, dl.syncId, dl.id, SyncOperation.DELETE)
    }

    // --- BORROWING ---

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
                val uid = currentUserId
                val now = System.currentTimeMillis()
                val syncState = pendingStatusFor(uid)
                val tx = TransactionEntity(
                    type = TransactionType.BORROWING_RECEIVED,
                    amountPaise = amountPaise,
                    dateMillis = borrowingDateMillis,
                    walletId = walletId,
                    relatedPerson = lenderName.trim(),
                    description = description.trim().ifBlank { "Borrowed from ${lenderName.trim()}" },
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now,
                    userId = uid,
                    syncStatus = syncState
                )
                val txId = db.transactionDao().insert(tx)
                val borrowing = BorrowingEntity(
                    lenderName = lenderName.trim(),
                    amountPaise = amountPaise,
                    walletId = walletId,
                    transactionId = txId,
                    borrowingDateMillis = borrowingDateMillis,
                    expectedRepaymentDateMillis = expectedRepaymentDateMillis,
                    description = description.trim(),
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now,
                    userId = uid,
                    syncStatus = syncState
                )
                val borrowingId = db.borrowingDao().insert(borrowing)
                val linkedTx = tx.copy(id = txId, referenceId = borrowingId)
                db.transactionDao().update(linkedTx)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, linkedTx.syncId, txId)
                enqueueIfCloudUser(uid, SyncCollections.BORROWINGS, borrowing.syncId, borrowingId)
                if (expectedRepaymentDateMillis != null) {
                    db.reminderDao().insert(
                        ReminderEntity(
                            title = "Debt repayment due: ${lenderName.trim()}",
                            message = description.trim(),
                            type = "BORROWING_DUE",
                            referenceId = borrowingId,
                            dueDateMillis = expectedRepaymentDateMillis,
                            userId = uid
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
            val uid = currentUserId
            val now = System.currentTimeMillis()
            val syncState = pendingStatusFor(uid)
            val tx = TransactionEntity(
                type = TransactionType.BORROWING_REPAYMENT,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                walletId = walletId,
                referenceId = borrowingId,
                relatedPerson = borrowing.lenderName,
                description = "Repaid ${borrowing.lenderName}",
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val txId = db.transactionDao().insert(tx)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, txId)

            val rep = BorrowingRepaymentEntity(
                borrowingId = borrowingId,
                walletId = walletId,
                transactionId = txId,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                userId = uid,
                syncStatus = syncState
            )
            val repId = db.borrowingRepaymentDao().insert(rep)
            enqueueIfCloudUser(uid, SyncCollections.BORROWING_REPAYMENTS, rep.syncId, repId)
            Result.success(Unit)
        }
    }

    suspend fun deleteBorrowing(borrowingId: Long) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        val borrowing = db.borrowingDao().getById(borrowingId) ?: return@withTransaction
        val repayments = db.borrowingRepaymentDao().getByBorrowingId(borrowingId)
        repayments.forEach { rep ->
            db.transactionDao().getById(rep.transactionId)?.let { tx ->
                val d = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
                db.transactionDao().update(d)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, d.syncId, d.id, SyncOperation.DELETE)
            }
            val dr = rep.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = rep.version + 1)
            db.borrowingRepaymentDao().update(dr)
            enqueueIfCloudUser(uid, SyncCollections.BORROWING_REPAYMENTS, dr.syncId, dr.id, SyncOperation.DELETE)
        }
        db.transactionDao().getById(borrowing.transactionId)?.let { tx ->
            val d = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
            db.transactionDao().update(d)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, d.syncId, d.id, SyncOperation.DELETE)
        }
        val dbDel = borrowing.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = borrowing.version + 1)
        db.borrowingDao().update(dbDel)
        enqueueIfCloudUser(uid, SyncCollections.BORROWINGS, dbDel.syncId, dbDel.id, SyncOperation.DELETE)
    }

    // --- SAVINGS GOALS ---

    suspend fun createSavingsGoal(
        goal: SavingsGoalEntity,
        initialContributionPaise: Long = 0L,
        sourceWalletId: Long? = null
    ): Result<Long> {
        if (goal.name.isBlank()) return Result.failure(IllegalArgumentException("Goal name is required."))
        if (goal.targetAmountPaise <= 0L) return Result.failure(IllegalArgumentException("Target amount must be positive."))
        return Result.success(
            db.withTransaction {
                val uid = currentUserId
                val now = System.currentTimeMillis()
                val prepared = goal.copy(userId = uid, updatedAt = now, syncStatus = pendingStatusFor(uid))
                val goalId = db.savingsGoalDao().insert(prepared)
                enqueueIfCloudUser(uid, SyncCollections.SAVINGS_GOALS, prepared.syncId, goalId)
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
        val uid = currentUserId
        val updated = goal.copy(updatedAt = System.currentTimeMillis(), syncStatus = pendingStatusFor(uid), version = goal.version + 1)
        db.savingsGoalDao().update(updated)
        enqueueIfCloudUser(uid, SyncCollections.SAVINGS_GOALS, updated.syncId, updated.id)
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
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        val txType = if (type == SavingsTxType.CONTRIBUTION) {
            TransactionType.SAVINGS_CONTRIBUTION
        } else {
            TransactionType.SAVINGS_WITHDRAWAL
        }
        val tx = TransactionEntity(
            type = txType,
            amountPaise = amountPaise,
            dateMillis = dateMillis,
            walletId = walletId,
            referenceId = goalId,
            description = description.ifBlank { goalName },
            createdAt = now,
            updatedAt = now,
            userId = uid,
            syncStatus = syncState
        )
        val txId = db.transactionDao().insert(tx)
        enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, tx.syncId, txId)

        val st = SavingsTransactionEntity(
            goalId = goalId,
            walletId = walletId,
            transactionId = txId,
            type = type,
            amountPaise = amountPaise,
            dateMillis = dateMillis,
            description = description,
            createdAt = now,
            updatedAt = now,
            userId = uid,
            syncStatus = syncState
        )
        val stId = db.savingsTransactionDao().insert(st)
        enqueueIfCloudUser(uid, SyncCollections.SAVINGS_TRANSACTIONS, st.syncId, stId)
    }

    suspend fun deleteSavingsTransaction(savingsTx: SavingsTransactionEntity) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        db.transactionDao().getById(savingsTx.transactionId)?.let { tx ->
            val d = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
            db.transactionDao().update(d)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, d.syncId, d.id, SyncOperation.DELETE)
        }
        val ds = savingsTx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = savingsTx.version + 1)
        db.savingsTransactionDao().update(ds)
        enqueueIfCloudUser(uid, SyncCollections.SAVINGS_TRANSACTIONS, ds.syncId, ds.id, SyncOperation.DELETE)
    }

    suspend fun deleteSavingsGoal(goalId: Long) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        val goal = db.savingsGoalDao().getById(goalId) ?: return@withTransaction
        val txns = db.savingsTransactionDao().getByGoalId(goalId)
        txns.forEach { st ->
            db.transactionDao().getById(st.transactionId)?.let { tx ->
                val d = tx.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = tx.version + 1)
                db.transactionDao().update(d)
                enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, d.syncId, d.id, SyncOperation.DELETE)
            }
            val dst = st.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = st.version + 1)
            db.savingsTransactionDao().update(dst)
            enqueueIfCloudUser(uid, SyncCollections.SAVINGS_TRANSACTIONS, dst.syncId, dst.id, SyncOperation.DELETE)
        }
        val dg = goal.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = goal.version + 1)
        db.savingsGoalDao().update(dg)
        enqueueIfCloudUser(uid, SyncCollections.SAVINGS_GOALS, dg.syncId, dg.id, SyncOperation.DELETE)
    }

    // --- BUDGETS ---

    suspend fun saveBudget(budget: BudgetEntity): Long = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val prepared = budget.copy(
            userId = uid,
            updatedAt = now,
            syncStatus = pendingStatusFor(uid),
            version = if (budget.id == 0L) 1 else budget.version + 1
        )
        val id = if (prepared.id == 0L) db.budgetDao().insert(prepared)
        else {
            db.budgetDao().update(prepared)
            prepared.id
        }
        enqueueIfCloudUser(uid, SyncCollections.BUDGETS, prepared.syncId, id)
        id
    }

    suspend fun deleteBudget(budgetId: Long) = db.withTransaction {
        val uid = currentUserId
        val existing = db.budgetDao().getAllSync(uid).firstOrNull { it.id == budgetId } ?: return@withTransaction
        val del = existing.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), syncStatus = pendingStatusFor(uid), version = existing.version + 1)
        db.budgetDao().update(del)
        enqueueIfCloudUser(uid, SyncCollections.BUDGETS, del.syncId, del.id, SyncOperation.DELETE)
    }

    // --- CENTRAL TRANSACTION EDIT & ATOMIC DELETE ---

    suspend fun updateTransaction(updated: TransactionEntity) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)
        val savedTx = updated.copy(updatedAt = now, syncStatus = syncState, version = updated.version + 1)
        db.transactionDao().update(savedTx)
        enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, savedTx.syncId, savedTx.id)

        when (updated.type) {
            TransactionType.INCOME_RECEIVED -> {
                db.earningPaymentDao().getByTransactionId(updated.id)?.let { ep ->
                    val uEp = ep.copy(
                        amountPaise = updated.amountPaise,
                        walletId = updated.walletId,
                        dateMillis = updated.dateMillis,
                        notes = updated.notes,
                        updatedAt = now,
                        syncStatus = syncState,
                        version = ep.version + 1
                    )
                    db.earningPaymentDao().update(uEp)
                    enqueueIfCloudUser(uid, SyncCollections.EARNING_PAYMENTS, uEp.syncId, uEp.id)
                    db.earningDao().getById(ep.earningId)?.let { earning ->
                        val totalPaid = db.earningPaymentDao().getByEarningId(earning.id).sumOf { it.amountPaise }
                        val newStatus = when {
                            totalPaid >= earning.totalAmountPaise -> EarningStatus.RECEIVED
                            totalPaid > 0L -> EarningStatus.PARTIALLY_RECEIVED
                            else -> EarningStatus.PENDING
                        }
                        val uE = earning.copy(status = newStatus, updatedAt = now, syncStatus = syncState, version = earning.version + 1)
                        db.earningDao().update(uE)
                        enqueueIfCloudUser(uid, SyncCollections.EARNINGS, uE.syncId, uE.id)
                    }
                }
                db.cashEarningPaymentDao().getByTransactionId(updated.id)?.let { cep ->
                    val uCep = cep.copy(
                        amountPaise = updated.amountPaise,
                        walletId = updated.walletId,
                        paymentDateMillis = updated.dateMillis,
                        notes = updated.notes,
                        updatedAt = now,
                        syncStatus = syncState,
                        version = cep.version + 1
                    )
                    db.cashEarningPaymentDao().update(uCep)
                    enqueueIfCloudUser(uid, SyncCollections.CASH_EARNING_PAYMENTS, uCep.syncId, uCep.id)
                    db.cashEarningDao().getById(cep.cashEarningId)?.let { ce ->
                        val totalPaid = db.cashEarningPaymentDao().getByEarningId(ce.id).sumOf { it.amountPaise }
                        val newStatus = when {
                            totalPaid >= ce.totalAmountPaise -> CashEarningStatus.RECEIVED
                            totalPaid > 0L -> CashEarningStatus.PARTIALLY_RECEIVED
                            else -> CashEarningStatus.PENDING
                        }
                        val uCe = ce.copy(status = newStatus, updatedAt = now, syncStatus = syncState, version = ce.version + 1)
                        db.cashEarningDao().update(uCe)
                        enqueueIfCloudUser(uid, SyncCollections.CASH_EARNINGS, uCe.syncId, uCe.id)
                    }
                }
            }
            TransactionType.SAVINGS_CONTRIBUTION, TransactionType.SAVINGS_WITHDRAWAL -> {
                db.savingsTransactionDao().getByTransactionId(updated.id)?.let { st ->
                    val uSt = st.copy(
                        amountPaise = updated.amountPaise,
                        walletId = updated.walletId,
                        dateMillis = updated.dateMillis,
                        description = updated.description,
                        updatedAt = now,
                        syncStatus = syncState,
                        version = st.version + 1
                    )
                    db.savingsTransactionDao().update(uSt)
                    enqueueIfCloudUser(uid, SyncCollections.SAVINGS_TRANSACTIONS, uSt.syncId, uSt.id)
                }
            }
        }
    }

    suspend fun deleteTransactionAtomically(tx: TransactionEntity) = db.withTransaction {
        val uid = currentUserId
        val now = System.currentTimeMillis()
        val syncState = pendingStatusFor(uid)

        suspend fun softDeleteTx(target: TransactionEntity) {
            val d = target.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = target.version + 1)
            db.transactionDao().update(d)
            enqueueIfCloudUser(uid, SyncCollections.TRANSACTIONS, d.syncId, d.id, SyncOperation.DELETE)
        }

        when (tx.type) {
            TransactionType.INCOME_RECEIVED -> {
                db.earningPaymentDao().getByTransactionId(tx.id)?.let { ep ->
                    val dep = ep.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = ep.version + 1)
                    db.earningPaymentDao().update(dep)
                    enqueueIfCloudUser(uid, SyncCollections.EARNING_PAYMENTS, dep.syncId, dep.id, SyncOperation.DELETE)
                    db.earningDao().getById(ep.earningId)?.let { earning ->
                        val totalPaid = db.earningPaymentDao().getByEarningId(earning.id).sumOf { it.amountPaise }
                        val newStatus = when {
                            totalPaid >= earning.totalAmountPaise -> EarningStatus.RECEIVED
                            totalPaid > 0L -> EarningStatus.PARTIALLY_RECEIVED
                            else -> EarningStatus.PENDING
                        }
                        val uE = earning.copy(status = newStatus, updatedAt = now, syncStatus = syncState, version = earning.version + 1)
                        db.earningDao().update(uE)
                        enqueueIfCloudUser(uid, SyncCollections.EARNINGS, uE.syncId, uE.id)
                    }
                }
                db.cashEarningPaymentDao().getByTransactionId(tx.id)?.let { cep ->
                    val dcep = cep.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = cep.version + 1)
                    db.cashEarningPaymentDao().update(dcep)
                    enqueueIfCloudUser(uid, SyncCollections.CASH_EARNING_PAYMENTS, dcep.syncId, dcep.id, SyncOperation.DELETE)
                    db.cashEarningDao().getById(cep.cashEarningId)?.let { ce ->
                        val totalPaid = db.cashEarningPaymentDao().getByEarningId(ce.id).sumOf { it.amountPaise }
                        val newStatus = when {
                            totalPaid >= ce.totalAmountPaise -> CashEarningStatus.RECEIVED
                            totalPaid > 0L -> CashEarningStatus.PARTIALLY_RECEIVED
                            else -> CashEarningStatus.PENDING
                        }
                        val uCe = ce.copy(status = newStatus, updatedAt = now, syncStatus = syncState, version = ce.version + 1)
                        db.cashEarningDao().update(uCe)
                        enqueueIfCloudUser(uid, SyncCollections.CASH_EARNINGS, uCe.syncId, uCe.id)
                    }
                }
                softDeleteTx(tx)
            }
            TransactionType.LENDING_GIVEN -> {
                db.lendingDao().getByTransactionId(tx.id)?.let { deleteLending(it.id) } ?: softDeleteTx(tx)
            }
            TransactionType.LENDING_REPAYMENT -> {
                db.lendingRepaymentDao().getByTransactionId(tx.id)?.let { rep ->
                    val dr = rep.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = rep.version + 1)
                    db.lendingRepaymentDao().update(dr)
                    enqueueIfCloudUser(uid, SyncCollections.LENDING_REPAYMENTS, dr.syncId, dr.id, SyncOperation.DELETE)
                }
                softDeleteTx(tx)
            }
            TransactionType.BORROWING_RECEIVED -> {
                db.borrowingDao().getByTransactionId(tx.id)?.let { deleteBorrowing(it.id) } ?: softDeleteTx(tx)
            }
            TransactionType.BORROWING_REPAYMENT -> {
                db.borrowingRepaymentDao().getByTransactionId(tx.id)?.let { rep ->
                    val dr = rep.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = rep.version + 1)
                    db.borrowingRepaymentDao().update(dr)
                    enqueueIfCloudUser(uid, SyncCollections.BORROWING_REPAYMENTS, dr.syncId, dr.id, SyncOperation.DELETE)
                }
                softDeleteTx(tx)
            }
            TransactionType.SAVINGS_CONTRIBUTION, TransactionType.SAVINGS_WITHDRAWAL -> {
                db.savingsTransactionDao().getByTransactionId(tx.id)?.let { st ->
                    val dst = st.copy(isDeleted = true, updatedAt = now, syncStatus = syncState, version = st.version + 1)
                    db.savingsTransactionDao().update(dst)
                    enqueueIfCloudUser(uid, SyncCollections.SAVINGS_TRANSACTIONS, dst.syncId, dst.id, SyncOperation.DELETE)
                }
                softDeleteTx(tx)
            }
            else -> softDeleteTx(tx)
        }
    }

    suspend fun upsertAppSettings(settings: AppSettingsEntity) {
        db.appSettingsDao().upsert(settings)
    }
}
