package com.walletto.mt.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

fun newSyncId(): String = UUID.randomUUID().toString()

object UserScope {
    const val GUEST = "guest"
}

object SyncStatus {
    const val LOCAL_ONLY = "LOCAL_ONLY"
    const val PENDING_UPLOAD = "PENDING_UPLOAD"
    const val SYNCED = "SYNCED"
    const val SYNC_ERROR = "SYNC_ERROR"
}

object SyncOperation {
    const val UPSERT = "UPSERT"
    const val DELETE = "DELETE"
}

object TransactionType {
    const val INCOME_RECEIVED = "INCOME_RECEIVED"
    const val EXPENSE = "EXPENSE"
    const val WALLET_TRANSFER = "WALLET_TRANSFER"
    const val LENDING_GIVEN = "LENDING_GIVEN"
    const val LENDING_REPAYMENT = "LENDING_REPAYMENT"
    const val BORROWING_RECEIVED = "BORROWING_RECEIVED"
    const val BORROWING_REPAYMENT = "BORROWING_REPAYMENT"
    const val SAVINGS_CONTRIBUTION = "SAVINGS_CONTRIBUTION"
    const val SAVINGS_WITHDRAWAL = "SAVINGS_WITHDRAWAL"
}

object EarningStatus {
    const val RECEIVED = "RECEIVED"
    const val PENDING = "PENDING"
    const val PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED"
}

object CashEarningStatus {
    const val RECEIVED = "RECEIVED"
    const val PENDING = "PENDING"
    const val PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED"
    const val OVERDUE = "OVERDUE"
}

object SavingsTxType {
    const val CONTRIBUTION = "CONTRIBUTION"
    const val WITHDRAWAL = "WITHDRAWAL"
}

object BudgetPeriod {
    const val MONTHLY = "MONTHLY"
    const val WEEKLY = "WEEKLY"
    const val CUSTOM = "CUSTOM"
}

object PaymentMethod {
    const val CASH = "Cash"
    const val UPI = "UPI"
    const val BANK_TRANSFER = "Bank Transfer"
    const val CARD = "Card"
    const val OTHER = "Other"

    val all = listOf(CASH, UPI, BANK_TRANSFER, CARD, OTHER)
}

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val initialBalancePaise: Long = 0L,
    val iconKey: String = "wallet",
    val colorHex: String = "#00B04F",
    val description: String = "",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["targetWalletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("walletId"),
        Index("targetWalletId"),
        Index("categoryId"),
        Index("folderId"),
        Index("dateMillis"),
        Index("type")
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val amountPaise: Long,
    val dateMillis: Long,
    val walletId: Long,
    val targetWalletId: Long? = null,
    val categoryId: Long? = null,
    val folderId: Long? = null,
    val cashSourceId: Long? = null,
    val referenceId: Long? = null,
    val relatedPerson: String = "",
    val description: String = "",
    val notes: String = "",
    val paymentMethod: String = PaymentMethod.CASH,
    val attachmentUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(tableName = "income_folders")
data class IncomeFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String = "folder",
    val colorHex: String = "#00B04F",
    val description: String = "",
    val coverImageUri: String? = null,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "earnings",
    foreignKeys = [
        ForeignKey(
            entity = IncomeFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("folderId"), Index("dateMillis"), Index("expectedPaymentDateMillis"), Index("customerName")]
)
data class EarningEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val folderId: Long,
    val customerName: String,
    val serviceDescription: String,
    val totalAmountPaise: Long,
    val dateMillis: Long,
    val expectedPaymentDateMillis: Long? = null,
    val status: String = EarningStatus.PENDING,
    val paymentMethod: String = PaymentMethod.CASH,
    val notes: String = "",
    val attachmentUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "earning_payments",
    foreignKeys = [
        ForeignKey(
            entity = EarningEntity::class,
            parentColumns = ["id"],
            childColumns = ["earningId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("earningId"), Index("walletId"), Index("transactionId")]
)
data class EarningPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val earningId: Long,
    val walletId: Long,
    val transactionId: Long,
    val amountPaise: Long,
    val dateMillis: Long,
    val paymentMethod: String = PaymentMethod.CASH,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

// --- NEW DEDICATED CASH SOURCES MANAGEMENT ENTITIES ---

@Entity(
    tableName = "cash_sources",
    indices = [Index("userId"), Index("syncId")]
)
data class CashSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String = "teaching",
    val colorHex: String = "#00B04F",
    val description: String = "",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "cash_earnings",
    foreignKeys = [
        ForeignKey(
            entity = CashSourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("sourceId"),
        Index("userId"),
        Index("expectedPaymentDateMillis"),
        Index("personName"),
        Index("customerName"),
        Index("syncId")
    ]
)
data class CashEarningEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceId: Long,
    val personName: String,
    val customerName: String = "",
    val serviceDescription: String,
    val totalAmountPaise: Long,
    val dateMillis: Long = System.currentTimeMillis(),
    val expectedPaymentDateMillis: Long? = null,
    val actualPaymentDateMillis: Long? = null,
    val status: String = CashEarningStatus.PENDING,
    val destinationWalletId: Long? = null,
    val paymentMethod: String = PaymentMethod.CASH,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "cash_earning_payments",
    foreignKeys = [
        ForeignKey(
            entity = CashEarningEntity::class,
            parentColumns = ["id"],
            childColumns = ["cashEarningId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("cashEarningId"),
        Index("walletId"),
        Index("transactionId"),
        Index("userId"),
        Index("syncId")
    ]
)
data class CashEarningPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cashEarningId: Long,
    val walletId: Long,
    val transactionId: Long,
    val amountPaise: Long,
    val paymentDateMillis: Long,
    val paymentMethod: String = PaymentMethod.CASH,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "sync_queue",
    indices = [Index("userId"), Index("collectionName"), Index("syncId")]
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val collectionName: String,
    val syncId: String,
    val localRowId: Long,
    val operation: String = SyncOperation.UPSERT,
    val status: String = SyncStatus.PENDING_UPLOAD,
    val retryCount: Int = 0,
    val lastError: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "expense_categories")
data class ExpenseCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String = "shopping",
    val colorHex: String = "#EF5350",
    val description: String = "",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "lendings",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("walletId"), Index("personName"), Index("expectedReturnDateMillis")]
)
data class LendingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val personName: String,
    val amountPaise: Long,
    val walletId: Long,
    val transactionId: Long,
    val lendingDateMillis: Long,
    val expectedReturnDateMillis: Long? = null,
    val description: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "lending_repayments",
    foreignKeys = [
        ForeignKey(
            entity = LendingEntity::class,
            parentColumns = ["id"],
            childColumns = ["lendingId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("lendingId"), Index("walletId"), Index("transactionId")]
)
data class LendingRepaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val lendingId: Long,
    val walletId: Long,
    val transactionId: Long,
    val amountPaise: Long,
    val dateMillis: Long,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "borrowings",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("walletId"), Index("lenderName"), Index("expectedRepaymentDateMillis")]
)
data class BorrowingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val lenderName: String,
    val amountPaise: Long,
    val walletId: Long,
    val transactionId: Long,
    val borrowingDateMillis: Long,
    val expectedRepaymentDateMillis: Long? = null,
    val description: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "borrowing_repayments",
    foreignKeys = [
        ForeignKey(
            entity = BorrowingEntity::class,
            parentColumns = ["id"],
            childColumns = ["borrowingId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("borrowingId"), Index("walletId"), Index("transactionId")]
)
data class BorrowingRepaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val borrowingId: Long,
    val walletId: Long,
    val transactionId: Long,
    val amountPaise: Long,
    val dateMillis: Long,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val targetAmountPaise: Long,
    val initialAmountPaise: Long = 0L,
    val startDateMillis: Long = System.currentTimeMillis(),
    val targetDateMillis: Long? = null,
    val iconKey: String = "savings",
    val colorHex: String = "#00B04F",
    val description: String = "",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "savings_transactions",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("goalId"), Index("walletId"), Index("transactionId")]
)
data class SavingsTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val goalId: Long,
    val walletId: Long,
    val transactionId: Long,
    val type: String = SavingsTxType.CONTRIBUTION,
    val amountPaise: Long,
    val dateMillis: Long,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "budgets",
    indices = [Index("categoryId")]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val categoryId: Long? = null,
    val amountPaise: Long,
    val periodType: String = BudgetPeriod.MONTHLY,
    val startDateMillis: Long,
    val endDateMillis: Long,
    val alertThresholdsCsv: String = "50,75,90,100",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newSyncId(),
    val userId: String = UserScope.GUEST,
    val syncStatus: String = SyncStatus.LOCAL_ONLY,
    val version: Int = 1,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "reminders",
    indices = [Index("dueDateMillis"), Index("type")]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val message: String,
    val type: String,
    val referenceId: Long? = null,
    val dueDateMillis: Long,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val userId: String = UserScope.GUEST,
    val isDeleted: Boolean = false
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val profileName: String = "Personal Account",
    val currencyCode: String = "INR",
    val defaultWalletId: Long? = null,
    val darkTheme: Boolean = true,
    val hideBalances: Boolean = false,
    val languageCode: String = "en",
    val lastBackupMillis: Long = 0L
)
