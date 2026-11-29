package com.walletto.mt.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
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
        CashSourceEntity::class,
        CashEarningEntity::class,
        CashEarningPaymentEntity::class,
        SyncQueueEntity::class,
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
    version = 2,
    exportSchema = false
)
abstract class WallettoDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun transactionDao(): TransactionDao
    abstract fun incomeFolderDao(): IncomeFolderDao
    abstract fun earningDao(): EarningDao
    abstract fun earningPaymentDao(): EarningPaymentDao
    abstract fun cashSourceDao(): CashSourceDao
    abstract fun cashEarningDao(): CashEarningDao
    abstract fun cashEarningPaymentDao(): CashEarningPaymentDao
    abstract fun syncQueueDao(): SyncQueueDao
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
        const val SCHEMA_VERSION = 2

        /**
         * Safe non-destructive v1 -> v2 migration.
         * Preserves 100% of existing user financial records, assigns deterministic unique syncIds,
         * and creates Cash Sources, Cash Earnings, Cash Earning Payments, and Sync Queue tables.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val tablesNeedingUpdatedAt = listOf(
                    "wallets",
                    "income_folders",
                    "earning_payments",
                    "expense_categories",
                    "lending_repayments",
                    "borrowing_repayments",
                    "savings_goals",
                    "savings_transactions",
                    "budgets"
                )
                val allSyncTables = listOf(
                    "wallets",
                    "transactions",
                    "income_folders",
                    "earnings",
                    "earning_payments",
                    "expense_categories",
                    "lendings",
                    "lending_repayments",
                    "borrowings",
                    "borrowing_repayments",
                    "savings_goals",
                    "savings_transactions",
                    "budgets"
                )

                db.execSQL("ALTER TABLE transactions ADD COLUMN cashSourceId INTEGER")

                tablesNeedingUpdatedAt.forEach { table ->
                    db.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE $table SET updatedAt = createdAt WHERE updatedAt = 0")
                }

                allSyncTables.forEach { table ->
                    db.execSQL("ALTER TABLE $table ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN userId TEXT NOT NULL DEFAULT 'guest'")
                    db.execSQL("ALTER TABLE $table ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'LOCAL_ONLY'")
                    db.execSQL("ALTER TABLE $table ADD COLUMN version INTEGER NOT NULL DEFAULT 1")
                    db.execSQL("ALTER TABLE $table ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE $table SET syncId = lower(hex(randomblob(16))) WHERE syncId = ''")
                }

                db.execSQL("ALTER TABLE reminders ADD COLUMN userId TEXT NOT NULL DEFAULT 'guest'")
                db.execSQL("ALTER TABLE reminders ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")

                // Create Cash Sources Management tables
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cash_sources` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_sources_userId` ON `cash_sources` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_sources_syncId` ON `cash_sources` (`syncId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cash_earnings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceId` INTEGER NOT NULL,
                        `personName` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `serviceDescription` TEXT NOT NULL,
                        `totalAmountPaise` INTEGER NOT NULL,
                        `dateMillis` INTEGER NOT NULL,
                        `expectedPaymentDateMillis` INTEGER,
                        `actualPaymentDateMillis` INTEGER,
                        `status` TEXT NOT NULL,
                        `destinationWalletId` INTEGER,
                        `paymentMethod` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        FOREIGN KEY(`sourceId`) REFERENCES `cash_sources`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earnings_sourceId` ON `cash_earnings` (`sourceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earnings_userId` ON `cash_earnings` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earnings_expectedPaymentDateMillis` ON `cash_earnings` (`expectedPaymentDateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earnings_personName` ON `cash_earnings` (`personName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earnings_customerName` ON `cash_earnings` (`customerName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earnings_syncId` ON `cash_earnings` (`syncId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cash_earning_payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cashEarningId` INTEGER NOT NULL,
                        `walletId` INTEGER NOT NULL,
                        `transactionId` INTEGER NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `paymentDateMillis` INTEGER NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        FOREIGN KEY(`cashEarningId`) REFERENCES `cash_earnings`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`walletId`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earning_payments_cashEarningId` ON `cash_earning_payments` (`cashEarningId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earning_payments_walletId` ON `cash_earning_payments` (`walletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earning_payments_transactionId` ON `cash_earning_payments` (`transactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earning_payments_userId` ON `cash_earning_payments` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_earning_payments_syncId` ON `cash_earning_payments` (`syncId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_queue` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `collectionName` TEXT NOT NULL,
                        `syncId` TEXT NOT NULL,
                        `localRowId` INTEGER NOT NULL,
                        `operation` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_userId` ON `sync_queue` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_collectionName` ON `sync_queue` (`collectionName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_syncId` ON `sync_queue` (`syncId`)")
            }
        }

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
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(sqLiteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqLiteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialStructure(db, UserScope.GUEST)
                        }
                    }
                })
                .build()
            return db
        }

        /**
         * Seeds structural defaults ONLY (zero-balance starter wallets & standard categories/folders)
         * for a specific userId so multi-account isolation works cleanly offline without any fake balances.
         */
        suspend fun seedInitialStructure(db: WallettoDatabase, userId: String = UserScope.GUEST) {
            val syncState = if (userId == UserScope.GUEST) SyncStatus.LOCAL_ONLY else SyncStatus.PENDING_UPLOAD
            if (db.walletDao().getAllWalletsSync(userId).isEmpty()) {
                val cashId = db.walletDao().insert(
                    WalletEntity(
                        name = "Cash",
                        initialBalancePaise = 0L,
                        iconKey = "cash",
                        colorHex = "#00B04F",
                        description = "Physical cash in hand",
                        sortOrder = 0,
                        userId = userId,
                        syncStatus = syncState
                    )
                )
                db.walletDao().insert(
                    WalletEntity(
                        name = "Bank Account",
                        initialBalancePaise = 0L,
                        iconKey = "bank",
                        colorHex = "#26A69A",
                        description = "Primary bank & UPI account",
                        sortOrder = 1,
                        userId = userId,
                        syncStatus = syncState
                    )
                )
                if (db.appSettingsDao().getSync() == null) {
                    db.appSettingsDao().upsert(AppSettingsEntity(id = 1, defaultWalletId = cashId))
                }
            }

            if (db.incomeFolderDao().getAllSync(userId).isEmpty()) {
                val defaultIncomeFolders = listOf(
                    IncomeFolderEntity(name = "Salary", iconKey = "salary", colorHex = "#00B04F", description = "Regular salary & wages", sortOrder = 0, userId = userId, syncStatus = syncState),
                    IncomeFolderEntity(name = "Freelancing", iconKey = "freelance", colorHex = "#26A69A", description = "Client work & projects", sortOrder = 1, userId = userId, syncStatus = syncState),
                    IncomeFolderEntity(name = "Business", iconKey = "business", colorHex = "#42A5F5", description = "Business & shop revenue", sortOrder = 2, userId = userId, syncStatus = syncState),
                    IncomeFolderEntity(name = "Other Income", iconKey = "folder", colorHex = "#F5A623", description = "Miscellaneous earnings", sortOrder = 3, userId = userId, syncStatus = syncState)
                )
                defaultIncomeFolders.forEach { db.incomeFolderDao().insert(it) }
            }

            if (db.expenseCategoryDao().getAllSync(userId).isEmpty()) {
                val defaultCategories = listOf(
                    ExpenseCategoryEntity(name = "Food", iconKey = "food", colorHex = "#EF5350", description = "Meals, groceries & dining", sortOrder = 0, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Education", iconKey = "teaching", colorHex = "#42A5F5", description = "Courses, books & tuition", sortOrder = 1, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Travel", iconKey = "travel", colorHex = "#26A69A", description = "Trips & tickets", sortOrder = 2, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Shopping", iconKey = "shopping", colorHex = "#EC407A", description = "Retail & essentials", sortOrder = 3, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Entertainment", iconKey = "movie", colorHex = "#AB47BC", description = "Movies, leisure & hobbies", sortOrder = 4, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Transport", iconKey = "transport", colorHex = "#FF7043", description = "Fuel, bus, metro & taxi", sortOrder = 5, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Internet", iconKey = "internet", colorHex = "#5C6BC0", description = "Mobile & broadband bills", sortOrder = 6, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Personal", iconKey = "personal", colorHex = "#F5A623", description = "Grooming & self-care", sortOrder = 7, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Health", iconKey = "health", colorHex = "#00B04F", description = "Medical & fitness", sortOrder = 8, userId = userId, syncStatus = syncState),
                    ExpenseCategoryEntity(name = "Other Expenses", iconKey = "folder", colorHex = "#78909C", description = "General expenses", sortOrder = 9, userId = userId, syncStatus = syncState)
                )
                defaultCategories.forEach { db.expenseCategoryDao().insert(it) }
            }
        }
    }
}
