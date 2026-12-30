package com.example.myapplication.walletora.domain.calculator

import com.example.myapplication.walletora.data.local.dao.TransactionWithPostings
import com.example.myapplication.walletora.data.local.entity.AccountEntity
import com.example.myapplication.walletora.data.local.entity.BillOccurrenceEntity
import com.example.myapplication.walletora.data.local.entity.CategoryEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentScheduleEntity
import com.example.myapplication.walletora.data.local.entity.LoanEntity
import com.example.myapplication.walletora.data.local.entity.LoanRepaymentEntity
import com.example.myapplication.walletora.data.local.entity.RecurringBillEntity
import com.example.myapplication.walletora.data.local.entity.SavingsAllocationEntity
import com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity
import com.example.myapplication.walletora.domain.model.AccountGroup
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.BillOccurrenceStatus
import com.example.myapplication.walletora.domain.model.BudgetPeriod
import com.example.myapplication.walletora.domain.model.InstallmentScheduleStatus
import com.example.myapplication.walletora.domain.model.LoanDirection
import com.example.myapplication.walletora.domain.model.LoanStatus
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.PaymentMethod
import com.example.myapplication.walletora.domain.model.PostingRole
import com.example.myapplication.walletora.domain.model.RecurrenceFrequency
import com.example.myapplication.walletora.domain.model.ReportDateRangePreset
import com.example.myapplication.walletora.domain.model.SavingsGoalStatus
import com.example.myapplication.walletora.domain.model.SystemAccountIds
import com.example.myapplication.walletora.domain.model.TransactionStatus
import com.example.myapplication.walletora.domain.model.TransactionType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.min

/**
 * Pure date recurrence engine handling month-end clamping (e.g., Jan 31 -> Feb 28/29 -> Mar 31),
 * leap years, quarterly/yearly cycles, and custom day intervals.
 */
object RecurrenceDateCalculator {
    fun nextOccurrenceDate(
        currentDate: LocalDate,
        frequency: RecurrenceFrequency,
        dayOfMonthAnchor: Int? = null,
        customIntervalDays: Int? = null,
    ): LocalDate {
        val anchor = (dayOfMonthAnchor ?: currentDate.dayOfMonth).coerceIn(1, 31)
        return when (frequency) {
            RecurrenceFrequency.WEEKLY -> currentDate.plusWeeks(1)
            RecurrenceFrequency.MONTHLY -> {
                val targetMonth = YearMonth.from(currentDate).plusMonths(1)
                targetMonth.atDay(min(anchor, targetMonth.lengthOfMonth()))
            }
            RecurrenceFrequency.QUARTERLY -> {
                val targetMonth = YearMonth.from(currentDate).plusMonths(3)
                targetMonth.atDay(min(anchor, targetMonth.lengthOfMonth()))
            }
            RecurrenceFrequency.YEARLY -> {
                val targetMonth = YearMonth.of(currentDate.year + 1, currentDate.month)
                targetMonth.atDay(min(anchor, targetMonth.lengthOfMonth()))
            }
            RecurrenceFrequency.CUSTOM_DAYS -> {
                val interval = (customIntervalDays ?: 30).coerceAtLeast(1).toLong()
                currentDate.plusDays(interval)
            }
        }
    }

    fun generateOccurrenceDatesUpTo(
        startDate: LocalDate,
        inclusiveEndDate: LocalDate,
        frequency: RecurrenceFrequency,
        dayOfMonthAnchor: Int? = null,
        customIntervalDays: Int? = null,
        maxCount: Int = 24,
    ): List<LocalDate> {
        val dates = mutableListOf<LocalDate>()
        var cursor = startDate
        var guard = 0
        while (!cursor.isAfter(inclusiveEndDate) && guard < maxCount) {
            dates.add(cursor)
            cursor = nextOccurrenceDate(cursor, frequency, dayOfMonthAnchor, customIntervalDays)
            guard++
        }
        return dates
    }

    fun localDateToStartOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun millisToLocalDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
        return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    }
}

/**
 * Splits a financed principal into exact integer minor-unit installments with deterministic
 * remainder distribution so the schedule ALWAYS sums to the exact financed total.
 */
data class PlannedInstallmentSlot(
    val installmentNumber: Int,
    val dueDateMillis: Long,
    val expectedAmountMinor: Long,
)

object InstallmentScheduleCalculator {
    fun buildEqualSchedule(
        financedPrincipalMinor: Long,
        installmentCount: Int,
        firstDueDate: LocalDate,
        intervalDays: Int = 30,
        useMonthlyCalendarSteps: Boolean = false,
        startingInstallmentNumber: Int = 1,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<PlannedInstallmentSlot> {
        require(financedPrincipalMinor > 0L) { "Financed amount must be positive" }
        require(installmentCount in 1..120) { "Installment count must be between 1 and 120" }
        require(startingInstallmentNumber >= 1) { "Starting installment number must be >= 1" }

        val baseAmount = financedPrincipalMinor / installmentCount
        val remainder = financedPrincipalMinor % installmentCount
        val anchorDay = firstDueDate.dayOfMonth

        return (1..installmentCount).map { idx ->
            // Place remainder minor units on the earliest installments so total matches exactly
            val amount = if (idx <= remainder) baseAmount + 1L else baseAmount
            val dueDate = if (idx == 1) {
                firstDueDate
            } else if (useMonthlyCalendarSteps) {
                val targetMonth = YearMonth.from(firstDueDate).plusMonths((idx - 1).toLong())
                targetMonth.atDay(min(anchorDay, targetMonth.lengthOfMonth()))
            } else {
                firstDueDate.plusDays(((idx - 1) * intervalDays).toLong())
            }
            PlannedInstallmentSlot(
                installmentNumber = startingInstallmentNumber + (idx - 1),
                dueDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(dueDate, zoneId),
                expectedAmountMinor = amount,
            )
        }
    }

    fun validateScheduleSum(slots: List<PlannedInstallmentSlot>, expectedPrincipalMinor: Long): Boolean {
        if (slots.isEmpty() || slots.any { it.expectedAmountMinor <= 0L }) return false
        return slots.sumOf { it.expectedAmountMinor } == expectedPrincipalMinor
    }
}

/**
 * Date range calculation supporting Monday default start-of-week (configurable) and budget periods.
 */
data class DateRangeMillis(
    val startInclusiveMillis: Long,
    val endExclusiveMillis: Long,
    val startDate: LocalDate,
    val endDateInclusive: LocalDate,
)

object DateRangeCalculator {
    fun resolvePreset(
        preset: ReportDateRangePreset,
        today: LocalDate = LocalDate.now(),
        weekStartDayOfWeek: Int = 1, // Monday = 1
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): DateRangeMillis {
        val firstDayOfWeek = DayOfWeek.of(weekStartDayOfWeek.coerceIn(1, 7))
        val (start, endInclusive) = when (preset) {
            ReportDateRangePreset.TODAY -> today to today
            ReportDateRangePreset.YESTERDAY -> today.minusDays(1) to today.minusDays(1)
            ReportDateRangePreset.THIS_WEEK -> {
                val startOfWeek = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
                startOfWeek to startOfWeek.plusDays(6)
            }
            ReportDateRangePreset.LAST_WEEK -> {
                val thisWeekStart = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
                val lastWeekStart = thisWeekStart.minusWeeks(1)
                lastWeekStart to lastWeekStart.plusDays(6)
            }
            ReportDateRangePreset.THIS_MONTH -> {
                val ym = YearMonth.from(today)
                ym.atDay(1) to ym.atEndOfMonth()
            }
            ReportDateRangePreset.LAST_MONTH -> {
                val ym = YearMonth.from(today).minusMonths(1)
                ym.atDay(1) to ym.atEndOfMonth()
            }
            ReportDateRangePreset.THIS_YEAR -> {
                LocalDate.of(today.year, 1, 1) to LocalDate.of(today.year, 12, 31)
            }
            ReportDateRangePreset.CUSTOM -> {
                val s = customStart ?: today.withDayOfMonth(1)
                val e = customEnd ?: today
                if (e.isBefore(s)) e to s else s to e
            }
        }
        return DateRangeMillis(
            startInclusiveMillis = start.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            endExclusiveMillis = endInclusive.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            startDate = start,
            endDateInclusive = endInclusive,
        )
    }

    fun resolveBudgetPeriod(
        period: BudgetPeriod,
        today: LocalDate = LocalDate.now(),
        weekStartDayOfWeek: Int = 1,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<DateRangeMillis, String> {
        val range = when (period) {
            BudgetPeriod.DAILY -> resolvePreset(ReportDateRangePreset.TODAY, today, weekStartDayOfWeek, zoneId = zoneId)
            BudgetPeriod.WEEKLY -> resolvePreset(ReportDateRangePreset.THIS_WEEK, today, weekStartDayOfWeek, zoneId = zoneId)
            BudgetPeriod.MONTHLY -> resolvePreset(ReportDateRangePreset.THIS_MONTH, today, weekStartDayOfWeek, zoneId = zoneId)
        }
        val key = "${period.name}:${range.startDate}"
        return range to key
    }
}

/**
 * Safe-to-Spend estimate:
 * Available Liquid Asset Balance
 *   - Unpaid commitments within horizon (unpaid/overdue KOKO installments, recurring bills, money-I-owe loans due within horizon)
 *   - Active virtual savings reservations (already inside liquid asset accounts, never double-subtracted)
 *
 * Explicitly allows negative values to warn of projected cash shortages.
 * Never includes unpaid expected income or credit limits in available cash.
 */
data class SafeToSpendBreakdown(
    val availableLiquidBalanceMinor: Long,
    val upcomingInstallmentsMinor: Long,
    val upcomingBillsMinor: Long,
    val upcomingLoanRepaymentsMinor: Long,
    val totalCommitmentsMinor: Long,
    val activeVirtualSavingsMinor: Long,
    val safeToSpendMinor: Long,
    val horizonDays: Int,
)

object SafeToSpendCalculator {
    fun calculate(
        availableLiquidBalanceMinor: Long,
        installmentSchedules: List<InstallmentScheduleEntity>,
        billOccurrences: List<BillOccurrenceEntity>,
        recurringBillsById: Map<String, RecurringBillEntity>,
        loans: List<LoanEntity>,
        loanRepayments: List<LoanRepaymentEntity>,
        savingsGoals: List<SavingsGoalEntity>,
        savingsAllocations: List<SavingsAllocationEntity>,
        nowMillis: Long,
        horizonDays: Int = 30,
    ): SafeToSpendBreakdown {
        val horizonEndMillis = nowMillis + horizonDays.coerceAtLeast(1).toLong() * 86_400_000L

        val upcomingInstallments = installmentSchedules
            .filter { schedule ->
                schedule.status != InstallmentScheduleStatus.PAID &&
                    schedule.dueDateMillis <= horizonEndMillis
            }
            .sumOf { (it.expectedAmountMinor + it.feeAmountMinor - it.paidAmountMinor).coerceAtLeast(0L) }

        val upcomingBills = billOccurrences
            .filter { occ ->
                val bill = recurringBillsById[occ.billId]
                bill != null &&
                    !bill.isArchived &&
                    !bill.isExpectedIncome &&
                    occ.status != BillOccurrenceStatus.PAID &&
                    occ.status != BillOccurrenceStatus.SKIPPED &&
                    occ.dueDateMillis <= horizonEndMillis
            }
            .sumOf { (it.expectedAmountMinor - it.actualPaidAmountMinor).coerceAtLeast(0L) }

        val repaymentsByLoan = loanRepayments.filter { !it.isReversed }.groupBy { it.loanId }
        val upcomingLoans = loans
            .filter { loan ->
                loan.direction == LoanDirection.I_OWE &&
                    loan.status != LoanStatus.SETTLED &&
                    loan.dueDateMillis != null &&
                    loan.dueDateMillis <= horizonEndMillis
            }
            .sumOf { loan ->
                val paidPrincipal = repaymentsByLoan[loan.id].orEmpty().sumOf { it.principalPaidMinor }
                (loan.principalMinor - paidPrincipal).coerceAtLeast(0L)
            }

        // Virtual savings goals reserve money sitting inside active liquid accounts.
        // Goals backed by transfers into an archived/excluded account are not subtracted again.
        val activeVirtualGoalIds = savingsGoals
            .filter { it.status == SavingsGoalStatus.ACTIVE && it.isVirtualReservation }
            .map { it.id }
            .toSet()

        val virtualSavingsTotal = savingsAllocations
            .filter { it.goalId in activeVirtualGoalIds }
            .groupBy { it.goalId }
            .values
            .sumOf { allocs -> allocs.sumOf { it.amountMinor }.coerceAtLeast(0L) }

        val totalCommitments = Money.safeAdd(Money.safeAdd(upcomingInstallments, upcomingBills), upcomingLoans)
        val safeToSpend = Money.safeSubtract(
            Money.safeSubtract(availableLiquidBalanceMinor, totalCommitments),
            virtualSavingsTotal,
        )

        return SafeToSpendBreakdown(
            availableLiquidBalanceMinor = availableLiquidBalanceMinor,
            upcomingInstallmentsMinor = upcomingInstallments,
            upcomingBillsMinor = upcomingBills,
            upcomingLoanRepaymentsMinor = upcomingLoans,
            totalCommitmentsMinor = totalCommitments,
            activeVirtualSavingsMinor = virtualSavingsTotal,
            safeToSpendMinor = safeToSpend,
            horizonDays = horizonDays,
        )
    }
}

/**
 * Authoritative financial summary and breakdown calculator derived strictly from posted ledger postings.
 */
data class FinancialSummaryMetrics(
    val openingLiquidBalanceMinor: Long,
    val closingLiquidBalanceMinor: Long,
    val totalBankBalanceMinor: Long,
    val totalCashBalanceMinor: Long,
    val earnedIncomeMinor: Long,
    val grossExpensesMinor: Long,
    val refundsMinor: Long,
    val netRecognizedExpensesMinor: Long,
    val externalCashInflowsMinor: Long,
    val externalCashOutflowsMinor: Long,
    val netCashFlowMinor: Long,
    val internalTransfersTotalMinor: Long,
    val outstandingCreditCardDebtMinor: Long,
    val outstandingLoanPayablesMinor: Long,
    val outstandingInstallmentsMinor: Long,
    val totalOutstandingLiabilitiesMinor: Long,
    val totalOutstandingReceivablesMinor: Long,
    val separateSavingsReserveMinor: Long = 0L,
)

data class CategoryBreakdownItem(
    val categoryId: String?,
    val categoryName: String,
    val colorHex: Long,
    val iconKey: String,
    val amountMinor: Long,
    val transactionCount: Int,
    val percentage: Float,
)

data class NamedBreakdownItem(
    val key: String,
    val label: String,
    val amountMinor: Long,
    val transactionCount: Int,
)

data class DailyTrendPoint(
    val date: LocalDate,
    val expenseMinor: Long,
    val incomeMinor: Long,
    val closingLiquidBalanceMinor: Long,
)

data class ReportFilter(
    val accountId: String? = null,
    val categoryId: String? = null,
    val paymentMethod: PaymentMethod? = null,
    val transactionType: TransactionType? = null,
    val merchantQuery: String = "",
    val minAmountMinor: Long? = null,
    val maxAmountMinor: Long? = null,
)

object ReportingCalculator {
    fun computeSummary(
        allPostedTransactions: List<TransactionWithPostings>,
        accounts: List<AccountEntity>,
        range: DateRangeMillis,
        filter: ReportFilter = ReportFilter(),
    ): FinancialSummaryMetrics {
        val accountsById = accounts.associateBy { it.id }
        val activeLiquidIds = accounts
            .filter { !it.isSystem && !it.isArchived && it.accountType.isLiquidAsset }
            .map { it.id }
            .toSet()
        val bankLiquidIds = accounts
            .filter { !it.isSystem && !it.isArchived && it.accountType.isLiquidAsset && it.accountType != AccountType.CASH_WALLET }
            .map { it.id }
            .toSet()
        val cashLiquidIds = accounts
            .filter { !it.isSystem && !it.isArchived && it.accountType == AccountType.CASH_WALLET }
            .map { it.id }
            .toSet()
        val creditCardIds = accounts
            .filter { !it.isSystem && it.accountType == AccountType.CREDIT_CARD }
            .map { it.id }
            .toSet()

        val postedOnly = allPostedTransactions.filter { it.header.status == TransactionStatus.POSTED }

        // Opening and Closing liquid balances as of range boundaries
        var openingLiquid = 0L
        var closingLiquid = 0L
        var bankClosing = 0L
        var cashClosing = 0L
        var creditCardDebt = 0L
        var loanPayables = 0L
        var installmentPayables = 0L
        var loanReceivables = 0L
        var separateSavingsReserve = 0L

        for (tx in postedOnly) {
            val t = tx.header.occurredAtMillis
            for (p in tx.postings) {
                if (p.accountId in activeLiquidIds) {
                    if (t < range.startInclusiveMillis || (t == range.startInclusiveMillis && tx.header.transactionType == TransactionType.OPENING_BALANCE)) {
                        openingLiquid += p.amountMinor
                    }
                    if (t < range.endExclusiveMillis) {
                        closingLiquid += p.amountMinor
                        if (p.accountId in bankLiquidIds) bankClosing += p.amountMinor
                        if (p.accountId in cashLiquidIds) cashClosing += p.amountMinor
                    }
                }
                if (t < range.endExclusiveMillis) {
                    when {
                        p.accountId in creditCardIds -> creditCardDebt -= p.amountMinor
                        p.accountId == SystemAccountIds.LOANS_PAYABLE -> loanPayables -= p.amountMinor
                        p.accountId == SystemAccountIds.INSTALLMENTS_PAYABLE -> installmentPayables -= p.amountMinor
                        p.accountId == SystemAccountIds.LOANS_RECEIVABLE -> loanReceivables += p.amountMinor
                        p.accountId == SystemAccountIds.SAVINGS_RESERVE -> separateSavingsReserve += p.amountMinor
                    }
                }
            }
        }

        val periodTxs = filterTransactions(
            transactions = postedOnly.filter {
                it.header.occurredAtMillis >= range.startInclusiveMillis &&
                    it.header.occurredAtMillis < range.endExclusiveMillis
            },
            filter = filter,
        )

        var earnedIncome = 0L
        var grossExpenses = 0L
        var refunds = 0L
        var externalInflows = 0L
        var externalOutflows = 0L
        var internalTransfers = 0L

        for (tx in periodTxs) {
            val type = tx.header.transactionType
            val isInternal = type in setOf(
                TransactionType.INTERNAL_TRANSFER,
                TransactionType.ATM_WITHDRAWAL,
                TransactionType.CASH_DEPOSIT,
                TransactionType.WALLET_TRANSFER,
                TransactionType.SAVINGS_DEPOSIT,
                TransactionType.SAVINGS_WITHDRAWAL,
            )
            val isSavingsReserveMove = type == TransactionType.SAVINGS_DEPOSIT ||
                type == TransactionType.SAVINGS_WITHDRAWAL
            val isOpeningOrAdjustment = type in setOf(
                TransactionType.OPENING_BALANCE,
                TransactionType.BALANCE_ADJUSTMENT,
                TransactionType.EXISTING_DEBT_SETUP,
                TransactionType.EXISTING_INSTALLMENT_SETUP,
            )

            if (isInternal) {
                internalTransfers += tx.header.displayAmountMinor
            }

            var netLiquidDeltaForTx = 0L
            for (p in tx.postings) {
                when (p.accountId) {
                    SystemAccountIds.INCOME -> earnedIncome += -p.amountMinor
                    SystemAccountIds.EXPENSE -> grossExpenses += p.amountMinor
                    SystemAccountIds.REFUND -> refunds += -p.amountMinor
                }
                val acc = accountsById[p.accountId]
                if (acc != null && !acc.isSystem && acc.accountType.isLiquidAsset) {
                    netLiquidDeltaForTx += p.amountMinor
                }
            }

            // External cash flows reflect actual money entering/leaving user's liquid accounts
            // (excludes opening balances, reconciliations, savings reserve moves, and internal zero-net transfers;
            //  ATM fees on an ATM withdrawal DO produce a negative netLiquidDeltaForTx and count!)
            if (!isOpeningOrAdjustment && !isSavingsReserveMove) {
                if (netLiquidDeltaForTx > 0L) {
                    externalInflows += netLiquidDeltaForTx
                } else if (netLiquidDeltaForTx < 0L) {
                    externalOutflows += -netLiquidDeltaForTx
                }
            }
        }

        val netRecognizedExpenses = grossExpenses - refunds
        val totalLiabilities = creditCardDebt.coerceAtLeast(0L) +
            loanPayables.coerceAtLeast(0L) +
            installmentPayables.coerceAtLeast(0L)

        return FinancialSummaryMetrics(
            openingLiquidBalanceMinor = openingLiquid,
            closingLiquidBalanceMinor = closingLiquid,
            totalBankBalanceMinor = bankClosing,
            totalCashBalanceMinor = cashClosing,
            earnedIncomeMinor = earnedIncome,
            grossExpensesMinor = grossExpenses,
            refundsMinor = refunds,
            netRecognizedExpensesMinor = netRecognizedExpenses,
            externalCashInflowsMinor = externalInflows,
            externalCashOutflowsMinor = externalOutflows,
            netCashFlowMinor = externalInflows - externalOutflows,
            internalTransfersTotalMinor = internalTransfers,
            outstandingCreditCardDebtMinor = creditCardDebt.coerceAtLeast(0L),
            outstandingLoanPayablesMinor = loanPayables.coerceAtLeast(0L),
            outstandingInstallmentsMinor = installmentPayables.coerceAtLeast(0L),
            totalOutstandingLiabilitiesMinor = totalLiabilities,
            totalOutstandingReceivablesMinor = loanReceivables.coerceAtLeast(0L),
            separateSavingsReserveMinor = separateSavingsReserve.coerceAtLeast(0L),
        )
    }

    fun filterTransactions(
        transactions: List<TransactionWithPostings>,
        filter: ReportFilter,
    ): List<TransactionWithPostings> {
        val query = filter.merchantQuery.trim().lowercase()
        return transactions.filter { tx ->
            val h = tx.header
            if (filter.accountId != null && tx.postings.none { it.accountId == filter.accountId }) return@filter false
            if (filter.categoryId != null && h.categoryId != filter.categoryId) return@filter false
            if (filter.paymentMethod != null && h.paymentMethod != filter.paymentMethod) return@filter false
            if (filter.transactionType != null && h.transactionType != filter.transactionType) return@filter false
            if (filter.minAmountMinor != null && h.displayAmountMinor < filter.minAmountMinor) return@filter false
            if (filter.maxAmountMinor != null && h.displayAmountMinor > filter.maxAmountMinor) return@filter false
            if (query.isNotEmpty()) {
                val matchesText = listOfNotNull(
                    h.merchantOrRecipient,
                    h.notes,
                    h.referenceNumber,
                    h.receiverBankName,
                ).any { it.lowercase().contains(query) }
                if (!matchesText) return@filter false
            }
            true
        }
    }

    fun expenseByCategory(
        periodTransactions: List<TransactionWithPostings>,
        categoriesById: Map<String, CategoryEntity>,
    ): List<CategoryBreakdownItem> {
        val totals = mutableMapOf<String?, Long>()
        val counts = mutableMapOf<String?, Int>()

        for (tx in periodTransactions.filter { it.header.status == TransactionStatus.POSTED }) {
            val expMinor = tx.postings
                .filter { it.accountId == SystemAccountIds.EXPENSE }
                .sumOf { it.amountMinor }
            if (expMinor > 0L) {
                val catId = tx.header.categoryId
                totals[catId] = (totals[catId] ?: 0L) + expMinor
                counts[catId] = (counts[catId] ?: 0) + 1
            }
        }
        val grandTotal = totals.values.sum().coerceAtLeast(1L)
        return totals.entries
            .sortedByDescending { it.value }
            .map { (catId, amt) ->
                val cat = catId?.let { categoriesById[it] }
                CategoryBreakdownItem(
                    categoryId = catId,
                    categoryName = cat?.name ?: "Uncategorized",
                    colorHex = cat?.colorHex ?: 0xFF64748B,
                    iconKey = cat?.iconKey ?: "category",
                    amountMinor = amt,
                    transactionCount = counts[catId] ?: 0,
                    percentage = (amt.toFloat() / grandTotal.toFloat()) * 100f,
                )
            }
    }

    fun incomeByCategory(
        periodTransactions: List<TransactionWithPostings>,
        categoriesById: Map<String, CategoryEntity>,
    ): List<CategoryBreakdownItem> {
        val totals = mutableMapOf<String?, Long>()
        val counts = mutableMapOf<String?, Int>()

        for (tx in periodTransactions.filter { it.header.status == TransactionStatus.POSTED }) {
            val incMinor = tx.postings
                .filter { it.accountId == SystemAccountIds.INCOME }
                .sumOf { -it.amountMinor }
            if (incMinor > 0L) {
                val catId = tx.header.categoryId
                totals[catId] = (totals[catId] ?: 0L) + incMinor
                counts[catId] = (counts[catId] ?: 0) + 1
            }
        }
        val grandTotal = totals.values.sum().coerceAtLeast(1L)
        return totals.entries
            .sortedByDescending { it.value }
            .map { (catId, amt) ->
                val cat = catId?.let { categoriesById[it] }
                CategoryBreakdownItem(
                    categoryId = catId,
                    categoryName = cat?.name ?: "Other Income",
                    colorHex = cat?.colorHex ?: 0xFF0E7C52,
                    iconKey = cat?.iconKey ?: "payments",
                    amountMinor = amt,
                    transactionCount = counts[catId] ?: 0,
                    percentage = (amt.toFloat() / grandTotal.toFloat()) * 100f,
                )
            }
    }

    fun expenseByPaymentMethod(
        periodTransactions: List<TransactionWithPostings>,
    ): List<NamedBreakdownItem> {
        val totals = mutableMapOf<PaymentMethod, Long>()
        val counts = mutableMapOf<PaymentMethod, Int>()
        for (tx in periodTransactions.filter { it.header.status == TransactionStatus.POSTED }) {
            val expMinor = tx.postings.filter { it.accountId == SystemAccountIds.EXPENSE }.sumOf { it.amountMinor }
            if (expMinor > 0L) {
                val pm = tx.header.paymentMethod
                totals[pm] = (totals[pm] ?: 0L) + expMinor
                counts[pm] = (counts[pm] ?: 0) + 1
            }
        }
        return totals.entries.sortedByDescending { it.value }.map { (pm, amt) ->
            NamedBreakdownItem(pm.name, pm.displayName, amt, counts[pm] ?: 0)
        }
    }

    fun expenseByAccount(
        periodTransactions: List<TransactionWithPostings>,
        accountsById: Map<String, AccountEntity>,
    ): List<NamedBreakdownItem> {
        val totals = mutableMapOf<String, Long>()
        val counts = mutableMapOf<String, Int>()
        for (tx in periodTransactions.filter { it.header.status == TransactionStatus.POSTED }) {
            val hasExpense = tx.postings.any { it.accountId == SystemAccountIds.EXPENSE && it.amountMinor > 0L }
            if (!hasExpense) continue
            tx.postings
                .filter { p ->
                    val acc = accountsById[p.accountId]
                    acc != null && !acc.isSystem && p.amountMinor < 0L
                }
                .forEach { p ->
                    totals[p.accountId] = (totals[p.accountId] ?: 0L) + (-p.amountMinor)
                    counts[p.accountId] = (counts[p.accountId] ?: 0) + 1
                }
        }
        return totals.entries.sortedByDescending { it.value }.map { (id, amt) ->
            val acc = accountsById[id]
            NamedBreakdownItem(id, acc?.nickname ?: "Account", amt, counts[id] ?: 0)
        }
    }

    fun expenseByMerchant(
        periodTransactions: List<TransactionWithPostings>,
    ): List<NamedBreakdownItem> {
        val totals = mutableMapOf<String, Long>()
        val counts = mutableMapOf<String, Int>()
        for (tx in periodTransactions.filter { it.header.status == TransactionStatus.POSTED }) {
            val expMinor = tx.postings.filter { it.accountId == SystemAccountIds.EXPENSE }.sumOf { it.amountMinor }
            if (expMinor > 0L) {
                val label = tx.header.merchantOrRecipient?.takeIf { it.isNotBlank() } ?: "Unspecified Merchant"
                totals[label] = (totals[label] ?: 0L) + expMinor
                counts[label] = (counts[label] ?: 0) + 1
            }
        }
        return totals.entries.sortedByDescending { it.value }.map { (merchant, amt) ->
            NamedBreakdownItem(merchant, merchant, amt, counts[merchant] ?: 0)
        }
    }

    fun incomeByReceivingAccount(
        periodTransactions: List<TransactionWithPostings>,
        accountsById: Map<String, AccountEntity>,
    ): List<NamedBreakdownItem> {
        val totals = mutableMapOf<String, Long>()
        val counts = mutableMapOf<String, Int>()
        for (tx in periodTransactions.filter { it.header.status == TransactionStatus.POSTED }) {
            val hasIncome = tx.postings.any { it.accountId == SystemAccountIds.INCOME && it.amountMinor < 0L }
            if (!hasIncome) continue
            tx.postings
                .filter { p ->
                    val acc = accountsById[p.accountId]
                    acc != null && !acc.isSystem && p.amountMinor > 0L
                }
                .forEach { p ->
                    totals[p.accountId] = (totals[p.accountId] ?: 0L) + p.amountMinor
                    counts[p.accountId] = (counts[p.accountId] ?: 0) + 1
                }
        }
        return totals.entries.sortedByDescending { it.value }.map { (id, amt) ->
            val acc = accountsById[id]
            NamedBreakdownItem(id, acc?.nickname ?: "Account", amt, counts[id] ?: 0)
        }
    }

    fun dailyTrendPoints(
        allPostedTransactions: List<TransactionWithPostings>,
        accounts: List<AccountEntity>,
        range: DateRangeMillis,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<DailyTrendPoint> {
        val liquidIds = accounts
            .filter { !it.isSystem && !it.isArchived && it.accountType.isLiquidAsset }
            .map { it.id }
            .toSet()

        val posted = allPostedTransactions.filter { it.header.status == TransactionStatus.POSTED }
        var runningBalance = posted
            .filter { it.header.occurredAtMillis < range.startInclusiveMillis }
            .sumOf { tx -> tx.postings.filter { it.accountId in liquidIds }.sumOf { it.amountMinor } }

        val txsByDay = posted
            .filter {
                it.header.occurredAtMillis >= range.startInclusiveMillis &&
                    it.header.occurredAtMillis < range.endExclusiveMillis
            }
            .groupBy { RecurrenceDateCalculator.millisToLocalDate(it.header.occurredAtMillis, zoneId) }

        val points = mutableListOf<DailyTrendPoint>()
        var cursor = range.startDate
        while (!cursor.isAfter(range.endDateInclusive)) {
            val dayTxs = txsByDay[cursor].orEmpty()
            val dayExp = dayTxs.sumOf { tx ->
                tx.postings.filter { it.accountId == SystemAccountIds.EXPENSE }.sumOf { it.amountMinor }
            }
            val dayInc = dayTxs.sumOf { tx ->
                tx.postings.filter { it.accountId == SystemAccountIds.INCOME }.sumOf { -it.amountMinor }
            }
            val dayLiquidDelta = dayTxs.sumOf { tx ->
                tx.postings.filter { it.accountId in liquidIds }.sumOf { it.amountMinor }
            }
            runningBalance += dayLiquidDelta
            points.add(DailyTrendPoint(cursor, dayExp, dayInc, runningBalance))
            cursor = cursor.plusDays(1)
        }
        return points
    }

    /**
     * Generates factual, locally computed financial insights backed strictly by stored ledger records.
     */
    fun generateLocalInsights(
        monthSummary: FinancialSummaryMetrics,
        categoryBreakdown: List<CategoryBreakdownItem>,
        paymentMethodBreakdown: List<NamedBreakdownItem>,
        currency: String = Money.DEFAULT_CURRENCY,
        hideBalances: Boolean = false,
    ): List<String> {
        val insights = mutableListOf<String>()
        val topCategory = categoryBreakdown.firstOrNull()
        if (topCategory != null && topCategory.amountMinor > 0L) {
            val pct = topCategory.percentage.toInt()
            insights.add(
                "${topCategory.categoryName} is your highest spending category this month (${Money.format(topCategory.amountMinor, currency, hideAmount = hideBalances)}, $pct%)."
            )
        }
        val topMethod = paymentMethodBreakdown.firstOrNull()
        if (topMethod != null && topMethod.amountMinor > 0L) {
            insights.add(
                "Most expenses this month were paid via ${topMethod.label} (${topMethod.transactionCount} transaction${if (topMethod.transactionCount == 1) "" else "s"})."
            )
        }
        if (monthSummary.earnedIncomeMinor > 0L && monthSummary.netRecognizedExpensesMinor > 0L) {
            val savedMinor = monthSummary.earnedIncomeMinor - monthSummary.netRecognizedExpensesMinor
            if (savedMinor >= 0L) {
                val savingsRate = ((savedMinor * 100L) / monthSummary.earnedIncomeMinor).toInt()
                insights.add("You have retained $savingsRate% of your recorded income this month.")
            } else {
                insights.add(
                    "Recorded expenses exceed recorded income by ${Money.format(-savedMinor, currency, hideAmount = hideBalances)} this month."
                )
            }
        }
        if (monthSummary.outstandingInstallmentsMinor > 0L) {
            insights.add(
                "Remaining installment obligations total ${Money.format(monthSummary.outstandingInstallmentsMinor, currency, hideAmount = hideBalances)}."
            )
        }
        return insights
    }

    /**
     * Computes recognized expenses for a specific budget (overall or category) within a period.
     * Excludes internal transfers and debt/installment principal repayments automatically because
     * only SYS_EXPENSE / SYS_REFUND postings carry recognized expense amounts.
     */
    fun computeBudgetSpentMinor(
        postedTransactions: List<TransactionWithPostings>,
        categoryId: String?,
        range: DateRangeMillis,
    ): Long {
        var gross = 0L
        var refunds = 0L
        for (tx in postedTransactions) {
            if (tx.header.status != TransactionStatus.POSTED) continue
            if (tx.header.occurredAtMillis < range.startInclusiveMillis ||
                tx.header.occurredAtMillis >= range.endExclusiveMillis
            ) continue
            if (categoryId != null && tx.header.categoryId != categoryId) continue

            for (p in tx.postings) {
                if (p.accountId == SystemAccountIds.EXPENSE && p.postingRole != PostingRole.EQUITY) {
                    gross += p.amountMinor
                } else if (p.accountId == SystemAccountIds.REFUND) {
                    refunds += -p.amountMinor
                }
            }
        }
        return (gross - refunds).coerceAtLeast(0L)
    }
}
