package com.walletto.mt.data.export

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.walletto.mt.core.database.AppSettingsEntity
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
import com.walletto.mt.core.database.ReminderEntity
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.SavingsTransactionEntity
import com.walletto.mt.core.database.SyncStatus
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.UserScope
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.database.WallettoDatabase
import com.walletto.mt.core.database.newSyncId
import com.walletto.mt.core.security.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupPreview(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val walletCount: Int,
    val transactionCount: Int,
    val cashSourceCount: Int,
    val cashEarningCount: Int,
    val earningCount: Int,
    val lendingCount: Int,
    val borrowingCount: Int,
    val savingsGoalCount: Int,
    val budgetCount: Int,
    val checksumValid: Boolean,
    val duplicateTransactionCount: Int,
    val rawJson: String
)

class BackupRestoreManager(
    private val context: Context,
    private val db: WallettoDatabase
) {
    suspend fun exportBackupToUri(
        uri: Uri,
        userId: String = UserScope.GUEST,
        passphrase: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = buildBackupJson(userId)
            val finalPayload = if (!passphrase.isNullOrBlank()) {
                SecurityManager.encryptBackup(json, passphrase)
            } else {
                json
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(finalPayload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open destination file.")
            if (!passphrase.isNullOrBlank()) "Encrypted backup saved successfully."
            else "Backup exported successfully."
        }
    }

    suspend fun inspectBackupUri(
        uri: Uri,
        userId: String = UserScope.GUEST,
        passphrase: String? = null
    ): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to read selected backup file.")

            val jsonStr = if (SecurityManager.isEncryptedBackup(raw)) {
                if (passphrase.isNullOrBlank()) {
                    error("ENCRYPTED_PASSPHRASE_REQUIRED")
                }
                SecurityManager.decryptBackup(raw, passphrase)
                    ?: error("Incorrect passphrase or corrupted encrypted backup.")
            } else {
                raw
            }

            val root = JSONObject(jsonStr)
            val app = root.optString("app")
            if (app != "Walletto_mt") error("Invalid backup file: not a Wallettoᵐᵗ backup.")
            val version = root.optInt("schemaVersion", -1)
            if (version <= 0 || version > WallettoDatabase.SCHEMA_VERSION) {
                error("Incompatible backup schema version ($version).")
            }

            val dataObj = root.getJSONObject("data")
            val storedChecksum = root.optString("checksum", "")
            val computedChecksum = SecurityManager.sha256Hex(dataObj.toString())
            val checksumValid = storedChecksum.isEmpty() || storedChecksum == computedChecksum

            val txArr = dataObj.optJSONArray("transactions") ?: JSONArray()
            val existingTxSyncIds = db.transactionDao().getAllSync(userId).map { it.syncId }.toSet()
            val existingTxIds = db.transactionDao().getAllSync(userId).map { it.id }.toSet()
            var duplicates = 0
            for (i in 0 until txArr.length()) {
                val obj = txArr.getJSONObject(i)
                val id = obj.optLong("id", -1L)
                val syncId = obj.optString("syncId", "")
                if ((syncId.isNotBlank() && syncId in existingTxSyncIds) || id in existingTxIds) {
                    duplicates++
                }
            }

            BackupPreview(
                schemaVersion = version,
                exportedAtMillis = root.optLong("exportedAt", 0L),
                walletCount = (dataObj.optJSONArray("wallets") ?: JSONArray()).length(),
                transactionCount = txArr.length(),
                cashSourceCount = (dataObj.optJSONArray("cashSources") ?: JSONArray()).length(),
                cashEarningCount = (dataObj.optJSONArray("cashEarnings") ?: JSONArray()).length(),
                earningCount = (dataObj.optJSONArray("earnings") ?: JSONArray()).length(),
                lendingCount = (dataObj.optJSONArray("lendings") ?: JSONArray()).length(),
                borrowingCount = (dataObj.optJSONArray("borrowings") ?: JSONArray()).length(),
                savingsGoalCount = (dataObj.optJSONArray("savingsGoals") ?: JSONArray()).length(),
                budgetCount = (dataObj.optJSONArray("budgets") ?: JSONArray()).length(),
                checksumValid = checksumValid,
                duplicateTransactionCount = duplicates,
                rawJson = jsonStr
            )
        }
    }

    /**
     * Restores records into the active user's account WITHOUT clearing other accounts' local data.
     * Supports both v1 and v2 backup formats cleanly.
     */
    suspend fun restoreFromValidatedJson(
        rawJson: String,
        targetUserId: String = UserScope.GUEST
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(rawJson)
            val data = root.getJSONObject("data")
            val syncStatus = if (targetUserId == UserScope.GUEST) SyncStatus.LOCAL_ONLY else SyncStatus.PENDING_UPLOAD
            val now = System.currentTimeMillis()

            db.withTransaction {
                data.optJSONArray("wallets")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.walletDao().insert(
                            WalletEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                initialBalancePaise = o.getLong("initialBalancePaise"),
                                iconKey = o.optString("iconKey", "wallet"),
                                colorHex = o.optString("colorHex", "#00B04F"),
                                description = o.optString("description", ""),
                                sortOrder = o.optInt("sortOrder", 0),
                                isArchived = o.optBoolean("isArchived", false),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("cashSources")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.cashSourceDao().insert(
                            CashSourceEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                iconKey = o.optString("iconKey", "teaching"),
                                colorHex = o.optString("colorHex", "#00B04F"),
                                description = o.optString("description", ""),
                                sortOrder = o.optInt("sortOrder", 0),
                                isArchived = o.optBoolean("isArchived", false),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("incomeFolders")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.incomeFolderDao().insert(
                            IncomeFolderEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                iconKey = o.optString("iconKey", "folder"),
                                colorHex = o.optString("colorHex", "#00B04F"),
                                description = o.optString("description", ""),
                                coverImageUri = o.optString("coverImageUri").ifBlank { null },
                                sortOrder = o.optInt("sortOrder", 0),
                                isArchived = o.optBoolean("isArchived", false),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("expenseCategories")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.expenseCategoryDao().insert(
                            ExpenseCategoryEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                iconKey = o.optString("iconKey", "shopping"),
                                colorHex = o.optString("colorHex", "#EF5350"),
                                description = o.optString("description", ""),
                                sortOrder = o.optInt("sortOrder", 0),
                                isArchived = o.optBoolean("isArchived", false),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("transactions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.transactionDao().insert(
                            TransactionEntity(
                                id = o.getLong("id"),
                                type = o.getString("type"),
                                amountPaise = o.getLong("amountPaise"),
                                dateMillis = o.getLong("dateMillis"),
                                walletId = o.getLong("walletId"),
                                targetWalletId = if (o.isNull("targetWalletId")) null else o.getLong("targetWalletId"),
                                categoryId = if (o.isNull("categoryId")) null else o.getLong("categoryId"),
                                folderId = if (o.isNull("folderId")) null else o.getLong("folderId"),
                                cashSourceId = if (o.isNull("cashSourceId")) null else o.optLong("cashSourceId"),
                                referenceId = if (o.isNull("referenceId")) null else o.getLong("referenceId"),
                                relatedPerson = o.optString("relatedPerson", ""),
                                description = o.optString("description", ""),
                                notes = o.optString("notes", ""),
                                paymentMethod = o.optString("paymentMethod", "Cash"),
                                attachmentUri = o.optString("attachmentUri").ifBlank { null },
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("cashEarnings")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.cashEarningDao().insert(
                            CashEarningEntity(
                                id = o.getLong("id"),
                                sourceId = o.getLong("sourceId"),
                                personName = o.optString("personName", ""),
                                customerName = o.optString("customerName", ""),
                                serviceDescription = o.optString("serviceDescription", ""),
                                totalAmountPaise = o.getLong("totalAmountPaise"),
                                dateMillis = o.optLong("dateMillis", now),
                                expectedPaymentDateMillis = if (o.isNull("expectedPaymentDateMillis")) null else o.getLong("expectedPaymentDateMillis"),
                                actualPaymentDateMillis = if (o.isNull("actualPaymentDateMillis")) null else o.getLong("actualPaymentDateMillis"),
                                status = o.optString("status", "PENDING"),
                                destinationWalletId = if (o.isNull("destinationWalletId")) null else o.getLong("destinationWalletId"),
                                paymentMethod = o.optString("paymentMethod", "Cash"),
                                notes = o.optString("notes", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("cashEarningPayments")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.cashEarningPaymentDao().insert(
                            CashEarningPaymentEntity(
                                id = o.getLong("id"),
                                cashEarningId = o.getLong("cashEarningId"),
                                walletId = o.getLong("walletId"),
                                transactionId = o.getLong("transactionId"),
                                amountPaise = o.getLong("amountPaise"),
                                paymentDateMillis = o.getLong("paymentDateMillis"),
                                paymentMethod = o.optString("paymentMethod", "Cash"),
                                notes = o.optString("notes", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("earnings")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.earningDao().insert(
                            EarningEntity(
                                id = o.getLong("id"),
                                folderId = o.getLong("folderId"),
                                customerName = o.optString("customerName", ""),
                                serviceDescription = o.optString("serviceDescription", ""),
                                totalAmountPaise = o.getLong("totalAmountPaise"),
                                dateMillis = o.getLong("dateMillis"),
                                expectedPaymentDateMillis = if (o.isNull("expectedPaymentDateMillis")) null else o.getLong("expectedPaymentDateMillis"),
                                status = o.optString("status", "PENDING"),
                                paymentMethod = o.optString("paymentMethod", "Cash"),
                                notes = o.optString("notes", ""),
                                attachmentUri = o.optString("attachmentUri").ifBlank { null },
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("earningPayments")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.earningPaymentDao().insert(
                            EarningPaymentEntity(
                                id = o.getLong("id"),
                                earningId = o.getLong("earningId"),
                                walletId = o.getLong("walletId"),
                                transactionId = o.getLong("transactionId"),
                                amountPaise = o.getLong("amountPaise"),
                                dateMillis = o.getLong("dateMillis"),
                                paymentMethod = o.optString("paymentMethod", "Cash"),
                                notes = o.optString("notes", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("lendings")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.lendingDao().insert(
                            LendingEntity(
                                id = o.getLong("id"),
                                personName = o.getString("personName"),
                                amountPaise = o.getLong("amountPaise"),
                                walletId = o.getLong("walletId"),
                                transactionId = o.getLong("transactionId"),
                                lendingDateMillis = o.getLong("lendingDateMillis"),
                                expectedReturnDateMillis = if (o.isNull("expectedReturnDateMillis")) null else o.getLong("expectedReturnDateMillis"),
                                description = o.optString("description", ""),
                                notes = o.optString("notes", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("lendingRepayments")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.lendingRepaymentDao().insert(
                            LendingRepaymentEntity(
                                id = o.getLong("id"),
                                lendingId = o.getLong("lendingId"),
                                walletId = o.getLong("walletId"),
                                transactionId = o.getLong("transactionId"),
                                amountPaise = o.getLong("amountPaise"),
                                dateMillis = o.getLong("dateMillis"),
                                notes = o.optString("notes", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("borrowings")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.borrowingDao().insert(
                            BorrowingEntity(
                                id = o.getLong("id"),
                                lenderName = o.getString("lenderName"),
                                amountPaise = o.getLong("amountPaise"),
                                walletId = o.getLong("walletId"),
                                transactionId = o.getLong("transactionId"),
                                borrowingDateMillis = o.getLong("borrowingDateMillis"),
                                expectedRepaymentDateMillis = if (o.isNull("expectedRepaymentDateMillis")) null else o.getLong("expectedRepaymentDateMillis"),
                                description = o.optString("description", ""),
                                notes = o.optString("notes", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("borrowingRepayments")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.borrowingRepaymentDao().insert(
                            BorrowingRepaymentEntity(
                                id = o.getLong("id"),
                                borrowingId = o.getLong("borrowingId"),
                                walletId = o.getLong("walletId"),
                                transactionId = o.getLong("transactionId"),
                                amountPaise = o.getLong("amountPaise"),
                                dateMillis = o.getLong("dateMillis"),
                                notes = o.optString("notes", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("savingsGoals")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.savingsGoalDao().insert(
                            SavingsGoalEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                targetAmountPaise = o.getLong("targetAmountPaise"),
                                initialAmountPaise = o.optLong("initialAmountPaise", 0L),
                                startDateMillis = o.optLong("startDateMillis", now),
                                targetDateMillis = if (o.isNull("targetDateMillis")) null else o.getLong("targetDateMillis"),
                                iconKey = o.optString("iconKey", "savings"),
                                colorHex = o.optString("colorHex", "#00B04F"),
                                description = o.optString("description", ""),
                                sortOrder = o.optInt("sortOrder", 0),
                                isArchived = o.optBoolean("isArchived", false),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("savingsTransactions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.savingsTransactionDao().insert(
                            SavingsTransactionEntity(
                                id = o.getLong("id"),
                                goalId = o.getLong("goalId"),
                                walletId = o.getLong("walletId"),
                                transactionId = o.getLong("transactionId"),
                                type = o.optString("type", "CONTRIBUTION"),
                                amountPaise = o.getLong("amountPaise"),
                                dateMillis = o.getLong("dateMillis"),
                                description = o.optString("description", ""),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("budgets")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.budgetDao().insert(
                            BudgetEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                categoryId = if (o.isNull("categoryId")) null else o.getLong("categoryId"),
                                amountPaise = o.getLong("amountPaise"),
                                periodType = o.optString("periodType", "MONTHLY"),
                                startDateMillis = o.getLong("startDateMillis"),
                                endDateMillis = o.getLong("endDateMillis"),
                                alertThresholdsCsv = o.optString("alertThresholdsCsv", "50,75,90,100"),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                                syncId = o.optString("syncId").ifBlank { newSyncId() },
                                userId = targetUserId,
                                syncStatus = syncStatus,
                                version = o.optInt("version", 1),
                                isDeleted = o.optBoolean("isDeleted", false)
                            )
                        )
                    }
                }

                data.optJSONArray("reminders")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.reminderDao().insert(
                            ReminderEntity(
                                id = o.getLong("id"),
                                title = o.getString("title"),
                                message = o.optString("message", ""),
                                type = o.optString("type", "GENERAL"),
                                referenceId = if (o.isNull("referenceId")) null else o.getLong("referenceId"),
                                dueDateMillis = o.getLong("dueDateMillis"),
                                isCompleted = o.optBoolean("isCompleted", false),
                                createdAt = o.optLong("createdAt", now),
                                userId = targetUserId
                            )
                        )
                    }
                }

                data.optJSONObject("appSettings")?.let { o ->
                    db.appSettingsDao().upsert(
                        AppSettingsEntity(
                            id = 1,
                            profileName = o.optString("profileName", "Personal Account"),
                            currencyCode = o.optString("currencyCode", "INR"),
                            defaultWalletId = if (o.isNull("defaultWalletId")) null else o.getLong("defaultWalletId"),
                            darkTheme = o.optBoolean("darkTheme", true),
                            hideBalances = o.optBoolean("hideBalances", false),
                            languageCode = o.optString("languageCode", "en"),
                            lastBackupMillis = o.optLong("lastBackupMillis", 0L)
                        )
                    )
                }
                Unit
            }
        }
    }

    suspend fun buildBackupJson(userId: String = UserScope.GUEST): String {
        val data = JSONObject()

        data.put("wallets", JSONArray().apply {
            db.walletDao().getAllWalletsSync(userId).forEach { w ->
                put(JSONObject().apply {
                    put("id", w.id); put("syncId", w.syncId); put("name", w.name)
                    put("initialBalancePaise", w.initialBalancePaise)
                    put("iconKey", w.iconKey); put("colorHex", w.colorHex); put("description", w.description)
                    put("sortOrder", w.sortOrder); put("isArchived", w.isArchived)
                    put("createdAt", w.createdAt); put("updatedAt", w.updatedAt); put("version", w.version)
                })
            }
        })

        data.put("cashSources", JSONArray().apply {
            db.cashSourceDao().getAllSync(userId).forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("syncId", s.syncId); put("name", s.name)
                    put("iconKey", s.iconKey); put("colorHex", s.colorHex); put("description", s.description)
                    put("sortOrder", s.sortOrder); put("isArchived", s.isArchived)
                    put("createdAt", s.createdAt); put("updatedAt", s.updatedAt); put("version", s.version)
                })
            }
        })

        data.put("cashEarnings", JSONArray().apply {
            db.cashEarningDao().getAllSync(userId).forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id); put("syncId", e.syncId); put("sourceId", e.sourceId)
                    put("personName", e.personName); put("customerName", e.customerName)
                    put("serviceDescription", e.serviceDescription); put("totalAmountPaise", e.totalAmountPaise)
                    put("dateMillis", e.dateMillis)
                    put("expectedPaymentDateMillis", e.expectedPaymentDateMillis ?: JSONObject.NULL)
                    put("actualPaymentDateMillis", e.actualPaymentDateMillis ?: JSONObject.NULL)
                    put("status", e.status)
                    put("destinationWalletId", e.destinationWalletId ?: JSONObject.NULL)
                    put("paymentMethod", e.paymentMethod); put("notes", e.notes)
                    put("createdAt", e.createdAt); put("updatedAt", e.updatedAt); put("version", e.version)
                })
            }
        })

        data.put("cashEarningPayments", JSONArray().apply {
            db.cashEarningPaymentDao().getAllSync(userId).forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("syncId", p.syncId); put("cashEarningId", p.cashEarningId)
                    put("walletId", p.walletId); put("transactionId", p.transactionId)
                    put("amountPaise", p.amountPaise); put("paymentDateMillis", p.paymentDateMillis)
                    put("paymentMethod", p.paymentMethod); put("notes", p.notes)
                    put("createdAt", p.createdAt); put("updatedAt", p.updatedAt); put("version", p.version)
                })
            }
        })

        data.put("incomeFolders", JSONArray().apply {
            db.incomeFolderDao().getAllSync(userId).forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id); put("syncId", f.syncId); put("name", f.name); put("iconKey", f.iconKey)
                    put("colorHex", f.colorHex); put("description", f.description)
                    put("coverImageUri", f.coverImageUri ?: JSONObject.NULL)
                    put("sortOrder", f.sortOrder); put("isArchived", f.isArchived)
                    put("createdAt", f.createdAt); put("updatedAt", f.updatedAt); put("version", f.version)
                })
            }
        })

        data.put("expenseCategories", JSONArray().apply {
            db.expenseCategoryDao().getAllSync(userId).forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("syncId", c.syncId); put("name", c.name); put("iconKey", c.iconKey)
                    put("colorHex", c.colorHex); put("description", c.description); put("sortOrder", c.sortOrder)
                    put("isArchived", c.isArchived); put("createdAt", c.createdAt); put("updatedAt", c.updatedAt)
                    put("version", c.version)
                })
            }
        })

        data.put("transactions", JSONArray().apply {
            db.transactionDao().getAllSync(userId).forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("syncId", t.syncId); put("type", t.type); put("amountPaise", t.amountPaise)
                    put("dateMillis", t.dateMillis); put("walletId", t.walletId)
                    put("targetWalletId", t.targetWalletId ?: JSONObject.NULL)
                    put("categoryId", t.categoryId ?: JSONObject.NULL)
                    put("folderId", t.folderId ?: JSONObject.NULL)
                    put("cashSourceId", t.cashSourceId ?: JSONObject.NULL)
                    put("referenceId", t.referenceId ?: JSONObject.NULL)
                    put("relatedPerson", t.relatedPerson); put("description", t.description)
                    put("notes", t.notes); put("paymentMethod", t.paymentMethod)
                    put("attachmentUri", t.attachmentUri ?: JSONObject.NULL)
                    put("createdAt", t.createdAt); put("updatedAt", t.updatedAt); put("version", t.version)
                })
            }
        })

        data.put("earnings", JSONArray().apply {
            db.earningDao().getAllSync(userId).forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id); put("syncId", e.syncId); put("folderId", e.folderId); put("customerName", e.customerName)
                    put("serviceDescription", e.serviceDescription); put("totalAmountPaise", e.totalAmountPaise)
                    put("dateMillis", e.dateMillis)
                    put("expectedPaymentDateMillis", e.expectedPaymentDateMillis ?: JSONObject.NULL)
                    put("status", e.status); put("paymentMethod", e.paymentMethod); put("notes", e.notes)
                    put("attachmentUri", e.attachmentUri ?: JSONObject.NULL)
                    put("createdAt", e.createdAt); put("updatedAt", e.updatedAt); put("version", e.version)
                })
            }
        })

        data.put("earningPayments", JSONArray().apply {
            db.earningPaymentDao().getAllSync(userId).forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("syncId", p.syncId); put("earningId", p.earningId); put("walletId", p.walletId)
                    put("transactionId", p.transactionId); put("amountPaise", p.amountPaise)
                    put("dateMillis", p.dateMillis); put("paymentMethod", p.paymentMethod)
                    put("notes", p.notes); put("createdAt", p.createdAt); put("updatedAt", p.updatedAt); put("version", p.version)
                })
            }
        })

        data.put("lendings", JSONArray().apply {
            db.lendingDao().getAllSync(userId).forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id); put("syncId", l.syncId); put("personName", l.personName); put("amountPaise", l.amountPaise)
                    put("walletId", l.walletId); put("transactionId", l.transactionId)
                    put("lendingDateMillis", l.lendingDateMillis)
                    put("expectedReturnDateMillis", l.expectedReturnDateMillis ?: JSONObject.NULL)
                    put("description", l.description); put("notes", l.notes)
                    put("createdAt", l.createdAt); put("updatedAt", l.updatedAt); put("version", l.version)
                })
            }
        })

        data.put("lendingRepayments", JSONArray().apply {
            db.lendingRepaymentDao().getAllSync(userId).forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("syncId", r.syncId); put("lendingId", r.lendingId); put("walletId", r.walletId)
                    put("transactionId", r.transactionId); put("amountPaise", r.amountPaise)
                    put("dateMillis", r.dateMillis); put("notes", r.notes)
                    put("createdAt", r.createdAt); put("updatedAt", r.updatedAt); put("version", r.version)
                })
            }
        })

        data.put("borrowings", JSONArray().apply {
            db.borrowingDao().getAllSync(userId).forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id); put("syncId", b.syncId); put("lenderName", b.lenderName); put("amountPaise", b.amountPaise)
                    put("walletId", b.walletId); put("transactionId", b.transactionId)
                    put("borrowingDateMillis", b.borrowingDateMillis)
                    put("expectedRepaymentDateMillis", b.expectedRepaymentDateMillis ?: JSONObject.NULL)
                    put("description", b.description); put("notes", b.notes)
                    put("createdAt", b.createdAt); put("updatedAt", b.updatedAt); put("version", b.version)
                })
            }
        })

        data.put("borrowingRepayments", JSONArray().apply {
            db.borrowingRepaymentDao().getAllSync(userId).forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("syncId", r.syncId); put("borrowingId", r.borrowingId); put("walletId", r.walletId)
                    put("transactionId", r.transactionId); put("amountPaise", r.amountPaise)
                    put("dateMillis", r.dateMillis); put("notes", r.notes)
                    put("createdAt", r.createdAt); put("updatedAt", r.updatedAt); put("version", r.version)
                })
            }
        })

        data.put("savingsGoals", JSONArray().apply {
            db.savingsGoalDao().getAllSync(userId).forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("syncId", s.syncId); put("name", s.name); put("targetAmountPaise", s.targetAmountPaise)
                    put("initialAmountPaise", s.initialAmountPaise); put("startDateMillis", s.startDateMillis)
                    put("targetDateMillis", s.targetDateMillis ?: JSONObject.NULL)
                    put("iconKey", s.iconKey); put("colorHex", s.colorHex); put("description", s.description)
                    put("sortOrder", s.sortOrder); put("isArchived", s.isArchived)
                    put("createdAt", s.createdAt); put("updatedAt", s.updatedAt); put("version", s.version)
                })
            }
        })

        data.put("savingsTransactions", JSONArray().apply {
            db.savingsTransactionDao().getAllSync(userId).forEach { st ->
                put(JSONObject().apply {
                    put("id", st.id); put("syncId", st.syncId); put("goalId", st.goalId); put("walletId", st.walletId)
                    put("transactionId", st.transactionId); put("type", st.type)
                    put("amountPaise", st.amountPaise); put("dateMillis", st.dateMillis)
                    put("description", st.description); put("createdAt", st.createdAt); put("updatedAt", st.updatedAt)
                    put("version", st.version)
                })
            }
        })

        data.put("budgets", JSONArray().apply {
            db.budgetDao().getAllSync(userId).forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id); put("syncId", b.syncId); put("name", b.name)
                    put("categoryId", b.categoryId ?: JSONObject.NULL)
                    put("amountPaise", b.amountPaise); put("periodType", b.periodType)
                    put("startDateMillis", b.startDateMillis); put("endDateMillis", b.endDateMillis)
                    put("alertThresholdsCsv", b.alertThresholdsCsv)
                    put("createdAt", b.createdAt); put("updatedAt", b.updatedAt); put("version", b.version)
                })
            }
        })

        data.put("reminders", JSONArray().apply {
            db.reminderDao().getAllSync(userId).forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("title", r.title); put("message", r.message); put("type", r.type)
                    put("referenceId", r.referenceId ?: JSONObject.NULL)
                    put("dueDateMillis", r.dueDateMillis); put("isCompleted", r.isCompleted)
                    put("createdAt", r.createdAt)
                })
            }
        })

        db.appSettingsDao().getSync()?.let { s ->
            data.put("appSettings", JSONObject().apply {
                put("profileName", s.profileName); put("currencyCode", s.currencyCode)
                put("defaultWalletId", s.defaultWalletId ?: JSONObject.NULL)
                put("darkTheme", s.darkTheme); put("hideBalances", s.hideBalances)
                put("languageCode", s.languageCode); put("lastBackupMillis", s.lastBackupMillis)
            })
        }

        val root = JSONObject().apply {
            put("app", "Walletto_mt")
            put("schemaVersion", WallettoDatabase.SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("checksum", SecurityManager.sha256Hex(data.toString()))
            put("data", data)
        }
        return root.toString(2)
    }
}
