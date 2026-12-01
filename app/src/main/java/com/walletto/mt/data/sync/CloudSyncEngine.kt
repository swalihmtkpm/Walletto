package com.walletto.mt.data.sync

import android.content.Context
import androidx.room.withTransaction
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.walletto.mt.core.database.BorrowingEntity
import com.walletto.mt.core.database.BorrowingRepaymentEntity
import com.walletto.mt.core.database.BudgetEntity
import com.walletto.mt.core.database.CashEarningEntity
import com.walletto.mt.core.database.CashEarningPaymentEntity
import com.walletto.mt.core.database.CashSourceEntity
import com.walletto.mt.core.database.EarningEntity
import com.walletto.mt.core.database.EarningPaymentEntity
import com.walletto.mt.core.database.ExpenseCategoryEntity
import com.walletto.mt.core.database.IncomeFolderEntity
import com.walletto.mt.core.database.LendingEntity
import com.walletto.mt.core.database.LendingRepaymentEntity
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.SavingsTransactionEntity
import com.walletto.mt.core.database.SyncStatus
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.UserScope
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.database.WallettoDatabase
import com.walletto.mt.core.security.SettingsDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object SyncCollections {
    const val WALLETS = "wallets"
    const val TRANSACTIONS = "transactions"
    const val CASH_SOURCES = "cash_sources"
    const val CASH_EARNINGS = "cash_earnings"
    const val CASH_EARNING_PAYMENTS = "cash_earning_payments"
    const val INCOME_FOLDERS = "income_folders"
    const val EARNINGS = "earnings"
    const val EARNING_PAYMENTS = "earning_payments"
    const val EXPENSE_CATEGORIES = "expense_categories"
    const val LENDINGS = "lendings"
    const val LENDING_REPAYMENTS = "lending_repayments"
    const val BORROWINGS = "borrowings"
    const val BORROWING_REPAYMENTS = "borrowing_repayments"
    const val SAVINGS_GOALS = "savings_goals"
    const val SAVINGS_TRANSACTIONS = "savings_transactions"
    const val BUDGETS = "budgets"
}

data class SyncUiState(
    val isOnline: Boolean = false,
    val isSyncing: Boolean = false,
    val progress: Float = 0f,
    val pendingCount: Int = 0,
    val lastSyncMillis: Long = 0L,
    val lastError: String? = null,
    val uploadedCount: Int = 0,
    val pulledCount: Int = 0
)

/**
 * Local-First Cloud Sync Engine using the provisioned named Firestore database.
 * - Room SQLite is ALWAYS the primary source of truth.
 * - Zero Firestore operations ever run in Guest mode or when FirebaseAuth.currentUser == null.
 * - Preserves all local data on offline errors, sync errors, or sign-out.
 */
class CloudSyncEngine(
    context: Context,
    private val db: WallettoDatabase,
    private val settings: SettingsDataStore,
    val connectivityObserver: ConnectivityObserver
) {
    private val appContext: Context = context.applicationContext

    private val firestoreOrNull: FirebaseFirestore? by lazy {
        if (!com.walletto.mt.core.auth.AuthManager.ensureFirebaseInitialized(appContext)) return@lazy null
        runCatching {
            val resId = appContext.resources.getIdentifier(
                "firestore_database_id",
                "string",
                appContext.packageName
            )
            val dbId = if (resId != 0) appContext.getString(resId) else ""
            if (dbId.isNotBlank()) FirebaseFirestore.getInstance(dbId)
            else FirebaseFirestore.getInstance()
        }.getOrNull()
    }

    private val firestore: FirebaseFirestore
        get() = firestoreOrNull
            ?: throw IllegalStateException("Firebase Cloud Sync is not configured in this build.")

    private val authOrNull get() = runCatching {
        if (!com.walletto.mt.core.auth.AuthManager.ensureFirebaseInitialized(appContext)) null else Firebase.auth
    }.getOrNull()

    private val syncMutex = Mutex()

    private val _syncState = MutableStateFlow(
        SyncUiState(isOnline = connectivityObserver.isCurrentlyOnline())
    )
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    fun updateOnlineState(online: Boolean) {
        _syncState.update { it.copy(isOnline = online) }
    }

    fun updatePendingCount(count: Int, lastSyncMillis: Long) {
        _syncState.update { it.copy(pendingCount = count, lastSyncMillis = lastSyncMillis) }
    }

    fun clearSyncError() {
        _syncState.update { it.copy(lastError = null) }
    }

    suspend fun syncUserProfile(
        userId: String,
        displayName: String,
        email: String,
        photoUrl: String,
        currencyCode: String = "INR"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val currentUser = authOrNull?.currentUser
        val fs = firestoreOrNull
        if (currentUser == null || fs == null || currentUser.uid != userId || userId == UserScope.GUEST) {
            return@withContext Result.success(Unit)
        }
        val path = "users/$userId"
        val docRef = fs.collection("users").document(userId)
        try {
            val snap = docRef.get().await()
            val mutableFields = buildMap<String, Any> {
                put("displayName", displayName.trim().ifBlank { "Walletto User" }.take(100))
                if (email.isNotBlank()) put("email", email.trim().take(254))
                if (photoUrl.isNotBlank()) put("photoUrl", photoUrl.trim().take(1000))
                put("currencyCode", currencyCode.take(10))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (snap.exists()) {
                docRef.update(mutableFields).await()
            } else {
                docRef.set(
                    mutableFields + mapOf(
                        "userId" to userId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncNow(userId: String): Result<String> = withContext(Dispatchers.IO) {
        if (userId == UserScope.GUEST) {
            return@withContext Result.success("Guest mode active (local-only storage).")
        }
        val currentUser = authOrNull?.currentUser
        if (currentUser == null || firestoreOrNull == null || currentUser.uid != userId) {
            val msg = "Offline mode: changes saved locally and will sync when signed in online."
            _syncState.update { it.copy(isSyncing = false, lastError = null) }
            return@withContext Result.success(msg)
        }
        if (!connectivityObserver.isCurrentlyOnline()) {
            _syncState.update { it.copy(isOnline = false, isSyncing = false) }
            return@withContext Result.failure(IllegalStateException("Device is offline. Changes are safely queued locally."))
        }

        syncMutex.withLock {
            _syncState.update { it.copy(isSyncing = true, progress = 0.05f, lastError = null) }
            var uploaded = 0
            var pulled = 0
            try {
                // Step 1: Upload all pending/errored records from local Room tables
                uploaded += pushAllPendingForUser(userId)
                _syncState.update { it.copy(progress = 0.55f, uploadedCount = uploaded) }

                // Step 2: Pull & merge remote updates without overwriting unsynced local changes
                pulled += pullAndMergeRemoteForUser(userId)
                _syncState.update { it.copy(progress = 0.95f, pulledCount = pulled) }

                val now = System.currentTimeMillis()
                settings.setLastSyncMillis(now)
                val remainingPending = db.syncQueueDao().getQueueForUser(userId).size
                _syncState.update {
                    it.copy(
                        isSyncing = false,
                        progress = 1f,
                        pendingCount = remainingPending,
                        lastSyncMillis = now,
                        lastError = null
                    )
                }
                Result.success("Sync complete: $uploaded uploaded, $pulled updated from cloud.")
            } catch (e: CancellationException) {
                _syncState.update { it.copy(isSyncing = false) }
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/$userId")
                val friendly = e.localizedMessage ?: "Cloud sync encountered an error. Local data is safe."
                _syncState.update { it.copy(isSyncing = false, lastError = friendly) }
                Result.failure(e)
            }
        }
    }

    private suspend fun upsertDoc(
        userId: String,
        collection: String,
        syncId: String,
        mutableFields: Map<String, Any?>
    ): Boolean {
        val path = "users/$userId/$collection/$syncId"
        val docRef = firestore.collection("users")
            .document(userId)
            .collection(collection)
            .document(syncId)

        val cleanMutable: Map<String, Any> = buildMap {
            mutableFields.forEach { (k, v) -> if (v != null) put(k, v) }
            put("updatedAt", FieldValue.serverTimestamp())
        }

        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(cleanMutable).await()
            } else {
                docRef.set(
                    cleanMutable + mapOf(
                        "userId" to userId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            db.syncQueueDao().deleteByKey(userId, collection, syncId)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            throw e
        }
    }

    private suspend fun pushAllPendingForUser(userId: String): Int {
        var count = 0
        fun needsPush(status: String) = status != SyncStatus.SYNCED

        // 1. Wallets
        db.walletDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { w ->
                upsertDoc(
                    userId, SyncCollections.WALLETS, w.syncId,
                    mapOf(
                        "localId" to w.id,
                        "name" to w.name.take(100),
                        "initialBalancePaise" to w.initialBalancePaise,
                        "iconKey" to w.iconKey.take(50),
                        "colorHex" to w.colorHex.take(16),
                        "description" to w.description.take(500),
                        "sortOrder" to w.sortOrder.coerceAtLeast(0),
                        "archived" to w.isArchived,
                        "deleted" to w.isDeleted,
                        "version" to w.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to w.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.walletDao().update(w.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 2. Cash Sources
        db.cashSourceDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { s ->
                upsertDoc(
                    userId, SyncCollections.CASH_SOURCES, s.syncId,
                    mapOf(
                        "localId" to s.id,
                        "name" to s.name.take(100),
                        "iconKey" to s.iconKey.take(50),
                        "colorHex" to s.colorHex.take(16),
                        "description" to s.description.take(500),
                        "sortOrder" to s.sortOrder.coerceAtLeast(0),
                        "archived" to s.isArchived,
                        "deleted" to s.isDeleted,
                        "version" to s.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to s.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.cashSourceDao().update(s.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 3. Cash Earnings
        db.cashEarningDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { e ->
                upsertDoc(
                    userId, SyncCollections.CASH_EARNINGS, e.syncId,
                    mapOf(
                        "localId" to e.id,
                        "sourceId" to e.sourceId,
                        "personName" to e.personName.take(120),
                        "customerName" to e.customerName.take(120),
                        "serviceDescription" to e.serviceDescription.ifBlank { "Service" }.take(300),
                        "totalAmountPaise" to e.totalAmountPaise.coerceAtLeast(1L),
                        "dateMillis" to e.dateMillis.coerceAtLeast(0L),
                        "expectedPaymentDateMillis" to e.expectedPaymentDateMillis,
                        "actualPaymentDateMillis" to e.actualPaymentDateMillis,
                        "status" to e.status,
                        "destinationWalletId" to e.destinationWalletId,
                        "paymentMethod" to e.paymentMethod.ifBlank { "Cash" }.take(50),
                        "notes" to e.notes.take(1000),
                        "deleted" to e.isDeleted,
                        "version" to e.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to e.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.cashEarningDao().update(e.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 4. Cash Earning Payments
        db.cashEarningPaymentDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { p ->
                upsertDoc(
                    userId, SyncCollections.CASH_EARNING_PAYMENTS, p.syncId,
                    mapOf(
                        "localId" to p.id,
                        "cashEarningId" to p.cashEarningId,
                        "walletId" to p.walletId,
                        "transactionId" to p.transactionId,
                        "amountPaise" to p.amountPaise.coerceAtLeast(1L),
                        "paymentDateMillis" to p.paymentDateMillis.coerceAtLeast(0L),
                        "paymentMethod" to p.paymentMethod.ifBlank { "Cash" }.take(50),
                        "notes" to p.notes.take(1000),
                        "deleted" to p.isDeleted,
                        "version" to p.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to p.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.cashEarningPaymentDao().update(p.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 5. Income Folders
        db.incomeFolderDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { f ->
                upsertDoc(
                    userId, SyncCollections.INCOME_FOLDERS, f.syncId,
                    mapOf(
                        "localId" to f.id,
                        "name" to f.name.take(100),
                        "iconKey" to f.iconKey.take(50),
                        "colorHex" to f.colorHex.take(16),
                        "description" to f.description.take(500),
                        "sortOrder" to f.sortOrder.coerceAtLeast(0),
                        "archived" to f.isArchived,
                        "deleted" to f.isDeleted,
                        "version" to f.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to f.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.incomeFolderDao().update(f.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 6. Expense Categories
        db.expenseCategoryDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { c ->
                upsertDoc(
                    userId, SyncCollections.EXPENSE_CATEGORIES, c.syncId,
                    mapOf(
                        "localId" to c.id,
                        "name" to c.name.take(100),
                        "iconKey" to c.iconKey.take(50),
                        "colorHex" to c.colorHex.take(16),
                        "description" to c.description.take(500),
                        "sortOrder" to c.sortOrder.coerceAtLeast(0),
                        "archived" to c.isArchived,
                        "deleted" to c.isDeleted,
                        "version" to c.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to c.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.expenseCategoryDao().update(c.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 7. Transactions
        db.transactionDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { t ->
                upsertDoc(
                    userId, SyncCollections.TRANSACTIONS, t.syncId,
                    mapOf(
                        "localId" to t.id,
                        "type" to t.type,
                        "amountPaise" to t.amountPaise.coerceAtLeast(1L),
                        "dateMillis" to t.dateMillis.coerceAtLeast(0L),
                        "walletId" to t.walletId,
                        "targetWalletId" to t.targetWalletId,
                        "categoryId" to t.categoryId,
                        "folderId" to t.folderId,
                        "cashSourceId" to t.cashSourceId,
                        "referenceId" to t.referenceId,
                        "relatedPerson" to t.relatedPerson.take(120),
                        "description" to t.description.take(300),
                        "notes" to t.notes.take(1000),
                        "paymentMethod" to t.paymentMethod.ifBlank { "Cash" }.take(50),
                        "deleted" to t.isDeleted,
                        "version" to t.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to t.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.transactionDao().update(t.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 8. Income Earnings & Payments
        db.earningDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { e ->
                upsertDoc(
                    userId, SyncCollections.EARNINGS, e.syncId,
                    mapOf(
                        "localId" to e.id,
                        "folderId" to e.folderId,
                        "customerName" to e.customerName.take(120),
                        "serviceDescription" to e.serviceDescription.ifBlank { "Earning" }.take(300),
                        "totalAmountPaise" to e.totalAmountPaise.coerceAtLeast(1L),
                        "dateMillis" to e.dateMillis.coerceAtLeast(0L),
                        "expectedPaymentDateMillis" to e.expectedPaymentDateMillis,
                        "status" to e.status,
                        "paymentMethod" to e.paymentMethod.ifBlank { "Cash" }.take(50),
                        "notes" to e.notes.take(1000),
                        "deleted" to e.isDeleted,
                        "version" to e.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to e.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.earningDao().update(e.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        db.earningPaymentDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { p ->
                upsertDoc(
                    userId, SyncCollections.EARNING_PAYMENTS, p.syncId,
                    mapOf(
                        "localId" to p.id,
                        "earningId" to p.earningId,
                        "walletId" to p.walletId,
                        "transactionId" to p.transactionId,
                        "amountPaise" to p.amountPaise.coerceAtLeast(1L),
                        "dateMillis" to p.dateMillis.coerceAtLeast(0L),
                        "paymentMethod" to p.paymentMethod.ifBlank { "Cash" }.take(50),
                        "notes" to p.notes.take(1000),
                        "deleted" to p.isDeleted,
                        "version" to p.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to p.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.earningPaymentDao().update(p.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 9. Lendings & Repayments
        db.lendingDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { l ->
                upsertDoc(
                    userId, SyncCollections.LENDINGS, l.syncId,
                    mapOf(
                        "localId" to l.id,
                        "personName" to l.personName.ifBlank { "Person" }.take(120),
                        "amountPaise" to l.amountPaise.coerceAtLeast(1L),
                        "walletId" to l.walletId,
                        "transactionId" to l.transactionId,
                        "lendingDateMillis" to l.lendingDateMillis.coerceAtLeast(0L),
                        "expectedReturnDateMillis" to l.expectedReturnDateMillis,
                        "description" to l.description.take(300),
                        "notes" to l.notes.take(1000),
                        "deleted" to l.isDeleted,
                        "version" to l.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to l.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.lendingDao().update(l.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        db.lendingRepaymentDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { r ->
                upsertDoc(
                    userId, SyncCollections.LENDING_REPAYMENTS, r.syncId,
                    mapOf(
                        "localId" to r.id,
                        "lendingId" to r.lendingId,
                        "walletId" to r.walletId,
                        "transactionId" to r.transactionId,
                        "amountPaise" to r.amountPaise.coerceAtLeast(1L),
                        "dateMillis" to r.dateMillis.coerceAtLeast(0L),
                        "notes" to r.notes.take(1000),
                        "deleted" to r.isDeleted,
                        "version" to r.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to r.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.lendingRepaymentDao().update(r.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 10. Borrowings & Repayments
        db.borrowingDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { b ->
                upsertDoc(
                    userId, SyncCollections.BORROWINGS, b.syncId,
                    mapOf(
                        "localId" to b.id,
                        "lenderName" to b.lenderName.ifBlank { "Lender" }.take(120),
                        "amountPaise" to b.amountPaise.coerceAtLeast(1L),
                        "walletId" to b.walletId,
                        "transactionId" to b.transactionId,
                        "borrowingDateMillis" to b.borrowingDateMillis.coerceAtLeast(0L),
                        "expectedRepaymentDateMillis" to b.expectedRepaymentDateMillis,
                        "description" to b.description.take(300),
                        "notes" to b.notes.take(1000),
                        "deleted" to b.isDeleted,
                        "version" to b.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to b.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.borrowingDao().update(b.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        db.borrowingRepaymentDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { r ->
                upsertDoc(
                    userId, SyncCollections.BORROWING_REPAYMENTS, r.syncId,
                    mapOf(
                        "localId" to r.id,
                        "borrowingId" to r.borrowingId,
                        "walletId" to r.walletId,
                        "transactionId" to r.transactionId,
                        "amountPaise" to r.amountPaise.coerceAtLeast(1L),
                        "dateMillis" to r.dateMillis.coerceAtLeast(0L),
                        "notes" to r.notes.take(1000),
                        "deleted" to r.isDeleted,
                        "version" to r.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to r.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.borrowingRepaymentDao().update(r.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 11. Savings Goals & Transactions
        db.savingsGoalDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { g ->
                upsertDoc(
                    userId, SyncCollections.SAVINGS_GOALS, g.syncId,
                    mapOf(
                        "localId" to g.id,
                        "name" to g.name.take(100),
                        "targetAmountPaise" to g.targetAmountPaise.coerceAtLeast(1L),
                        "initialAmountPaise" to g.initialAmountPaise.coerceAtLeast(0L),
                        "startDateMillis" to g.startDateMillis.coerceAtLeast(0L),
                        "targetDateMillis" to g.targetDateMillis,
                        "iconKey" to g.iconKey.take(50),
                        "colorHex" to g.colorHex.take(16),
                        "description" to g.description.take(500),
                        "sortOrder" to g.sortOrder.coerceAtLeast(0),
                        "archived" to g.isArchived,
                        "deleted" to g.isDeleted,
                        "version" to g.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to g.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.savingsGoalDao().update(g.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        db.savingsTransactionDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { st ->
                upsertDoc(
                    userId, SyncCollections.SAVINGS_TRANSACTIONS, st.syncId,
                    mapOf(
                        "localId" to st.id,
                        "goalId" to st.goalId,
                        "walletId" to st.walletId,
                        "transactionId" to st.transactionId,
                        "type" to st.type,
                        "amountPaise" to st.amountPaise.coerceAtLeast(1L),
                        "dateMillis" to st.dateMillis.coerceAtLeast(0L),
                        "description" to st.description.take(300),
                        "deleted" to st.isDeleted,
                        "version" to st.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to st.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.savingsTransactionDao().update(st.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        // 12. Budgets
        db.budgetDao().getAllRawSync()
            .filter { it.userId == userId && needsPush(it.syncStatus) }
            .forEach { b ->
                upsertDoc(
                    userId, SyncCollections.BUDGETS, b.syncId,
                    mapOf(
                        "localId" to b.id,
                        "name" to b.name.take(120),
                        "categoryId" to b.categoryId,
                        "amountPaise" to b.amountPaise.coerceAtLeast(1L),
                        "periodType" to b.periodType,
                        "startDateMillis" to b.startDateMillis.coerceAtLeast(0L),
                        "endDateMillis" to b.endDateMillis.coerceAtLeast(b.startDateMillis),
                        "alertThresholdsCsv" to b.alertThresholdsCsv.take(100),
                        "deleted" to b.isDeleted,
                        "version" to b.version.coerceAtLeast(1),
                        "clientUpdatedAtMillis" to b.updatedAt.coerceAtLeast(0L)
                    )
                )
                db.budgetDao().update(b.copy(syncStatus = SyncStatus.SYNCED))
                count++
            }

        return count
    }

    private suspend fun fetchCollectionDocs(userId: String, collection: String): List<DocumentSnapshot> {
        val path = "users/$userId/$collection"
        return try {
            firestore.collection("users")
                .document(userId)
                .collection(collection)
                .get()
                .await()
                .documents
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    private suspend fun pullAndMergeRemoteForUser(userId: String): Int {
        var applied = 0
        val remoteWallets = fetchCollectionDocs(userId, SyncCollections.WALLETS)
        val remoteCashSources = fetchCollectionDocs(userId, SyncCollections.CASH_SOURCES)
        val remoteIncomeFolders = fetchCollectionDocs(userId, SyncCollections.INCOME_FOLDERS)
        val remoteExpenseCats = fetchCollectionDocs(userId, SyncCollections.EXPENSE_CATEGORIES)
        val remoteSavingsGoals = fetchCollectionDocs(userId, SyncCollections.SAVINGS_GOALS)
        val remoteTransactions = fetchCollectionDocs(userId, SyncCollections.TRANSACTIONS)
        val remoteCashEarnings = fetchCollectionDocs(userId, SyncCollections.CASH_EARNINGS)
        val remoteCashPayments = fetchCollectionDocs(userId, SyncCollections.CASH_EARNING_PAYMENTS)
        val remoteEarnings = fetchCollectionDocs(userId, SyncCollections.EARNINGS)
        val remoteEarningPayments = fetchCollectionDocs(userId, SyncCollections.EARNING_PAYMENTS)
        val remoteLendings = fetchCollectionDocs(userId, SyncCollections.LENDINGS)
        val remoteLendingRepayments = fetchCollectionDocs(userId, SyncCollections.LENDING_REPAYMENTS)
        val remoteBorrowings = fetchCollectionDocs(userId, SyncCollections.BORROWINGS)
        val remoteBorrowingRepayments = fetchCollectionDocs(userId, SyncCollections.BORROWING_REPAYMENTS)
        val remoteSavingsTransactions = fetchCollectionDocs(userId, SyncCollections.SAVINGS_TRANSACTIONS)
        val remoteBudgets = fetchCollectionDocs(userId, SyncCollections.BUDGETS)

        db.withTransaction {
            val walletIdMap = mutableMapOf<Long, Long>()
            val sourceIdMap = mutableMapOf<Long, Long>()
            val folderIdMap = mutableMapOf<Long, Long>()
            val categoryIdMap = mutableMapOf<Long, Long>()
            val goalIdMap = mutableMapOf<Long, Long>()
            val txIdMap = mutableMapOf<Long, Long>()
            val cashEarningIdMap = mutableMapOf<Long, Long>()
            val earningIdMap = mutableMapOf<Long, Long>()
            val lendingIdMap = mutableMapOf<Long, Long>()
            val borrowingIdMap = mutableMapOf<Long, Long>()

            // 1. Merge Wallets
            for (doc in remoteWallets) {
                val syncId = doc.id
                val remoteLocalId = doc.getLong("localId")
                val rVer = (doc.getLong("version") ?: 1L).toInt()
                val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                val existing = db.walletDao().getBySyncId(userId, syncId)
                val decision = SyncConflictResolver.resolve(
                    existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                    rVer, rUpd
                )
                val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                    val entity = WalletEntity(
                        id = existing?.id ?: 0L,
                        name = doc.getString("name") ?: "Wallet",
                        initialBalancePaise = doc.getLong("initialBalancePaise") ?: 0L,
                        iconKey = doc.getString("iconKey") ?: "wallet",
                        colorHex = doc.getString("colorHex") ?: "#00B04F",
                        description = doc.getString("description") ?: "",
                        sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
                        isArchived = doc.getBoolean("archived") ?: false,
                        createdAt = existing?.createdAt ?: rUpd,
                        updatedAt = rUpd,
                        syncId = syncId,
                        userId = userId,
                        syncStatus = SyncStatus.SYNCED,
                        version = rVer,
                        isDeleted = doc.getBoolean("deleted") ?: false
                    )
                    applied++
                    if (existing != null) {
                        db.walletDao().update(entity)
                        existing.id
                    } else {
                        db.walletDao().insert(entity)
                    }
                } else {
                    existing?.id
                }
                if (remoteLocalId != null && localId != null) walletIdMap[remoteLocalId] = localId
            }

            // 2. Merge Cash Sources
            for (doc in remoteCashSources) {
                val syncId = doc.id
                val remoteLocalId = doc.getLong("localId")
                val rVer = (doc.getLong("version") ?: 1L).toInt()
                val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                val existing = db.cashSourceDao().getBySyncId(userId, syncId)
                val decision = SyncConflictResolver.resolve(
                    existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                    rVer, rUpd
                )
                val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                    val entity = CashSourceEntity(
                        id = existing?.id ?: 0L,
                        name = doc.getString("name") ?: "Cash Source",
                        iconKey = doc.getString("iconKey") ?: "teaching",
                        colorHex = doc.getString("colorHex") ?: "#00B04F",
                        description = doc.getString("description") ?: "",
                        sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
                        isArchived = doc.getBoolean("archived") ?: false,
                        createdAt = existing?.createdAt ?: rUpd,
                        updatedAt = rUpd,
                        syncId = syncId,
                        userId = userId,
                        syncStatus = SyncStatus.SYNCED,
                        version = rVer,
                        isDeleted = doc.getBoolean("deleted") ?: false
                    )
                    applied++
                    if (existing != null) {
                        db.cashSourceDao().update(entity)
                        existing.id
                    } else {
                        db.cashSourceDao().insert(entity)
                    }
                } else {
                    existing?.id
                }
                if (remoteLocalId != null && localId != null) sourceIdMap[remoteLocalId] = localId
            }

            // 3. Merge Income Folders
            for (doc in remoteIncomeFolders) {
                val syncId = doc.id
                val remoteLocalId = doc.getLong("localId")
                val rVer = (doc.getLong("version") ?: 1L).toInt()
                val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                val existing = db.incomeFolderDao().getBySyncId(userId, syncId)
                val decision = SyncConflictResolver.resolve(
                    existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                    rVer, rUpd
                )
                val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                    val entity = IncomeFolderEntity(
                        id = existing?.id ?: 0L,
                        name = doc.getString("name") ?: "Income",
                        iconKey = doc.getString("iconKey") ?: "folder",
                        colorHex = doc.getString("colorHex") ?: "#00B04F",
                        description = doc.getString("description") ?: "",
                        sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
                        isArchived = doc.getBoolean("archived") ?: false,
                        createdAt = existing?.createdAt ?: rUpd,
                        updatedAt = rUpd,
                        syncId = syncId,
                        userId = userId,
                        syncStatus = SyncStatus.SYNCED,
                        version = rVer,
                        isDeleted = doc.getBoolean("deleted") ?: false
                    )
                    applied++
                    if (existing != null) {
                        db.incomeFolderDao().update(entity)
                        existing.id
                    } else {
                        db.incomeFolderDao().insert(entity)
                    }
                } else {
                    existing?.id
                }
                if (remoteLocalId != null && localId != null) folderIdMap[remoteLocalId] = localId
            }

            // 4. Merge Expense Categories
            for (doc in remoteExpenseCats) {
                val syncId = doc.id
                val remoteLocalId = doc.getLong("localId")
                val rVer = (doc.getLong("version") ?: 1L).toInt()
                val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                val existing = db.expenseCategoryDao().getBySyncId(userId, syncId)
                val decision = SyncConflictResolver.resolve(
                    existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                    rVer, rUpd
                )
                val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                    val entity = ExpenseCategoryEntity(
                        id = existing?.id ?: 0L,
                        name = doc.getString("name") ?: "Category",
                        iconKey = doc.getString("iconKey") ?: "shopping",
                        colorHex = doc.getString("colorHex") ?: "#EF5350",
                        description = doc.getString("description") ?: "",
                        sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
                        isArchived = doc.getBoolean("archived") ?: false,
                        createdAt = existing?.createdAt ?: rUpd,
                        updatedAt = rUpd,
                        syncId = syncId,
                        userId = userId,
                        syncStatus = SyncStatus.SYNCED,
                        version = rVer,
                        isDeleted = doc.getBoolean("deleted") ?: false
                    )
                    applied++
                    if (existing != null) {
                        db.expenseCategoryDao().update(entity)
                        existing.id
                    } else {
                        db.expenseCategoryDao().insert(entity)
                    }
                } else {
                    existing?.id
                }
                if (remoteLocalId != null && localId != null) categoryIdMap[remoteLocalId] = localId
            }

            // 5. Merge Savings Goals
            for (doc in remoteSavingsGoals) {
                val syncId = doc.id
                val remoteLocalId = doc.getLong("localId")
                val rVer = (doc.getLong("version") ?: 1L).toInt()
                val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                val existing = db.savingsGoalDao().getBySyncId(userId, syncId)
                val decision = SyncConflictResolver.resolve(
                    existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                    rVer, rUpd
                )
                val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                    val entity = SavingsGoalEntity(
                        id = existing?.id ?: 0L,
                        name = doc.getString("name") ?: "Savings",
                        targetAmountPaise = doc.getLong("targetAmountPaise") ?: 100L,
                        initialAmountPaise = doc.getLong("initialAmountPaise") ?: 0L,
                        startDateMillis = doc.getLong("startDateMillis") ?: rUpd,
                        targetDateMillis = doc.getLong("targetDateMillis"),
                        iconKey = doc.getString("iconKey") ?: "savings",
                        colorHex = doc.getString("colorHex") ?: "#00B04F",
                        description = doc.getString("description") ?: "",
                        sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
                        isArchived = doc.getBoolean("archived") ?: false,
                        createdAt = existing?.createdAt ?: rUpd,
                        updatedAt = rUpd,
                        syncId = syncId,
                        userId = userId,
                        syncStatus = SyncStatus.SYNCED,
                        version = rVer,
                        isDeleted = doc.getBoolean("deleted") ?: false
                    )
                    applied++
                    if (existing != null) {
                        db.savingsGoalDao().update(entity)
                        existing.id
                    } else {
                        db.savingsGoalDao().insert(entity)
                    }
                } else {
                    existing?.id
                }
                if (remoteLocalId != null && localId != null) goalIdMap[remoteLocalId] = localId
            }

            val allWallets = db.walletDao().getAllWalletsSync(userId)
            val fallbackWalletId = allWallets.firstOrNull()?.id
            val validWalletIds = allWallets.map { it.id }.toSet()
            val validSourceIds = db.cashSourceDao().getAllSync(userId).map { it.id }.toSet()
            val validFolderIds = db.incomeFolderDao().getAllSync(userId).map { it.id }.toSet()
            val validCategoryIds = db.expenseCategoryDao().getAllSync(userId).map { it.id }.toSet()
            val validGoalIds = db.savingsGoalDao().getAllSync(userId).map { it.id }.toSet()

            fun mapWallet(raw: Long?): Long? {
                if (raw == null) return null
                return walletIdMap[raw]?.takeIf { it in validWalletIds } ?: raw.takeIf { it in validWalletIds }
            }
            fun mapSource(raw: Long?): Long? {
                if (raw == null) return null
                return sourceIdMap[raw]?.takeIf { it in validSourceIds } ?: raw.takeIf { it in validSourceIds }
            }
            fun mapFolder(raw: Long?): Long? {
                if (raw == null) return null
                return folderIdMap[raw]?.takeIf { it in validFolderIds } ?: raw.takeIf { it in validFolderIds }
            }
            fun mapCategory(raw: Long?): Long? {
                if (raw == null) return null
                return categoryIdMap[raw]?.takeIf { it in validCategoryIds } ?: raw.takeIf { it in validCategoryIds }
            }
            fun mapGoal(raw: Long?): Long? {
                if (raw == null) return null
                return goalIdMap[raw]?.takeIf { it in validGoalIds } ?: raw.takeIf { it in validGoalIds }
            }

            // 6. Merge Transactions (preserving FK integrity)
            if (fallbackWalletId != null) {
                for (doc in remoteTransactions) {
                    val syncId = doc.id
                    val remoteLocalId = doc.getLong("localId")
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.transactionDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val safeTarget = mapWallet(doc.getLong("targetWalletId"))
                        val entity = TransactionEntity(
                            id = existing?.id ?: 0L,
                            type = doc.getString("type") ?: "EXPENSE",
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            dateMillis = doc.getLong("dateMillis") ?: rUpd,
                            walletId = safeWalletId,
                            targetWalletId = safeTarget,
                            categoryId = mapCategory(doc.getLong("categoryId")),
                            folderId = mapFolder(doc.getLong("folderId")),
                            cashSourceId = mapSource(doc.getLong("cashSourceId")),
                            referenceId = doc.getLong("referenceId"),
                            relatedPerson = doc.getString("relatedPerson") ?: "",
                            description = doc.getString("description") ?: "",
                            notes = doc.getString("notes") ?: "",
                            paymentMethod = doc.getString("paymentMethod") ?: "Cash",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        applied++
                        if (existing != null) {
                            db.transactionDao().update(entity)
                            existing.id
                        } else {
                            db.transactionDao().insert(entity)
                        }
                    } else {
                        existing?.id
                    }
                    if (remoteLocalId != null && localId != null) txIdMap[remoteLocalId] = localId
                }
            }

            // 7. Merge Cash Earnings
            val fallbackSourceId = validSourceIds.firstOrNull()
            if (fallbackSourceId != null) {
                for (doc in remoteCashEarnings) {
                    val syncId = doc.id
                    val remoteLocalId = doc.getLong("localId")
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.cashEarningDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                        val safeSource = mapSource(doc.getLong("sourceId")) ?: fallbackSourceId
                        val entity = CashEarningEntity(
                            id = existing?.id ?: 0L,
                            sourceId = safeSource,
                            personName = doc.getString("personName") ?: "",
                            customerName = doc.getString("customerName") ?: "",
                            serviceDescription = doc.getString("serviceDescription") ?: "Service",
                            totalAmountPaise = doc.getLong("totalAmountPaise") ?: 1L,
                            dateMillis = doc.getLong("dateMillis") ?: rUpd,
                            expectedPaymentDateMillis = doc.getLong("expectedPaymentDateMillis"),
                            actualPaymentDateMillis = doc.getLong("actualPaymentDateMillis"),
                            status = doc.getString("status") ?: "PENDING",
                            destinationWalletId = mapWallet(doc.getLong("destinationWalletId")),
                            paymentMethod = doc.getString("paymentMethod") ?: "Cash",
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        applied++
                        if (existing != null) {
                            db.cashEarningDao().update(entity)
                            existing.id
                        } else {
                            db.cashEarningDao().insert(entity)
                        }
                    } else {
                        existing?.id
                    }
                    if (remoteLocalId != null && localId != null) cashEarningIdMap[remoteLocalId] = localId
                }
            }

            // 8. Merge Cash Earning Payments
            val validCashEarningIds = db.cashEarningDao().getAllSync(userId).map { it.id }.toSet()
            if (fallbackWalletId != null && validCashEarningIds.isNotEmpty()) {
                for (doc in remoteCashPayments) {
                    val syncId = doc.id
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.cashEarningPaymentDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    if (decision == MergeDecision.APPLY_REMOTE) {
                        val rawEarningId = doc.getLong("cashEarningId") ?: continue
                        val earningId = cashEarningIdMap[rawEarningId]?.takeIf { it in validCashEarningIds }
                            ?: rawEarningId.takeIf { it in validCashEarningIds }
                            ?: continue
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val rawTxId = doc.getLong("transactionId") ?: 0L
                        val mappedTxId = txIdMap[rawTxId] ?: rawTxId
                        val entity = CashEarningPaymentEntity(
                            id = existing?.id ?: 0L,
                            cashEarningId = earningId,
                            walletId = safeWalletId,
                            transactionId = mappedTxId,
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            paymentDateMillis = doc.getLong("paymentDateMillis") ?: rUpd,
                            paymentMethod = doc.getString("paymentMethod") ?: "Cash",
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        if (existing != null) db.cashEarningPaymentDao().update(entity) else db.cashEarningPaymentDao().insert(entity)
                        applied++
                    }
                }
            }

            // 9. Merge Income Folder Earnings
            val fallbackFolderId = validFolderIds.firstOrNull()
            if (fallbackFolderId != null) {
                for (doc in remoteEarnings) {
                    val syncId = doc.id
                    val remoteLocalId = doc.getLong("localId")
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.earningDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                        val safeFolder = mapFolder(doc.getLong("folderId")) ?: fallbackFolderId
                        val entity = EarningEntity(
                            id = existing?.id ?: 0L,
                            folderId = safeFolder,
                            customerName = doc.getString("customerName") ?: "",
                            serviceDescription = doc.getString("serviceDescription") ?: "Earning",
                            totalAmountPaise = doc.getLong("totalAmountPaise") ?: 1L,
                            dateMillis = doc.getLong("dateMillis") ?: rUpd,
                            expectedPaymentDateMillis = doc.getLong("expectedPaymentDateMillis"),
                            status = doc.getString("status") ?: "PENDING",
                            paymentMethod = doc.getString("paymentMethod") ?: "Cash",
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        applied++
                        if (existing != null) {
                            db.earningDao().update(entity)
                            existing.id
                        } else {
                            db.earningDao().insert(entity)
                        }
                    } else {
                        existing?.id
                    }
                    if (remoteLocalId != null && localId != null) earningIdMap[remoteLocalId] = localId
                }
            }

            // 10. Merge Income Folder Earning Payments
            val validEarningIds = db.earningDao().getAllSync(userId).map { it.id }.toSet()
            if (fallbackWalletId != null && validEarningIds.isNotEmpty()) {
                for (doc in remoteEarningPayments) {
                    val syncId = doc.id
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.earningPaymentDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    if (decision == MergeDecision.APPLY_REMOTE) {
                        val rawEarningId = doc.getLong("earningId") ?: continue
                        val earningId = earningIdMap[rawEarningId]?.takeIf { it in validEarningIds }
                            ?: rawEarningId.takeIf { it in validEarningIds }
                            ?: continue
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val rawTxId = doc.getLong("transactionId") ?: 0L
                        val mappedTxId = txIdMap[rawTxId] ?: rawTxId
                        val entity = EarningPaymentEntity(
                            id = existing?.id ?: 0L,
                            earningId = earningId,
                            walletId = safeWalletId,
                            transactionId = mappedTxId,
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            dateMillis = doc.getLong("dateMillis") ?: rUpd,
                            paymentMethod = doc.getString("paymentMethod") ?: "Cash",
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        if (existing != null) db.earningPaymentDao().update(entity) else db.earningPaymentDao().insert(entity)
                        applied++
                    }
                }
            }

            // 11. Merge Lendings
            if (fallbackWalletId != null) {
                for (doc in remoteLendings) {
                    val syncId = doc.id
                    val remoteLocalId = doc.getLong("localId")
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.lendingDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val rawTxId = doc.getLong("transactionId") ?: 0L
                        val mappedTxId = txIdMap[rawTxId] ?: rawTxId
                        val entity = LendingEntity(
                            id = existing?.id ?: 0L,
                            personName = doc.getString("personName") ?: "Person",
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            walletId = safeWalletId,
                            transactionId = mappedTxId,
                            lendingDateMillis = doc.getLong("lendingDateMillis") ?: rUpd,
                            expectedReturnDateMillis = doc.getLong("expectedReturnDateMillis"),
                            description = doc.getString("description") ?: "",
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        applied++
                        if (existing != null) {
                            db.lendingDao().update(entity)
                            existing.id
                        } else {
                            db.lendingDao().insert(entity)
                        }
                    } else {
                        existing?.id
                    }
                    if (remoteLocalId != null && localId != null) lendingIdMap[remoteLocalId] = localId
                }
            }

            // 12. Merge Lending Repayments
            val validLendingIds = db.lendingDao().getAllSync(userId).map { it.id }.toSet()
            if (fallbackWalletId != null && validLendingIds.isNotEmpty()) {
                for (doc in remoteLendingRepayments) {
                    val syncId = doc.id
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.lendingRepaymentDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    if (decision == MergeDecision.APPLY_REMOTE) {
                        val rawLendingId = doc.getLong("lendingId") ?: continue
                        val lendingId = lendingIdMap[rawLendingId]?.takeIf { it in validLendingIds }
                            ?: rawLendingId.takeIf { it in validLendingIds }
                            ?: continue
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val rawTxId = doc.getLong("transactionId") ?: 0L
                        val mappedTxId = txIdMap[rawTxId] ?: rawTxId
                        val entity = LendingRepaymentEntity(
                            id = existing?.id ?: 0L,
                            lendingId = lendingId,
                            walletId = safeWalletId,
                            transactionId = mappedTxId,
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            dateMillis = doc.getLong("dateMillis") ?: rUpd,
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        if (existing != null) db.lendingRepaymentDao().update(entity) else db.lendingRepaymentDao().insert(entity)
                        applied++
                    }
                }
            }

            // 13. Merge Borrowings
            if (fallbackWalletId != null) {
                for (doc in remoteBorrowings) {
                    val syncId = doc.id
                    val remoteLocalId = doc.getLong("localId")
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.borrowingDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    val localId = if (decision == MergeDecision.APPLY_REMOTE) {
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val rawTxId = doc.getLong("transactionId") ?: 0L
                        val mappedTxId = txIdMap[rawTxId] ?: rawTxId
                        val entity = BorrowingEntity(
                            id = existing?.id ?: 0L,
                            lenderName = doc.getString("lenderName") ?: "Lender",
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            walletId = safeWalletId,
                            transactionId = mappedTxId,
                            borrowingDateMillis = doc.getLong("borrowingDateMillis") ?: rUpd,
                            expectedRepaymentDateMillis = doc.getLong("expectedRepaymentDateMillis"),
                            description = doc.getString("description") ?: "",
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        applied++
                        if (existing != null) {
                            db.borrowingDao().update(entity)
                            existing.id
                        } else {
                            db.borrowingDao().insert(entity)
                        }
                    } else {
                        existing?.id
                    }
                    if (remoteLocalId != null && localId != null) borrowingIdMap[remoteLocalId] = localId
                }
            }

            // 14. Merge Borrowing Repayments
            val validBorrowingIds = db.borrowingDao().getAllSync(userId).map { it.id }.toSet()
            if (fallbackWalletId != null && validBorrowingIds.isNotEmpty()) {
                for (doc in remoteBorrowingRepayments) {
                    val syncId = doc.id
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.borrowingRepaymentDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    if (decision == MergeDecision.APPLY_REMOTE) {
                        val rawBorrowingId = doc.getLong("borrowingId") ?: continue
                        val borrowingId = borrowingIdMap[rawBorrowingId]?.takeIf { it in validBorrowingIds }
                            ?: rawBorrowingId.takeIf { it in validBorrowingIds }
                            ?: continue
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val rawTxId = doc.getLong("transactionId") ?: 0L
                        val mappedTxId = txIdMap[rawTxId] ?: rawTxId
                        val entity = BorrowingRepaymentEntity(
                            id = existing?.id ?: 0L,
                            borrowingId = borrowingId,
                            walletId = safeWalletId,
                            transactionId = mappedTxId,
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            dateMillis = doc.getLong("dateMillis") ?: rUpd,
                            notes = doc.getString("notes") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        if (existing != null) db.borrowingRepaymentDao().update(entity) else db.borrowingRepaymentDao().insert(entity)
                        applied++
                    }
                }
            }

            // 15. Merge Savings Transactions
            if (fallbackWalletId != null && validGoalIds.isNotEmpty()) {
                for (doc in remoteSavingsTransactions) {
                    val syncId = doc.id
                    val rVer = (doc.getLong("version") ?: 1L).toInt()
                    val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                    val existing = db.savingsTransactionDao().getBySyncId(userId, syncId)
                    val decision = SyncConflictResolver.resolve(
                        existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                        rVer, rUpd
                    )
                    if (decision == MergeDecision.APPLY_REMOTE) {
                        val goalId = mapGoal(doc.getLong("goalId")) ?: continue
                        val safeWalletId = mapWallet(doc.getLong("walletId")) ?: fallbackWalletId
                        val rawTxId = doc.getLong("transactionId") ?: 0L
                        val mappedTxId = txIdMap[rawTxId] ?: rawTxId
                        val entity = SavingsTransactionEntity(
                            id = existing?.id ?: 0L,
                            goalId = goalId,
                            walletId = safeWalletId,
                            transactionId = mappedTxId,
                            type = doc.getString("type") ?: "CONTRIBUTION",
                            amountPaise = doc.getLong("amountPaise") ?: 1L,
                            dateMillis = doc.getLong("dateMillis") ?: rUpd,
                            description = doc.getString("description") ?: "",
                            createdAt = existing?.createdAt ?: rUpd,
                            updatedAt = rUpd,
                            syncId = syncId,
                            userId = userId,
                            syncStatus = SyncStatus.SYNCED,
                            version = rVer,
                            isDeleted = doc.getBoolean("deleted") ?: false
                        )
                        if (existing != null) db.savingsTransactionDao().update(entity) else db.savingsTransactionDao().insert(entity)
                        applied++
                    }
                }
            }

            // 16. Merge Budgets
            for (doc in remoteBudgets) {
                val syncId = doc.id
                val rVer = (doc.getLong("version") ?: 1L).toInt()
                val rUpd = doc.getLong("clientUpdatedAtMillis") ?: 0L
                val existing = db.budgetDao().getBySyncId(userId, syncId)
                val decision = SyncConflictResolver.resolve(
                    existing?.let { SyncMetadataSnapshot(it.syncId, it.version, it.updatedAt, it.syncStatus, it.isDeleted) },
                    rVer, rUpd
                )
                if (decision == MergeDecision.APPLY_REMOTE) {
                    val entity = BudgetEntity(
                        id = existing?.id ?: 0L,
                        name = doc.getString("name") ?: "Budget",
                        categoryId = mapCategory(doc.getLong("categoryId")),
                        amountPaise = doc.getLong("amountPaise") ?: 1L,
                        periodType = doc.getString("periodType") ?: "MONTHLY",
                        startDateMillis = doc.getLong("startDateMillis") ?: rUpd,
                        endDateMillis = doc.getLong("endDateMillis") ?: rUpd,
                        alertThresholdsCsv = doc.getString("alertThresholdsCsv") ?: "50,75,90,100",
                        createdAt = existing?.createdAt ?: rUpd,
                        updatedAt = rUpd,
                        syncId = syncId,
                        userId = userId,
                        syncStatus = SyncStatus.SYNCED,
                        version = rVer,
                        isDeleted = doc.getBoolean("deleted") ?: false
                    )
                    if (existing != null) db.budgetDao().update(entity) else db.budgetDao().insert(entity)
                    applied++
                }
            }
        }
        return applied
    }
}
