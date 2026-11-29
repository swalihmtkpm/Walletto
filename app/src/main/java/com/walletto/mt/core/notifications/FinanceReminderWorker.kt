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
        val db = WallettoDatabase.getInstance(applicationContext)
        val now = System.currentTimeMillis()
        val threeDaysMillis = TimeUnit.DAYS.toMillis(3)

        ensureChannel(applicationContext)

        if (prefs.notifyPendingEarnings || prefs.notifyOverduePayments) {
            val earnings = db.earningDao().getAllSync()
            val payments = db.earningPaymentDao().getAllSync()
            val overdue = earnings.map {
                FinancialCalculationEngine.calculateEarningWithPayments(it, payments, now)
            }.filter { it.pendingPaise > 0L && (it.isOverdue || ((it.earning.expectedPaymentDateMillis ?: Long.MAX_VALUE) - now in 0..threeDaysMillis)) }

            if (overdue.isNotEmpty()) {
                val total = overdue.sumOf { it.pendingPaise }
                postNotification(
                    applicationContext,
                    id = 1001,
                    title = "Pending Earnings Attention",
                    body = "${overdue.size} pending earning(s) totaling ${CurrencyFormatter.formatPaise(total)} are due or overdue."
                )
            }
        }

        if (prefs.notifyDebtRepayments) {
            val lendings = db.lendingDao().getAllSync()
            val lReps = db.lendingRepaymentDao().getAllSync()
            val dueLendings = lendings.map {
                FinancialCalculationEngine.calculateLendingSummary(it, lReps, now)
            }.filter { !it.isSettled && (it.isOverdue || ((it.lending.expectedReturnDateMillis ?: Long.MAX_VALUE) - now in 0..threeDaysMillis)) }

            val borrowings = db.borrowingDao().getAllSync()
            val bReps = db.borrowingRepaymentDao().getAllSync()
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
            val budgets = db.budgetDao().getAllSync()
            val txns = db.transactionDao().getAllSync()
            val cats = db.expenseCategoryDao().getAllSync()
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
