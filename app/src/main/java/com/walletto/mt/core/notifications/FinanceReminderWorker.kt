package com.walletto.mt.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.walletto.mt.core.database.WallettoDatabase
import com.walletto.mt.core.security.SettingsDataStore
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.domain.calculator.FinancialCalculationEngine
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class FinanceReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = SettingsDataStore(applicationContext).preferencesFlow.first()
        val uid = prefs.activeUserId
        val db = WallettoDatabase.getInstance(applicationContext)
        val now = System.currentTimeMillis()
        val threeDaysMillis = TimeUnit.DAYS.toMillis(3)

        ensureChannel(applicationContext)

        if (prefs.notifyPendingEarnings || prefs.notifyOverduePayments) {
            val earnings = db.earningDao().getAllSync(uid)
            val payments = db.earningPaymentDao().getAllSync(uid)
            val dueFolderEarnings = earnings.map {
                FinancialCalculationEngine.calculateEarningWithPayments(it, payments, now)
            }.filter { it.pendingPaise > 0L && (it.isOverdue || ((it.earning.expectedPaymentDateMillis ?: Long.MAX_VALUE) - now in 0..threeDaysMillis)) }

            val cashEarnings = db.cashEarningDao().getAllSync(uid)
            val cashPayments = db.cashEarningPaymentDao().getAllSync(uid)
            val dueCashEarnings = cashEarnings.map {
                FinancialCalculationEngine.calculateCashEarningWithPayments(it, cashPayments, nowMillis = now)
            }.filter { it.pendingPaise > 0L && (it.isOverdue || ((it.earning.expectedPaymentDateMillis ?: Long.MAX_VALUE) - now in 0..threeDaysMillis)) }

            val totalCount = dueFolderEarnings.size + dueCashEarnings.size
            if (totalCount > 0) {
                val total = dueFolderEarnings.sumOf { it.pendingPaise } + dueCashEarnings.sumOf { it.pendingPaise }
                postNotification(
                    applicationContext,
                    id = 1001,
                    title = "Pending Earnings Attention",
                    body = "$totalCount pending earning(s) totaling ${CurrencyFormatter.formatPaise(total)} are due or overdue."
                )
            }
        }

        if (prefs.notifyDebtRepayments) {
            val lendings = db.lendingDao().getAllSync(uid)
            val lReps = db.lendingRepaymentDao().getAllSync(uid)
            val dueLendings = lendings.map {
                FinancialCalculationEngine.calculateLendingSummary(it, lReps, now)
            }.filter { !it.isSettled && (it.isOverdue || ((it.lending.expectedReturnDateMillis ?: Long.MAX_VALUE) - now in 0..threeDaysMillis)) }

            val borrowings = db.borrowingDao().getAllSync(uid)
            val bReps = db.borrowingRepaymentDao().getAllSync(uid)
            val dueBorrowings = borrowings.map {
                FinancialCalculationEngine.calculateBorrowingSummary(it, bReps, now)
            }.filter { !it.isSettled && (it.isOverdue || ((it.borrowing.expectedRepaymentDateMillis ?: Long.MAX_VALUE) - now in 0..threeDaysMillis)) }

            if (dueLendings.isNotEmpty() || dueBorrowings.isNotEmpty()) {
                postNotification(
                    applicationContext,
                    id = 1002,
                    title = "Debt & Lending Due Dates",
                    body = "${dueLendings.size} receivable(s) and ${dueBorrowings.size} debt repayment(s) need attention."
                )
            }
        }

        if (prefs.notifyBudgetWarnings) {
            val budgets = db.budgetDao().getAllSync(uid)
            val txns = db.transactionDao().getAllSync(uid)
            val cats = db.expenseCategoryDao().getAllSync(uid)
            val alerts = budgets
                .map { FinancialCalculationEngine.calculateBudgetSummary(it, txns, cats) }
                .filter { (it.highestTriggeredThreshold ?: 0) >= 50 }

            alerts.firstOrNull()?.let { alert ->
                postNotification(
                    applicationContext,
                    id = 1003,
                    title = "Budget Alert: ${alert.budget.name}",
                    body = "${String.format("%.0f", alert.usagePercent)}% used (${CurrencyFormatter.formatPaise(alert.spentPaise)} of ${CurrencyFormatter.formatPaise(alert.budget.amountPaise)})."
                )
            }
        }

        if (prefs.backupRemindersEnabled) {
            val fourteenDays = TimeUnit.DAYS.toMillis(14)
            if (prefs.lastBackupMillis > 0L && (now - prefs.lastBackupMillis) >= fourteenDays) {
                postNotification(
                    applicationContext,
                    id = 1004,
                    title = "Wallettoᵐᵗ Backup Reminder",
                    body = "It has been over 2 weeks since your last local JSON backup. Create a fresh backup in Profile."
                )
            }
        }

        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "walletto_finance_alerts"
        private const val WORK_NAME = "walletto_daily_finance_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<FinanceReminderWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_finance),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_finance_desc)
            }
            manager.createNotificationChannel(channel)
        }

        fun postNotification(context: Context, id: Int, title: String, body: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            ensureChannel(context)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
