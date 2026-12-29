package com.example.myapplication.walletora.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
import com.example.myapplication.MainActivity
import com.example.myapplication.R
import com.example.myapplication.walletora.WalletoraApplication
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.model.BillOccurrenceStatus
import com.example.myapplication.walletora.domain.model.InstallmentScheduleStatus
import com.example.myapplication.walletora.domain.model.LoanDirection
import com.example.myapplication.walletora.domain.model.LoanStatus
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.ReminderModuleType
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

object WalletoraReminderScheduler {
    private const val UNIQUE_WORK_NAME = "walletora_local_reminder_sweep"
    const val CHANNEL_PAYMENTS = "walletora_payment_reminders"
    const val CHANNEL_BUDGETS = "walletora_budget_alerts"
    const val CHANNEL_GENERAL = "walletora_general_reminders"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(CHANNEL_PAYMENTS, "Upcoming Payments & Due Dates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Reminders for KOKO installments, recurring bills, and personal loans."
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(CHANNEL_BUDGETS, "Budget Threshold Alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Alerts when spending reaches configured budget percentages."
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(CHANNEL_GENERAL, "Daily Recording & Backup Nudges", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Optional daily expense logging and local encrypted backup reminders."
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    /**
     * Schedules persistent periodic reminder sweeps using WorkManager (no exact-alarm permission needed).
     * Note: Standard Android background scheduling prioritizes battery efficiency and does not
     * guarantee exact-to-the-minute delivery on every manufacturer ROM.
     */
    fun schedulePeriodicReminders(context: Context) {
        ensureChannels(context)
        val request = PeriodicWorkRequestBuilder<WalletoraReminderWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancelAllReminders(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        NotificationManagerCompat.from(context).cancelAll()
    }
}

class WalletoraReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? WalletoraApplication ?: return Result.success()
        val container = app.container
        // Strictly inspect ONLY the Personal Workspace so Practice Mode never triggers or
        // schedules real payment, loan, bill, or budget reminders.
        val personal = container.personalWorkspace
        WalletoraReminderScheduler.ensureChannels(applicationContext)

        // Sync recurring occurrences and overdue markers without ever auto-deducting money
        runCatching { personal.ledgerEngine.syncAllRecurringBillOccurrences() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val coreDao = personal.database.coreDao()
        val oblDao = personal.database.obligationAndPlanningDao()
        val ledgerDao = container.database.ledgerDao()
        val prefs = container.preferencesStore.getSnapshot()
        val reminderPrefs = coreDao.getAllReminderPreferences().associateBy { it.moduleType }
        val today = LocalDate.now()

        // 1. KOKO & Installment reminders
        reminderPrefs[ReminderModuleType.KOKO_INSTALLMENTS]?.takeIf { it.enabled }?.let { pref ->
            val leadDays = parseLeadDays(pref.leadDaysCsv)
            val plansById = oblDao.getAllInstallmentPlans().associateBy { it.id }
            oblDao.getAllInstallmentSchedules()
                .filter { it.status != InstallmentScheduleStatus.PAID }
                .forEach { sched ->
                    val dueDate = RecurrenceDateCalculator.millisToLocalDate(sched.dueDateMillis)
                    val daysUntil = ChronoUnit.DAYS.between(today, dueDate).toInt()
                    if (daysUntil < 0 || daysUntil in leadDays) {
                        val plan = plansById[sched.planId] ?: return@forEach
                        val remaining = (sched.expectedAmountMinor + sched.feeAmountMinor - sched.paidAmountMinor).coerceAtLeast(0L)
                        val title = if (daysUntil < 0) "Overdue ${plan.providerName} installment" else "${plan.providerName} installment due"
                        val body = buildPrivacyAwareBody(
                            publicSummary = "${plan.productName} (#${sched.installmentNumber}) is ${formatDueRelative(daysUntil)}.",
                            amountMinor = remaining,
                            currency = prefs.currency,
                            showAmounts = pref.showAmountsOnLockScreen && !prefs.hideBalances,
                        )
                        postNotification(
                            id = ("inst_${sched.id}_$today").hashCode(),
                            channelId = WalletoraReminderScheduler.CHANNEL_PAYMENTS,
                            title = title,
                            privateText = body.first,
                            publicText = body.second,
                        )
                    }
                }
        }

        // 2. Recurring bills reminders
        reminderPrefs[ReminderModuleType.RECURRING_BILLS]?.takeIf { it.enabled }?.let { pref ->
            val leadDays = parseLeadDays(pref.leadDaysCsv)
            val billsById = oblDao.getAllRecurringBills().filter { !it.isArchived && !it.isExpectedIncome }.associateBy { it.id }
            oblDao.getAllBillOccurrences()
                .filter { it.status == BillOccurrenceStatus.PENDING || it.status == BillOccurrenceStatus.OVERDUE || it.status == BillOccurrenceStatus.PARTIALLY_PAID }
                .forEach { occ ->
                    val bill = billsById[occ.billId] ?: return@forEach
                    val dueDate = RecurrenceDateCalculator.millisToLocalDate(occ.dueDateMillis)
                    val daysUntil = ChronoUnit.DAYS.between(today, dueDate).toInt()
                    if (daysUntil < 0 || daysUntil in leadDays) {
                        val remaining = (occ.expectedAmountMinor - occ.actualPaidAmountMinor).coerceAtLeast(0L)
                        val title = if (daysUntil < 0) "Overdue bill: ${bill.name}" else "Upcoming bill: ${bill.name}"
                        val body = buildPrivacyAwareBody(
                            publicSummary = "${bill.name} is ${formatDueRelative(daysUntil)}. Open Walletora to confirm payment.",
                            amountMinor = remaining,
                            currency = prefs.currency,
                            showAmounts = pref.showAmountsOnLockScreen && !prefs.hideBalances,
                        )
                        postNotification(
                            id = ("bill_${occ.id}_$today").hashCode(),
                            channelId = WalletoraReminderScheduler.CHANNEL_PAYMENTS,
                            title = title,
                            privateText = body.first,
                            publicText = body.second,
                        )
                    }
                }
        }

        // 3. Loan repayment reminders
        reminderPrefs[ReminderModuleType.LOANS]?.takeIf { it.enabled }?.let { pref ->
            val leadDays = parseLeadDays(pref.leadDaysCsv)
            val repayments = oblDao.getAllLoanRepayments().filter { !it.isReversed }.groupBy { it.loanId }
            oblDao.getAllLoans()
                .filter { it.reminderEnabled && it.status != LoanStatus.SETTLED && it.dueDateMillis != null }
                .forEach { loan ->
                    val dueDate = RecurrenceDateCalculator.millisToLocalDate(loan.dueDateMillis!!)
                    val daysUntil = ChronoUnit.DAYS.between(today, dueDate).toInt()
                    if (daysUntil < 0 || daysUntil in leadDays) {
                        val paid = repayments[loan.id].orEmpty().sumOf { it.principalPaidMinor }
                        val remaining = (loan.principalMinor - paid).coerceAtLeast(0L)
                        val directionText = if (loan.direction == LoanDirection.I_OWE) "Loan repayment to ${loan.counterpartyName}" else "Repayment due from ${loan.counterpartyName}"
                        val body = buildPrivacyAwareBody(
                            publicSummary = "$directionText is ${formatDueRelative(daysUntil)}.",
                            amountMinor = remaining,
                            currency = prefs.currency,
                            showAmounts = pref.showAmountsOnLockScreen && !prefs.hideBalances,
                        )
                        postNotification(
                            id = ("loan_${loan.id}_$today").hashCode(),
                            channelId = WalletoraReminderScheduler.CHANNEL_PAYMENTS,
                            title = if (daysUntil < 0) "Overdue personal loan" else "Loan reminder",
                            privateText = body.first,
                            publicText = body.second,
                        )
                    }
                }
        }

        // 4. Budget threshold reminders (deduplicated per period + highest crossed threshold)
        reminderPrefs[ReminderModuleType.BUDGET_THRESHOLDS]?.takeIf { it.enabled }?.let { pref ->
            val postedTxs = ledgerDao.getAllPostedTransactionsWithPostings()
            oblDao.getAllBudgets().filter { !it.isArchived && it.limitMinor > 0L }.forEach { budget ->
                val (range, periodKey) = DateRangeCalculator.resolveBudgetPeriod(budget.period, today, prefs.weekStartDayOfWeek)
                val spent = ReportingCalculator.computeBudgetSpentMinor(postedTxs, budget.categoryId, range)
                val pctUsed = ((spent * 100L) / budget.limitMinor).toInt()
                val thresholds = parseLeadDays(budget.alertThresholdsCsv).sorted()
                val highestCrossed = thresholds.lastOrNull { pctUsed >= it } ?: 0
                val alreadyNotified = if (budget.lastNotifiedPeriodKey == periodKey) budget.lastNotifiedThresholdPercent else 0
                if (highestCrossed > alreadyNotified) {
                    oblDao.updateBudget(
                        budget.copy(
                            lastNotifiedThresholdPercent = highestCrossed,
                            lastNotifiedPeriodKey = periodKey,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    val title = if (highestCrossed >= 100) "Budget reached: ${budget.name}" else "Budget alert ($highestCrossed%): ${budget.name}"
                    val publicSummary = "You have reached $pctUsed% of your ${budget.name} ${budget.period.displayName.lowercase()} budget."
                    postNotification(
                        id = ("budget_${budget.id}_${periodKey}_$highestCrossed").hashCode(),
                        channelId = WalletoraReminderScheduler.CHANNEL_BUDGETS,
                        title = title,
                        privateText = publicSummary,
                        publicText = "A Walletora budget threshold was reached.",
                    )
                }
            }
        }

        // 5. Manual backup reminder
        reminderPrefs[ReminderModuleType.BACKUP_REMINDER]?.takeIf { it.enabled }?.let { pref ->
            val intervalDays = parseLeadDays(pref.leadDaysCsv).firstOrNull()?.coerceAtLeast(1) ?: 14
            val lastBackup = prefs.lastBackupAtMillis
            val daysSinceBackup = if (lastBackup == null) intervalDays else {
                ((System.currentTimeMillis() - lastBackup) / 86_400_000L).toInt()
            }
            if (daysSinceBackup >= intervalDays) {
                postNotification(
                    id = ("backup_nudge_${today.year}_${today.dayOfYear / intervalDays}").hashCode(),
                    channelId = WalletoraReminderScheduler.CHANNEL_GENERAL,
                    title = "Back up your Walletora ledger",
                    privateText = "Save an encrypted local backup to protect your offline financial records.",
                    publicText = "Walletora local backup reminder.",
                )
            }
        }

        return Result.success()
    }

    private fun parseLeadDays(csv: String): List<Int> =
        csv.split(",").mapNotNull { it.trim().toIntOrNull() }

    private fun formatDueRelative(daysUntil: Int): String = when {
        daysUntil < 0 -> "overdue by ${-daysUntil} day${if (daysUntil == -1) "" else "s"}"
        daysUntil == 0 -> "due today"
        daysUntil == 1 -> "due tomorrow"
        else -> "due in $daysUntil days"
    }

    private fun buildPrivacyAwareBody(
        publicSummary: String,
        amountMinor: Long,
        currency: String,
        showAmounts: Boolean,
    ): Pair<String, String> {
        val detailed = if (showAmounts) {
            "$publicSummary (${Money.format(amountMinor, currency)})"
        } else {
            publicSummary
        }
        val lockScreenPublic = "You have an upcoming Walletora payment reminder."
        return detailed to lockScreenPublic
    }

    private fun postNotification(
        id: Int,
        channelId: String,
        title: String,
        privateText: String,
        publicText: String,
    ) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val publicNotification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_walletora_splash)
            .setContentTitle("Walletora")
            .setContentText(publicText)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_walletora_splash)
            .setContentTitle(title)
            .setContentText(privateText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(privateText))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(applicationContext).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently; fail gracefully without crashing
        }
    }
}

class WalletoraReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                WalletoraReminderScheduler.schedulePeriodicReminders(context.applicationContext)
            }
        }
    }
}
