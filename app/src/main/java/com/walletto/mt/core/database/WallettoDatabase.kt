package com.walletto.mt.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        WalletEntity::class,
        TransactionEntity::class,
        IncomeFolderEntity::class,
        EarningEntity::class,
        EarningPaymentEntity::class,
        ExpenseCategoryEntity::class,
        LendingEntity::class,
        LendingRepaymentEntity::class,
        BorrowingEntity::class,
        BorrowingRepaymentEntity::class,
        SavingsGoalEntity::class,
        SavingsTransactionEntity::class,
        BudgetEntity::class,
        ReminderEntity::class,
        AppSettingsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class WallettoDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun transactionDao(): TransactionDao
    abstract fun incomeFolderDao(): IncomeFolderDao
    abstract fun earningDao(): EarningDao
    abstract fun earningPaymentDao(): EarningPaymentDao
    abstract fun expenseCategoryDao(): ExpenseCategoryDao
    abstract fun lendingDao(): LendingDao
    abstract fun lendingRepaymentDao(): LendingRepaymentDao
    abstract fun borrowingDao(): BorrowingDao
    abstract fun borrowingRepaymentDao(): BorrowingRepaymentDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun savingsTransactionDao(): SavingsTransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun reminderDao(): ReminderDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        const val DB_NAME = "walletto_mt_finance.db"
        const val SCHEMA_VERSION = 1

        @Volatile
        private var INSTANCE: WallettoDatabase? = null

        fun getInstance(context: Context): WallettoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): WallettoDatabase {
            lateinit var db: WallettoDatabase
            db = Room.databaseBuilder(context, WallettoDatabase::class.java, DB_NAME)
                .addCallback(object : Callback() {
                    override fun onCreate(sqLiteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqLiteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialStructure(db)
                        }
                    }
                })
                .build()
            return db
        }

        /**
         * Seeds structural defaults ONLY (zero-balance starter wallets & standard categories/folders)
         * so the user can immediately start recording real transactions without any fake balances.
         */
        suspend fun seedInitialStructure(db: WallettoDatabase) {
            if (db.walletDao().getAllWalletsSync().isEmpty()) {
                val cashId = db.walletDao().insert(
                    WalletEntity(
                        name = "Cash",
                        initialBalancePaise = 0L,
                        iconKey = "cash",
                        colorHex = "#00B04F",
                        description = "Physical cash in hand",
                        sortOrder = 0
                    )
                )
                db.walletDao().insert(
                    WalletEntity(
                        name = "Bank Account",
                        initialBalancePaise = 0L,
                        iconKey = "bank",
                        colorHex = "#26A69A",
                        description = "Primary bank & UPI account",
                        sortOrder = 1
                    )
                )
                db.appSettingsDao().upsert(AppSettingsEntity(id = 1, defaultWalletId = cashId))
            }

            if (db.incomeFolderDao().getAllSync().isEmpty()) {
                val defaultIncomeFolders = listOf(
                    IncomeFolderEntity(name = "Salary", iconKey = "salary", colorHex = "#00B04F", description = "Regular salary & wages", sortOrder = 0),
                    IncomeFolderEntity(name = "Freelancing", iconKey = "freelance", colorHex = "#26A69A", description = "Client work & projects", sortOrder = 1),
                    IncomeFolderEntity(name = "Business", iconKey = "business", colorHex = "#42A5F5", description = "Business & shop revenue", sortOrder = 2),
                    IncomeFolderEntity(name = "Other Income", iconKey = "folder", colorHex = "#F5A623", description = "Miscellaneous earnings", sortOrder = 3)
                )
                defaultIncomeFolders.forEach { db.incomeFolderDao().insert(it) }
            }

            if (db.expenseCategoryDao().getAllSync().isEmpty()) {
                val defaultCategories = listOf(
                    ExpenseCategoryEntity(name = "Food", iconKey = "food", colorHex = "#EF5350", description = "Meals, groceries & dining", sortOrder = 0),
                    ExpenseCategoryEntity(name = "Education", iconKey = "teaching", colorHex = "#42A5F5", description = "Courses, books & tuition", sortOrder = 1),
                    ExpenseCategoryEntity(name = "Travel", iconKey = "travel", colorHex = "#26A69A", description = "Trips & tickets", sortOrder = 2),
                    ExpenseCategoryEntity(name = "Shopping", iconKey = "shopping", colorHex = "#EC407A", description = "Retail & essentials", sortOrder = 3),
                    ExpenseCategoryEntity(name = "Entertainment", iconKey = "movie", colorHex = "#AB47BC", description = "Movies, leisure & hobbies", sortOrder = 4),
                    ExpenseCategoryEntity(name = "Transport", iconKey = "transport", colorHex = "#FF7043", description = "Fuel, bus, metro & taxi", sortOrder = 5),
                    ExpenseCategoryEntity(name = "Internet", iconKey = "internet", colorHex = "#5C6BC0", description = "Mobile & broadband bills", sortOrder = 6),
                    ExpenseCategoryEntity(name = "Personal", iconKey = "personal", colorHex = "#F5A623", description = "Grooming & self-care", sortOrder = 7),
                    ExpenseCategoryEntity(name = "Health", iconKey = "health", colorHex = "#00B04F", description = "Medical & fitness", sortOrder = 8),
                    ExpenseCategoryEntity(name = "Other Expenses", iconKey = "folder", colorHex = "#78909C", description = "General expenses", sortOrder = 9)
                )
                defaultCategories.forEach { db.expenseCategoryDao().insert(it) }
            }
        }
    }
}
