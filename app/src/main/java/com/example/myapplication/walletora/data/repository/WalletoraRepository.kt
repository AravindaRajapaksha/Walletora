package com.example.myapplication.walletora.data.repository

import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.dao.TransactionWithPostings
import com.example.myapplication.walletora.data.local.entity.*
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.FinancialSummaryMetrics
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.calculator.SafeToSpendBreakdown
import com.example.myapplication.walletora.domain.calculator.SafeToSpendCalculator
import com.example.myapplication.walletora.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.util.UUID

data class AccountWithBalance(
    val account: AccountEntity,
    val rawLedgerBalanceMinor: Long,
    val linkedCards: List<CardEntity>,
) {
    /** For liquid assets, available balance = rawLedgerBalanceMinor. For credit cards, current debt = -rawLedgerBalanceMinor. */
    val displayBalanceMinor: Long
        get() = if (account.accountType == AccountType.CREDIT_CARD) {
            (-rawLedgerBalanceMinor).coerceAtLeast(0L)
        } else {
            rawLedgerBalanceMinor
        }

    val availableCreditMinor: Long?
        get() = if (account.accountType == AccountType.CREDIT_CARD && account.creditLimitMinor != null) {
            (account.creditLimitMinor - displayBalanceMinor).coerceAtLeast(0L)
        } else {
            null
        }
}

data class LoanWithProgress(
    val loan: LoanEntity,
    val repayments: List<LoanRepaymentEntity>,
    val principalPaidMinor: Long,
    val interestPaidMinor: Long,
    val feePaidMinor: Long,
) {
    val outstandingPrincipalMinor: Long
        get() = (loan.principalMinor - principalPaidMinor).coerceAtLeast(0L)

    val progressFraction: Float
        get() = if (loan.principalMinor <= 0L) 1f else (principalPaidMinor.toFloat() / loan.principalMinor.toFloat()).coerceIn(0f, 1f)
}

data class InstallmentPlanWithDetails(
    val plan: InstallmentPlanEntity,
    val schedules: List<InstallmentScheduleEntity>,
    val payments: List<InstallmentPaymentEntity>,
) {
    val paidPrincipalMinor: Long
        get() = schedules.sumOf { it.paidAmountMinor }

    val totalPaidIncludingDownPaymentMinor: Long
        get() = plan.downPaymentMinor + paidPrincipalMinor

    val remainingMinor: Long
        get() = (plan.financedPrincipalMinor - paidPrincipalMinor).coerceAtLeast(0L)

    val nextUnpaidSchedule: InstallmentScheduleEntity?
        get() = schedules.firstOrNull { it.status != InstallmentScheduleStatus.PAID }

    val paidInstallmentsCount: Int
        get() = schedules.count { it.status == InstallmentScheduleStatus.PAID }

    /**
     * Full number of installments in the plan (e.g., 3 for KOKO 3-month or 6 for KOKO 6-month),
     * including any 1st-day or pre-Walletora paid installments whose numbers precede [schedules].
     */
    val totalInstallmentCount: Int
        get() = maxOf(schedules.maxOfOrNull { it.installmentNumber } ?: 0, schedules.size)

    /**
     * Number of initial installments already settled on purchase day or before starting Walletora.
     */
    val prePaidInstallmentsCount: Int
        get() = (totalInstallmentCount - schedules.size).coerceAtLeast(0)

    val totalPaidInstallmentsCount: Int
        get() = prePaidInstallmentsCount + paidInstallmentsCount

    val progressFraction: Float
        get() = if (plan.totalPurchaseAmountMinor > 0L) {
            (totalPaidIncludingDownPaymentMinor.toFloat() / plan.totalPurchaseAmountMinor.toFloat()).coerceIn(0f, 1f)
        } else if (plan.financedPrincipalMinor <= 0L) {
            1f
        } else {
            (paidPrincipalMinor.toFloat() / plan.financedPrincipalMinor.toFloat()).coerceIn(0f, 1f)
        }
}

data class RecurringBillWithOccurrences(
    val bill: RecurringBillEntity,
    val occurrences: List<BillOccurrenceEntity>,
) {
    val nextActionableOccurrence: BillOccurrenceEntity?
        get() = occurrences
            .filter { it.status != BillOccurrenceStatus.PAID && it.status != BillOccurrenceStatus.SKIPPED }
            .minByOrNull { it.dueDateMillis }
}

data class BudgetWithProgress(
    val budget: BudgetEntity,
    val category: CategoryEntity?,
    val spentMinor: Long,
) {
    val remainingMinor: Long get() = (budget.limitMinor - spentMinor).coerceAtLeast(0L)
    val overBudgetMinor: Long get() = (spentMinor - budget.limitMinor).coerceAtLeast(0L)
    val percentUsed: Int get() = if (budget.limitMinor <= 0L) 0 else ((spentMinor * 100L) / budget.limitMinor).toInt()
    val progressFraction: Float get() = if (budget.limitMinor <= 0L) 0f else (spentMinor.toFloat() / budget.limitMinor.toFloat()).coerceIn(0f, 1f)
}

data class SavingsGoalWithProgress(
    val goal: SavingsGoalEntity,
    val allocations: List<SavingsAllocationEntity>,
    val linkedAccountName: String?,
) {
    val currentReservedMinor: Long get() = allocations.sumOf { it.amountMinor }.coerceAtLeast(0L)
    val remainingMinor: Long get() = (goal.targetAmountMinor - currentReservedMinor).coerceAtLeast(0L)
    val progressFraction: Float get() = if (goal.targetAmountMinor <= 0L) 1f else (currentReservedMinor.toFloat() / goal.targetAmountMinor.toFloat()).coerceIn(0f, 1f)
    val percentComplete: Int get() = (progressFraction * 100f).toInt()
}

enum class UpcomingPaymentKind(val label: String) {
    INSTALLMENT("Installment"),
    RECURRING_BILL("Recurring Bill"),
    LOAN("Personal Loan"),
}

data class UpcomingPaymentItem(
    val id: String,
    val sourceId: String,
    val kind: UpcomingPaymentKind,
    val title: String,
    val subtitle: String,
    val dueDateMillis: Long,
    val amountMinor: Long,
    val isOverdue: Boolean,
    val preferredAccountId: String?,
)

data class WalletoraFullState(
    val accounts: List<AccountWithBalance> = emptyList(),
    val allRawAccounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val visibleTransactions: List<TransactionWithPostings> = emptyList(),
    val postedTransactions: List<TransactionWithPostings> = emptyList(),
    val loans: List<LoanWithProgress> = emptyList(),
    val installmentPlans: List<InstallmentPlanWithDetails> = emptyList(),
    val recurringBills: List<RecurringBillWithOccurrences> = emptyList(),
    val budgets: List<BudgetWithProgress> = emptyList(),
    val savingsGoals: List<SavingsGoalWithProgress> = emptyList(),
    val recipients: List<RecipientEntity> = emptyList(),
    val templates: List<TransactionTemplateEntity> = emptyList(),
    val attachments: List<AttachmentEntity> = emptyList(),
    val reminderPreferences: List<ReminderPreferenceEntity> = emptyList(),
    val auditEvents: List<AuditEventEntity> = emptyList(),
    val upcomingPayments: List<UpcomingPaymentItem> = emptyList(),
    val todaySummary: FinancialSummaryMetrics? = null,
    val monthSummary: FinancialSummaryMetrics? = null,
    val safeToSpend: SafeToSpendBreakdown? = null,
    val localInsights: List<String> = emptyList(),
)

/**
 * Reactive repository layer that observes Room tables and exposes consistent,
 * ledger-derived domain snapshots across every Walletora screen.
 */
class WalletoraRepository(
    private val database: WalletoraDatabase,
) {
    private val coreDao get() = database.coreDao()
    private val ledgerDao get() = database.ledgerDao()
    private val oblDao get() = database.obligationAndPlanningDao()

    val accountsWithBalancesFlow: Flow<List<AccountWithBalance>> = combine(
        coreDao.observeUserAccounts(),
        ledgerDao.observeAllAccountBalances(),
        coreDao.observeActiveCards(),
    ) { accounts, balances, cards ->
        val balanceMap = balances.associate { it.accountId to it.balanceMinor }
        val cardsByAcc = cards.groupBy { it.linkedAccountId }
        accounts.map { acc ->
            AccountWithBalance(
                account = acc,
                rawLedgerBalanceMinor = balanceMap[acc.id] ?: 0L,
                linkedCards = cardsByAcc[acc.id].orEmpty(),
            )
        }
    }

    val loansFlow: Flow<List<LoanWithProgress>> = combine(
        oblDao.observeAllLoans(),
        oblDao.observeActiveLoanRepayments(),
    ) { loans, repayments ->
        val byLoan = repayments.groupBy { it.loanId }
        loans.map { loan ->
            val list = byLoan[loan.id].orEmpty()
            LoanWithProgress(
                loan = loan,
                repayments = list,
                principalPaidMinor = list.sumOf { it.principalPaidMinor },
                interestPaidMinor = list.sumOf { it.interestMinor },
                feePaidMinor = list.sumOf { it.feeMinor },
            )
        }
    }

    val installmentPlansFlow: Flow<List<InstallmentPlanWithDetails>> = combine(
        oblDao.observeAllInstallmentPlans(),
        oblDao.observeAllInstallmentSchedules(),
        oblDao.observeActiveInstallmentPayments(),
    ) { plans, schedules, payments ->
        val schedByPlan = schedules.groupBy { it.planId }
        val payByPlan = payments.groupBy { it.planId }
        plans.map { plan ->
            InstallmentPlanWithDetails(
                plan = plan,
                schedules = schedByPlan[plan.id].orEmpty().sortedBy { it.installmentNumber },
                payments = payByPlan[plan.id].orEmpty(),
            )
        }
    }

    val recurringBillsFlow: Flow<List<RecurringBillWithOccurrences>> = combine(
        oblDao.observeAllRecurringBills(),
        oblDao.observeAllBillOccurrences(),
    ) { bills, occurrences ->
        val occByBill = occurrences.groupBy { it.billId }
        bills.map { bill ->
            RecurringBillWithOccurrences(
                bill = bill,
                occurrences = occByBill[bill.id].orEmpty().sortedBy { it.dueDateMillis },
            )
        }
    }

    val savingsGoalsFlow: Flow<List<SavingsGoalWithProgress>> = combine(
        oblDao.observeAllSavingsGoals(),
        oblDao.observeAllSavingsAllocations(),
        coreDao.observeUserAccounts(),
    ) { goals, allocations, accounts ->
        val allocByGoal = allocations.groupBy { it.goalId }
        val accById = accounts.associateBy { it.id }
        goals.map { g ->
            SavingsGoalWithProgress(
                goal = g,
                allocations = allocByGoal[g.id].orEmpty(),
                linkedAccountName = g.linkedAccountId?.let { accById[it]?.nickname },
            )
        }
    }

    fun observeBudgetsWithProgress(weekStartDayOfWeek: Int = 1): Flow<List<BudgetWithProgress>> = combine(
        oblDao.observeAllBudgets(),
        coreDao.observeAllCategories(),
        ledgerDao.observePostedTransactions(),
    ) { budgets, categories, postedTxs ->
        val catsById = categories.associateBy { it.id }
        val today = LocalDate.now()
        budgets.map { budget ->
            val (range, _) = DateRangeCalculator.resolveBudgetPeriod(budget.period, today, weekStartDayOfWeek)
            val spent = ReportingCalculator.computeBudgetSpentMinor(postedTxs, budget.categoryId, range)
            BudgetWithProgress(
                budget = budget,
                category = budget.categoryId?.let { catsById[it] },
                spentMinor = spent,
            )
        }
    }

    fun observeUpcomingPayments(horizonDays: Int = 45): Flow<List<UpcomingPaymentItem>> = combine(
        installmentPlansFlow,
        recurringBillsFlow,
        loansFlow,
    ) { plans, bills, loans ->
        val now = System.currentTimeMillis()
        val horizonEnd = now + horizonDays.toLong() * 86_400_000L
        val items = mutableListOf<UpcomingPaymentItem>()

        plans.filter { it.plan.status == InstallmentPlanStatus.ACTIVE }.forEach { planDetail ->
            planDetail.schedules
                .filter { it.status != InstallmentScheduleStatus.PAID && it.dueDateMillis <= horizonEnd }
                .forEach { sched ->
                    val remaining = (sched.expectedAmountMinor + sched.feeAmountMinor - sched.paidAmountMinor).coerceAtLeast(0L)
                    items.add(
                        UpcomingPaymentItem(
                            id = "inst_${sched.id}",
                            sourceId = planDetail.plan.id,
                            kind = UpcomingPaymentKind.INSTALLMENT,
                            title = "${planDetail.plan.providerName} — ${planDetail.plan.productName}",
                            subtitle = "Installment #${sched.installmentNumber} of ${planDetail.totalInstallmentCount}",
                            dueDateMillis = sched.dueDateMillis,
                            amountMinor = remaining,
                            isOverdue = sched.status == InstallmentScheduleStatus.OVERDUE || sched.dueDateMillis < now,
                            preferredAccountId = planDetail.plan.preferredAccountId,
                        )
                    )
                }
        }

        bills.filter { !it.bill.isArchived && !it.bill.isExpectedIncome }.forEach { b ->
            b.occurrences
                .filter {
                    it.status != BillOccurrenceStatus.PAID &&
                        it.status != BillOccurrenceStatus.SKIPPED &&
                        it.dueDateMillis <= horizonEnd
                }
                .forEach { occ ->
                    val remaining = (occ.expectedAmountMinor - occ.actualPaidAmountMinor).coerceAtLeast(0L)
                    items.add(
                        UpcomingPaymentItem(
                            id = "bill_${occ.id}",
                            sourceId = occ.id,
                            kind = UpcomingPaymentKind.RECURRING_BILL,
                            title = b.bill.name,
                            subtitle = b.bill.frequency.displayName,
                            dueDateMillis = occ.dueDateMillis,
                            amountMinor = remaining,
                            isOverdue = occ.status == BillOccurrenceStatus.OVERDUE || occ.dueDateMillis < now,
                            preferredAccountId = b.bill.preferredAccountId,
                        )
                    )
                }
        }

        loans.filter {
            it.loan.direction == LoanDirection.I_OWE &&
                it.loan.status != LoanStatus.SETTLED &&
                it.loan.dueDateMillis != null &&
                it.loan.dueDateMillis <= horizonEnd
        }.forEach { l ->
            items.add(
                UpcomingPaymentItem(
                    id = "loan_${l.loan.id}",
                    sourceId = l.loan.id,
                    kind = UpcomingPaymentKind.LOAN,
                    title = "Loan: ${l.loan.counterpartyName}",
                    subtitle = l.loan.loanType,
                    dueDateMillis = l.loan.dueDateMillis!!,
                    amountMinor = l.outstandingPrincipalMinor,
                    isOverdue = l.loan.status == LoanStatus.OVERDUE || l.loan.dueDateMillis < now,
                    preferredAccountId = l.loan.preferredAccountId,
                )
            )
        }

        items.sortedBy { it.dueDateMillis }
    }

    fun observeCategories(): Flow<List<CategoryEntity>> = coreDao.observeAllCategories()
    fun observeVisibleTransactions(): Flow<List<TransactionWithPostings>> = ledgerDao.observeAllVisibleTransactions()
    fun observePostedTransactions(): Flow<List<TransactionWithPostings>> = ledgerDao.observePostedTransactions()
    fun observeTransactionsForAccount(accountId: String): Flow<List<TransactionWithPostings>> = ledgerDao.observeTransactionsForAccount(accountId)
    fun observeTransactionById(id: String): Flow<TransactionWithPostings?> = ledgerDao.observeTransactionWithPostings(id)
    fun observeRecipients(): Flow<List<RecipientEntity>> = coreDao.observeAllRecipients()
    fun observeTemplates(): Flow<List<TransactionTemplateEntity>> = coreDao.observeAllTemplates()
    fun observeAttachments(): Flow<List<AttachmentEntity>> = coreDao.observeAllAttachments()
    fun observeAttachmentsForTransaction(txId: String): Flow<List<AttachmentEntity>> = coreDao.observeAttachmentsForTransaction(txId)
    fun observeReminderPreferences(): Flow<List<ReminderPreferenceEntity>> = coreDao.observeReminderPreferences()
    fun observeAuditEvents(): Flow<List<AuditEventEntity>> = coreDao.observeRecentAuditEvents()

    // Direct metadata CRUD operations (non-balance-affecting entities)
    suspend fun updateAccountMetadata(account: AccountEntity) {
        coreDao.updateAccount(account.copy(updatedAtMillis = System.currentTimeMillis()))
    }

    suspend fun saveCard(card: CardEntity) = coreDao.upsertCard(card)
    suspend fun archiveCard(cardId: String, archived: Boolean) =
        coreDao.setCardArchived(cardId, archived, System.currentTimeMillis())

    suspend fun saveCategory(category: CategoryEntity) = coreDao.upsertCategory(category)
    suspend fun archiveCategory(categoryId: String, archived: Boolean) =
        coreDao.setCategoryArchived(categoryId, archived, System.currentTimeMillis())

    suspend fun saveRecipient(recipient: RecipientEntity) = coreDao.upsertRecipient(recipient)
    suspend fun archiveRecipient(recipientId: String, archived: Boolean) =
        coreDao.setRecipientArchived(recipientId, archived, System.currentTimeMillis())

    suspend fun saveTemplate(template: TransactionTemplateEntity) = coreDao.upsertTemplate(template)
    suspend fun markTemplateUsed(templateId: String) = coreDao.incrementTemplateUsage(templateId, System.currentTimeMillis())
    suspend fun deleteTemplate(templateId: String) = coreDao.deleteTemplate(templateId)

    suspend fun saveAttachment(attachment: AttachmentEntity) = coreDao.upsertAttachment(attachment)
    suspend fun deleteAttachmentRecord(attachmentId: String) = coreDao.deleteAttachment(attachmentId)

    suspend fun saveBudget(budget: BudgetEntity) = oblDao.upsertBudget(budget)
    suspend fun saveSavingsGoal(goal: SavingsGoalEntity) = oblDao.upsertSavingsGoal(goal)
    suspend fun saveRecurringBill(bill: RecurringBillEntity) = oblDao.upsertRecurringBill(bill)
    suspend fun saveReminderPreference(pref: ReminderPreferenceEntity) = coreDao.upsertReminderPreference(pref)

    suspend fun syncUserProfile(
        displayName: String,
        currency: String,
        weekStartDayOfWeek: Int,
        onboardingCompleted: Boolean,
    ) {
        val now = System.currentTimeMillis()
        val existing = coreDao.getUserProfile()
        coreDao.upsertUserProfile(
            UserProfileEntity(
                id = existing?.id ?: "default_user",
                displayName = displayName.trim(),
                defaultCurrency = currency,
                weekStartDayOfWeek = weekStartDayOfWeek,
                onboardingCompleted = onboardingCompleted,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun syncAppSettings(settings: AppSettingsEntity) {
        coreDao.upsertAppSettings(settings.copy(updatedAtMillis = System.currentTimeMillis()))
    }

    suspend fun createSafeToSpendSnapshot(
        horizonDays: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): SafeToSpendBreakdown {
        val accounts = coreDao.getAllAccounts()
        val activeLiquidIds = accounts
            .filter { !it.isSystem && !it.isArchived && it.accountType.isLiquidAsset }
            .map { it.id }
        val availableLiquid = activeLiquidIds.sumOf { ledgerDao.getAccountBalanceMinor(it) }
        val schedules = oblDao.getAllInstallmentSchedules()
        val occurrences = oblDao.getAllBillOccurrences()
        val billsById = oblDao.getAllRecurringBills().associateBy { it.id }
        val loans = oblDao.getAllLoans()
        val repayments = oblDao.getAllLoanRepayments()
        val goals = oblDao.getAllSavingsGoals()
        val allocations = oblDao.getAllSavingsAllocations()

        return SafeToSpendCalculator.calculate(
            availableLiquidBalanceMinor = availableLiquid,
            installmentSchedules = schedules,
            billOccurrences = occurrences,
            recurringBillsById = billsById,
            loans = loans,
            loanRepayments = repayments,
            savingsGoals = goals,
            savingsAllocations = allocations,
            nowMillis = nowMillis,
            horizonDays = horizonDays,
        )
    }

    fun newId(): String = UUID.randomUUID().toString()
}
