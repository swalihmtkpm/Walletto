package com.walletto.mt.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WalletDao {
    @Query("SELECT * FROM wallets WHERE userId = :userId AND isArchived = 0 AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActiveWallets(userId: String): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets WHERE userId = :userId AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllWalletsSync(userId: String): List<WalletEntity>

    @Query("SELECT * FROM wallets ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllRawSync(): List<WalletEntity>

    @Query("SELECT * FROM wallets WHERE id = :id")
    suspend fun getById(id: Long): WalletEntity?

    @Query("SELECT * FROM wallets WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): WalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(wallet: WalletEntity): Long

    @Update
    suspend fun update(wallet: WalletEntity)

    @Delete
    suspend fun delete(wallet: WalletEntity)

    @Query("SELECT COUNT(*) FROM transactions WHERE isDeleted = 0 AND (walletId = :walletId OR targetWalletId = :walletId)")
    suspend fun countTransactionsForWallet(walletId: Long): Int

    @Query("UPDATE wallets SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE transactions SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long)

    @Query("SELECT COUNT(*) FROM transactions WHERE isDeleted = 0 AND categoryId = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int

    @Query("UPDATE transactions SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface CashSourceDao {
    @Query("SELECT * FROM cash_sources WHERE userId = :userId AND isArchived = 0 AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(userId: String): Flow<List<CashSourceEntity>>

    @Query("SELECT * FROM cash_sources WHERE userId = :userId AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(userId: String): List<CashSourceEntity>

    @Query("SELECT * FROM cash_sources ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllRawSync(): List<CashSourceEntity>

    @Query("SELECT * FROM cash_sources WHERE id = :id")
    suspend fun getById(id: Long): CashSourceEntity?

    @Query("SELECT * FROM cash_sources WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): CashSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(source: CashSourceEntity): Long

    @Update
    suspend fun update(source: CashSourceEntity)

    @Delete
    suspend fun delete(source: CashSourceEntity)

    @Query("SELECT COUNT(*) FROM cash_earnings WHERE isDeleted = 0 AND sourceId = :sourceId")
    suspend fun countEarningsInSource(sourceId: Long): Int

    @Query("UPDATE cash_sources SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface CashEarningDao {
    @Query("SELECT * FROM cash_earnings WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<CashEarningEntity>>

    @Query("SELECT * FROM cash_earnings WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<CashEarningEntity>

    @Query("SELECT * FROM cash_earnings ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<CashEarningEntity>

    @Query("SELECT * FROM cash_earnings WHERE id = :id")
    suspend fun getById(id: Long): CashEarningEntity?

    @Query("SELECT * FROM cash_earnings WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): CashEarningEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(earning: CashEarningEntity): Long

    @Update
    suspend fun update(earning: CashEarningEntity)

    @Query("DELETE FROM cash_earnings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE cash_earnings SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface CashEarningPaymentDao {
    @Query("SELECT * FROM cash_earning_payments WHERE userId = :userId AND isDeleted = 0 ORDER BY paymentDateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<CashEarningPaymentEntity>>

    @Query("SELECT * FROM cash_earning_payments WHERE userId = :userId AND isDeleted = 0 ORDER BY paymentDateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<CashEarningPaymentEntity>

    @Query("SELECT * FROM cash_earning_payments ORDER BY paymentDateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<CashEarningPaymentEntity>

    @Query("SELECT * FROM cash_earning_payments WHERE cashEarningId = :earningId AND isDeleted = 0 ORDER BY paymentDateMillis DESC, id DESC")
    suspend fun getByEarningId(earningId: Long): List<CashEarningPaymentEntity>

    @Query("SELECT * FROM cash_earning_payments WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): CashEarningPaymentEntity?

    @Query("SELECT * FROM cash_earning_payments WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): CashEarningPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(payment: CashEarningPaymentEntity): Long

    @Update
    suspend fun update(payment: CashEarningPaymentEntity)

    @Query("DELETE FROM cash_earning_payments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE cash_earning_payments SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface SyncQueueDao {
    @Query("SELECT COUNT(*) FROM sync_queue WHERE userId = :userId")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("SELECT * FROM sync_queue WHERE userId = :userId ORDER BY updatedAt ASC")
    suspend fun getQueueForUser(userId: String): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE userId = :userId AND collectionName = :collection AND syncId = :syncId LIMIT 1")
    suspend fun findItem(userId: String, collection: String, syncId: String): SyncQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SyncQueueEntity): Long

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sync_queue WHERE userId = :userId AND collectionName = :collection AND syncId = :syncId")
    suspend fun deleteByKey(userId: String, collection: String, syncId: String)
}

@Dao
interface IncomeFolderDao {
    @Query("SELECT * FROM income_folders WHERE userId = :userId AND isArchived = 0 AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(userId: String): Flow<List<IncomeFolderEntity>>

    @Query("SELECT * FROM income_folders WHERE userId = :userId AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(userId: String): List<IncomeFolderEntity>

    @Query("SELECT * FROM income_folders ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllRawSync(): List<IncomeFolderEntity>

    @Query("SELECT * FROM income_folders WHERE id = :id")
    suspend fun getById(id: Long): IncomeFolderEntity?

    @Query("SELECT * FROM income_folders WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): IncomeFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: IncomeFolderEntity): Long

    @Update
    suspend fun update(folder: IncomeFolderEntity)

    @Delete
    suspend fun delete(folder: IncomeFolderEntity)

    @Query("SELECT COUNT(*) FROM earnings WHERE isDeleted = 0 AND folderId = :folderId")
    suspend fun countEarningsInFolder(folderId: Long): Int

    @Query("UPDATE income_folders SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface EarningDao {
    @Query("SELECT * FROM earnings WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<EarningEntity>>

    @Query("SELECT * FROM earnings WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<EarningEntity>

    @Query("SELECT * FROM earnings ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<EarningEntity>

    @Query("SELECT * FROM earnings WHERE id = :id")
    suspend fun getById(id: Long): EarningEntity?

    @Query("SELECT * FROM earnings WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): EarningEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(earning: EarningEntity): Long

    @Update
    suspend fun update(earning: EarningEntity)

    @Query("DELETE FROM earnings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE earnings SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface EarningPaymentDao {
    @Query("SELECT * FROM earning_payments WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<EarningPaymentEntity>>

    @Query("SELECT * FROM earning_payments WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<EarningPaymentEntity>

    @Query("SELECT * FROM earning_payments ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<EarningPaymentEntity>

    @Query("SELECT * FROM earning_payments WHERE earningId = :earningId AND isDeleted = 0 ORDER BY dateMillis DESC")
    suspend fun getByEarningId(earningId: Long): List<EarningPaymentEntity>

    @Query("SELECT * FROM earning_payments WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): EarningPaymentEntity?

    @Query("SELECT * FROM earning_payments WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): EarningPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(payment: EarningPaymentEntity): Long

    @Update
    suspend fun update(payment: EarningPaymentEntity)

    @Query("DELETE FROM earning_payments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE earning_payments SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface ExpenseCategoryDao {
    @Query("SELECT * FROM expense_categories WHERE userId = :userId AND isArchived = 0 AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(userId: String): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories WHERE userId = :userId AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(userId: String): List<ExpenseCategoryEntity>

    @Query("SELECT * FROM expense_categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllRawSync(): List<ExpenseCategoryEntity>

    @Query("SELECT * FROM expense_categories WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): ExpenseCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: ExpenseCategoryEntity): Long

    @Update
    suspend fun update(category: ExpenseCategoryEntity)

    @Delete
    suspend fun delete(category: ExpenseCategoryEntity)

    @Query("UPDATE expense_categories SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface LendingDao {
    @Query("SELECT * FROM lendings WHERE userId = :userId AND isDeleted = 0 ORDER BY lendingDateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<LendingEntity>>

    @Query("SELECT * FROM lendings WHERE userId = :userId AND isDeleted = 0 ORDER BY lendingDateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<LendingEntity>

    @Query("SELECT * FROM lendings ORDER BY lendingDateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<LendingEntity>

    @Query("SELECT * FROM lendings WHERE id = :id")
    suspend fun getById(id: Long): LendingEntity?

    @Query("SELECT * FROM lendings WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): LendingEntity?

    @Query("SELECT * FROM lendings WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): LendingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(lending: LendingEntity): Long

    @Update
    suspend fun update(lending: LendingEntity)

    @Query("DELETE FROM lendings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE lendings SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface LendingRepaymentDao {
    @Query("SELECT * FROM lending_repayments WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<LendingRepaymentEntity>>

    @Query("SELECT * FROM lending_repayments WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<LendingRepaymentEntity>

    @Query("SELECT * FROM lending_repayments ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<LendingRepaymentEntity>

    @Query("SELECT * FROM lending_repayments WHERE lendingId = :lendingId AND isDeleted = 0 ORDER BY dateMillis DESC")
    suspend fun getByLendingId(lendingId: Long): List<LendingRepaymentEntity>

    @Query("SELECT * FROM lending_repayments WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): LendingRepaymentEntity?

    @Query("SELECT * FROM lending_repayments WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): LendingRepaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(repayment: LendingRepaymentEntity): Long

    @Update
    suspend fun update(repayment: LendingRepaymentEntity)

    @Query("DELETE FROM lending_repayments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE lending_repayments SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface BorrowingDao {
    @Query("SELECT * FROM borrowings WHERE userId = :userId AND isDeleted = 0 ORDER BY borrowingDateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<BorrowingEntity>>

    @Query("SELECT * FROM borrowings WHERE userId = :userId AND isDeleted = 0 ORDER BY borrowingDateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<BorrowingEntity>

    @Query("SELECT * FROM borrowings ORDER BY borrowingDateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<BorrowingEntity>

    @Query("SELECT * FROM borrowings WHERE id = :id")
    suspend fun getById(id: Long): BorrowingEntity?

    @Query("SELECT * FROM borrowings WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): BorrowingEntity?

    @Query("SELECT * FROM borrowings WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): BorrowingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(borrowing: BorrowingEntity): Long

    @Update
    suspend fun update(borrowing: BorrowingEntity)

    @Query("DELETE FROM borrowings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE borrowings SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface BorrowingRepaymentDao {
    @Query("SELECT * FROM borrowing_repayments WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<BorrowingRepaymentEntity>>

    @Query("SELECT * FROM borrowing_repayments WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<BorrowingRepaymentEntity>

    @Query("SELECT * FROM borrowing_repayments ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<BorrowingRepaymentEntity>

    @Query("SELECT * FROM borrowing_repayments WHERE borrowingId = :borrowingId AND isDeleted = 0 ORDER BY dateMillis DESC")
    suspend fun getByBorrowingId(borrowingId: Long): List<BorrowingRepaymentEntity>

    @Query("SELECT * FROM borrowing_repayments WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): BorrowingRepaymentEntity?

    @Query("SELECT * FROM borrowing_repayments WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): BorrowingRepaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(repayment: BorrowingRepaymentEntity): Long

    @Update
    suspend fun update(repayment: BorrowingRepaymentEntity)

    @Query("DELETE FROM borrowing_repayments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE borrowing_repayments SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND isArchived = 0 AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(userId: String): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(userId: String): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllRawSync(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getById(id: Long): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(goal: SavingsGoalEntity): Long

    @Update
    suspend fun update(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE savings_goals SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface SavingsTransactionDao {
    @Query("SELECT * FROM savings_transactions WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeAll(userId: String): Flow<List<SavingsTransactionEntity>>

    @Query("SELECT * FROM savings_transactions WHERE userId = :userId AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(userId: String): List<SavingsTransactionEntity>

    @Query("SELECT * FROM savings_transactions ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllRawSync(): List<SavingsTransactionEntity>

    @Query("SELECT * FROM savings_transactions WHERE goalId = :goalId AND isDeleted = 0 ORDER BY dateMillis DESC")
    suspend fun getByGoalId(goalId: Long): List<SavingsTransactionEntity>

    @Query("SELECT * FROM savings_transactions WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): SavingsTransactionEntity?

    @Query("SELECT * FROM savings_transactions WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): SavingsTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tx: SavingsTransactionEntity): Long

    @Update
    suspend fun update(tx: SavingsTransactionEntity)

    @Query("DELETE FROM savings_transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE savings_transactions SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE userId = :userId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAll(userId: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND isDeleted = 0 ORDER BY createdAt DESC")
    suspend fun getAllSync(userId: String): List<BudgetEntity>

    @Query("SELECT * FROM budgets ORDER BY createdAt DESC")
    suspend fun getAllRawSync(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(userId: String, syncId: String): BudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: BudgetEntity): Long

    @Update
    suspend fun update(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE budgets SET userId = :newUserId, syncStatus = 'PENDING_UPLOAD', version = version + 1 WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE userId = :userId AND isDeleted = 0 ORDER BY dueDateMillis ASC")
    fun observeAll(userId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE userId = :userId AND isDeleted = 0 ORDER BY dueDateMillis ASC")
    suspend fun getAllSync(userId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY dueDateMillis ASC")
    suspend fun getAllRawSync(): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE reminders SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun migrateUser(oldUserId: String, newUserId: String)
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSync(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}
