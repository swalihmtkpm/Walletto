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
    @Query("SELECT * FROM wallets WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActiveWallets(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllWalletsSync(): List<WalletEntity>

    @Query("SELECT * FROM wallets WHERE id = :id")
    suspend fun getById(id: Long): WalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(wallet: WalletEntity): Long

    @Update
    suspend fun update(wallet: WalletEntity)

    @Delete
    suspend fun delete(wallet: WalletEntity)

    @Query("SELECT COUNT(*) FROM transactions WHERE walletId = :walletId OR targetWalletId = :walletId")
    suspend fun countTransactionsForWallet(walletId: Long): Int
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE transactions SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long)

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int
}

@Dao
interface IncomeFolderDao {
    @Query("SELECT * FROM income_folders WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<IncomeFolderEntity>>

    @Query("SELECT * FROM income_folders ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(): List<IncomeFolderEntity>

    @Query("SELECT * FROM income_folders WHERE id = :id")
    suspend fun getById(id: Long): IncomeFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: IncomeFolderEntity): Long

    @Update
    suspend fun update(folder: IncomeFolderEntity)

    @Delete
    suspend fun delete(folder: IncomeFolderEntity)

    @Query("SELECT COUNT(*) FROM earnings WHERE folderId = :folderId")
    suspend fun countEarningsInFolder(folderId: Long): Int
}

@Dao
interface EarningDao {
    @Query("SELECT * FROM earnings ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<EarningEntity>>

    @Query("SELECT * FROM earnings ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(): List<EarningEntity>

    @Query("SELECT * FROM earnings WHERE id = :id")
    suspend fun getById(id: Long): EarningEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(earning: EarningEntity): Long

    @Update
    suspend fun update(earning: EarningEntity)

    @Query("DELETE FROM earnings WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface EarningPaymentDao {
    @Query("SELECT * FROM earning_payments ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<EarningPaymentEntity>>

    @Query("SELECT * FROM earning_payments ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(): List<EarningPaymentEntity>

    @Query("SELECT * FROM earning_payments WHERE earningId = :earningId ORDER BY dateMillis DESC")
    suspend fun getByEarningId(earningId: Long): List<EarningPaymentEntity>

    @Query("SELECT * FROM earning_payments WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): EarningPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(payment: EarningPaymentEntity): Long

    @Update
    suspend fun update(payment: EarningPaymentEntity)

    @Query("DELETE FROM earning_payments WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ExpenseCategoryDao {
    @Query("SELECT * FROM expense_categories WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(): List<ExpenseCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: ExpenseCategoryEntity): Long

    @Update
    suspend fun update(category: ExpenseCategoryEntity)

    @Delete
    suspend fun delete(category: ExpenseCategoryEntity)
}

@Dao
interface LendingDao {
    @Query("SELECT * FROM lendings ORDER BY lendingDateMillis DESC, id DESC")
    fun observeAll(): Flow<List<LendingEntity>>

    @Query("SELECT * FROM lendings ORDER BY lendingDateMillis DESC, id DESC")
    suspend fun getAllSync(): List<LendingEntity>

    @Query("SELECT * FROM lendings WHERE id = :id")
    suspend fun getById(id: Long): LendingEntity?

    @Query("SELECT * FROM lendings WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): LendingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(lending: LendingEntity): Long

    @Update
    suspend fun update(lending: LendingEntity)

    @Query("DELETE FROM lendings WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface LendingRepaymentDao {
    @Query("SELECT * FROM lending_repayments ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<LendingRepaymentEntity>>

    @Query("SELECT * FROM lending_repayments ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(): List<LendingRepaymentEntity>

    @Query("SELECT * FROM lending_repayments WHERE lendingId = :lendingId ORDER BY dateMillis DESC")
    suspend fun getByLendingId(lendingId: Long): List<LendingRepaymentEntity>

    @Query("SELECT * FROM lending_repayments WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): LendingRepaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(repayment: LendingRepaymentEntity): Long

    @Query("DELETE FROM lending_repayments WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BorrowingDao {
    @Query("SELECT * FROM borrowings ORDER BY borrowingDateMillis DESC, id DESC")
    fun observeAll(): Flow<List<BorrowingEntity>>

    @Query("SELECT * FROM borrowings ORDER BY borrowingDateMillis DESC, id DESC")
    suspend fun getAllSync(): List<BorrowingEntity>

    @Query("SELECT * FROM borrowings WHERE id = :id")
    suspend fun getById(id: Long): BorrowingEntity?

    @Query("SELECT * FROM borrowings WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): BorrowingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(borrowing: BorrowingEntity): Long

    @Update
    suspend fun update(borrowing: BorrowingEntity)

    @Query("DELETE FROM borrowings WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BorrowingRepaymentDao {
    @Query("SELECT * FROM borrowing_repayments ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<BorrowingRepaymentEntity>>

    @Query("SELECT * FROM borrowing_repayments ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(): List<BorrowingRepaymentEntity>

    @Query("SELECT * FROM borrowing_repayments WHERE borrowingId = :borrowingId ORDER BY dateMillis DESC")
    suspend fun getByBorrowingId(borrowingId: Long): List<BorrowingRepaymentEntity>

    @Query("SELECT * FROM borrowing_repayments WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): BorrowingRepaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(repayment: BorrowingRepaymentEntity): Long

    @Query("DELETE FROM borrowing_repayments WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getById(id: Long): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(goal: SavingsGoalEntity): Long

    @Update
    suspend fun update(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavingsTransactionDao {
    @Query("SELECT * FROM savings_transactions ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<SavingsTransactionEntity>>

    @Query("SELECT * FROM savings_transactions ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllSync(): List<SavingsTransactionEntity>

    @Query("SELECT * FROM savings_transactions WHERE goalId = :goalId ORDER BY dateMillis DESC")
    suspend fun getByGoalId(goalId: Long): List<SavingsTransactionEntity>

    @Query("SELECT * FROM savings_transactions WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: Long): SavingsTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tx: SavingsTransactionEntity): Long

    @Update
    suspend fun update(tx: SavingsTransactionEntity)

    @Query("DELETE FROM savings_transactions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY createdAt DESC")
    suspend fun getAllSync(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: BudgetEntity): Long

    @Update
    suspend fun update(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY dueDateMillis ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY dueDateMillis ASC")
    suspend fun getAllSync(): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)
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
