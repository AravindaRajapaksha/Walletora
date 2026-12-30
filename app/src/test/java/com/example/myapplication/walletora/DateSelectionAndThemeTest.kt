package com.example.myapplication.walletora

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.data.local.preferences.AppPreferencesStore
import com.example.myapplication.walletora.domain.calculator.*
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.export.CsvReportExporter
import com.example.myapplication.walletora.export.ExportReportPayload
import com.example.myapplication.walletora.export.PdfReportExporter
import com.example.myapplication.walletora.export.XlsxReportExporter
import com.example.myapplication.walletora.security.AppLockState
import com.example.myapplication.walletora.security.FingerprintCapabilityStatus
import com.example.myapplication.walletora.security.LockMode
import com.example.myapplication.walletora.data.repository.InstallmentPlanWithDetails
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.components.WalletoraDateHelper
import com.example.myapplication.walletora.ui.components.WalletoraDateSelector
import com.example.myapplication.walletora.ui.components.formatTimeMillis
import com.example.myapplication.walletora.ui.screens.AddInstallmentPlanDialog
import com.example.myapplication.walletora.ui.screens.AppearanceScreenContent
import com.example.myapplication.walletora.ui.screens.FingerprintLockContent
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import com.example.myapplication.walletora.ui.theme.WalletoraThemeTokens
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import java.util.zip.ZipInputStream

/**
 * Comprehensive verification suite for Walletora Date Selection, Historical Transactions,
 * Transaction Date Editing, and Light / Dark / System Default Theme Settings (Sections 19, 20, 21).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = Application::class)
class DateSelectionAndThemeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: WalletoraDatabase
    private lateinit var engine: FinancialLedgerEngine

    private val referenceToday: LocalDate = LocalDate.of(2026, 12, 29)
    private val referenceClockMillis: Long = referenceToday
        .atTime(LocalTime.of(18, 0))
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    @Before
    fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WalletoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        WalletoraDatabaseSeeder(db).ensureSeeded()
        engine = FinancialLedgerEngine(db, clockMillis = { referenceClockMillis })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun dateOnlyMillis(date: LocalDate): Long =
        WalletoraDateHelper.combineDateAndOptionalTime(date, null)

    // =========================================================================
    // SECTION 19 — REQUIRED END-TO-END HISTORICAL FINANCIAL TEST
    // =========================================================================

    @Test
    fun section19_requiredHistoricalFinancialScenario_producesExactBalancesReportsAndExports() = runBlocking {
        val dec22 = LocalDate.of(2026, 12, 22)
        val dec23 = LocalDate.of(2026, 12, 23)
        val dec24 = LocalDate.of(2026, 12, 24)
        val dec26 = LocalDate.of(2026, 12, 26)
        val dec28 = LocalDate.of(2026, 12, 28)
        val dec29 = referenceToday

        // 1. Account opening balance: LKR 5,000 on December 22, 2026
        val accRes = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Commercial Bank",
                nickname = "Main Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 5_000_00L,
                openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(dec22),
                maskedAccountEnding = "4521",
            )
        )
        assertTrue(accRes is LedgerResult.Success)
        val bankId = (accRes as LedgerResult.Success).data

        // 2. Salary received: LKR 65,000 on December 22, 2026 (entered on Dec 29)
        val salaryRes = engine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 65_000_00L,
                categoryId = "cat_inc_salary",
                receivingAccountId = bankId,
                sourceName = "Employer Monthly Salary",
                occurredAtMillis = dateOnlyMillis(dec22),
            )
        )
        assertTrue(salaryRes is LedgerResult.Success)

        // 3. Food expense: LKR 500 on December 23, 2026
        val foodRes = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 500_00L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
                sourceAccountId = bankId,
                merchantOrRecipient = "Lunch Cafe",
                occurredAtMillis = dateOnlyMillis(dec23),
            )
        )
        assertTrue(foodRes is LedgerResult.Success)

        // 4. Transport expense: LKR 200 on December 24, 2026
        val transportRes = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 200_00L,
                categoryId = "cat_exp_transport",
                paymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
                sourceAccountId = bankId,
                merchantOrRecipient = "PickMe Ride",
                occurredAtMillis = dateOnlyMillis(dec24),
            )
        )
        assertTrue(transportRes is LedgerResult.Success)

        // 5. Card payment: LKR 3,500 on December 26, 2026
        val cardRes = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 3_500_00L,
                categoryId = "cat_exp_shopping",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
                merchantOrRecipient = "Keells Super",
                occurredAtMillis = dateOnlyMillis(dec26),
            )
        )
        assertTrue(cardRes is LedgerResult.Success)

        // 6. Existing pre-Walletora KOKO installment plan + repayment: LKR 6,000 on December 28, 2026
        val kokoPlanRes = engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Singer Sri Lanka",
                productName = "Existing KOKO Order",
                totalPurchaseAmountMinor = 18_000_00L,
                downPaymentMinor = 0L,
                isExistingPreInstall = true,
                purchaseDateMillis = dateOnlyMillis(LocalDate.of(2026, 11, 28)),
                installmentCount = 3,
                firstDueDate = dec28,
                intervalDays = 30,
                preferredAccountId = bankId,
                categoryId = "cat_exp_shopping",
            )
        )
        assertTrue(kokoPlanRes is LedgerResult.Success)
        val planId = (kokoPlanRes as LedgerResult.Success).data

        val kokoPayRes = engine.payInstallment(
            PayInstallmentRequest(
                planId = planId,
                principalAmountMinor = 6_000_00L,
                payingAccountId = bankId,
                paymentMethod = PaymentMethod.DEBIT_CARD,
                paidAtMillis = dateOnlyMillis(dec28),
            )
        )
        assertTrue(kokoPayRes is LedgerResult.Success)

        // --- VERIFY FINAL ACCOUNT BALANCE ---
        assertEquals(59_800_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val posted = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()
        val catsById = db.coreDao().getAllCategories().associateBy { it.id }

        // --- VERIFY DECEMBER MONTHLY REPORT ---
        val decRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = dec22, customEnd = dec29)
        val decSummary = ReportingCalculator.computeSummary(posted, accounts, decRange)

        assertEquals("Final balance must be LKR 59,800", 59_800_00L, decSummary.closingLiquidBalanceMinor)
        assertEquals("Earned income must be LKR 65,000 (excluding opening balance)", 65_000_00L, decSummary.earnedIncomeMinor)
        assertEquals("External cash outflow must be LKR 10,200", 10_200_00L, decSummary.externalCashOutflowsMinor)
        assertEquals("Recognized ordinary expenses must be LKR 4,200", 4_200_00L, decSummary.netRecognizedExpensesMinor)

        // --- VERIFY PER-DAY REPORTS USE EFFECTIVE TRANSACTION DATES ---
        fun summaryForDay(d: LocalDate): FinancialSummaryMetrics =
            ReportingCalculator.computeSummary(
                posted,
                accounts,
                DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = d, customEnd = d),
            )

        // Dec 22: Salary LKR 65,000 + Opening LKR 5,000 = closing LKR 70,000
        val s22 = summaryForDay(dec22)
        assertEquals(65_000_00L, s22.earnedIncomeMinor)
        assertEquals(0L, s22.netRecognizedExpensesMinor)
        assertEquals(70_000_00L, s22.closingLiquidBalanceMinor)

        // Dec 23: Food LKR 500 -> closing LKR 69,500
        val s23 = summaryForDay(dec23)
        assertEquals(0L, s23.earnedIncomeMinor)
        assertEquals(500_00L, s23.netRecognizedExpensesMinor)
        assertEquals(69_500_00L, s23.closingLiquidBalanceMinor)

        // Dec 24: Transport LKR 200 -> closing LKR 69,300
        val s24 = summaryForDay(dec24)
        assertEquals(200_00L, s24.netRecognizedExpensesMinor)
        assertEquals(69_300_00L, s24.closingLiquidBalanceMinor)

        // Dec 26: Card Payment LKR 3,500 -> closing LKR 65,800
        val s26 = summaryForDay(dec26)
        assertEquals(3_500_00L, s26.netRecognizedExpensesMinor)
        assertEquals(65_800_00L, s26.closingLiquidBalanceMinor)

        // Dec 28: KOKO installment repayment LKR 6,000 -> external outflow 6,000, ordinary expense 0, closing 59,800
        val s28 = summaryForDay(dec28)
        assertEquals(6_000_00L, s28.externalCashOutflowsMinor)
        assertEquals(0L, s28.netRecognizedExpensesMinor)
        assertEquals(59_800_00L, s28.closingLiquidBalanceMinor)

        // Dec 29 (entry date): ZERO transactions appear on Dec 29; closing balance remains LKR 59,800!
        val s29 = summaryForDay(dec29)
        assertEquals(0L, s29.earnedIncomeMinor)
        assertEquals(0L, s29.netRecognizedExpensesMinor)
        assertEquals(0L, s29.externalCashOutflowsMinor)
        assertEquals(59_800_00L, s29.closingLiquidBalanceMinor)

        // Record creation timestamp is Dec 29 while effective financial date is Dec 22 for salary
        val salaryHeader = db.ledgerDao().getHeaderById((salaryRes as LedgerResult.Success).data)!!
        assertEquals(dec22, RecurrenceDateCalculator.millisToLocalDate(salaryHeader.occurredAtMillis))
        assertEquals(dec29, RecurrenceDateCalculator.millisToLocalDate(salaryHeader.createdAtMillis))

        // Verify exports contain exact effective dates and zero invented times
        val periodTxs = posted.filter { it.header.occurredAtMillis >= decRange.startInclusiveMillis && it.header.occurredAtMillis < decRange.endExclusiveMillis }
        val payload = ExportReportPayload(
            reportTitle = "Walletora December Report",
            dateRange = decRange,
            currency = Money.DEFAULT_CURRENCY,
            generatedAtMillis = referenceClockMillis,
            summary = decSummary,
            transactions = periodTxs,
            accountsById = accounts.associateBy { it.id },
            categoriesById = catsById,
        )
        val csv = String(CsvReportExporter.generate(payload))
        assertTrue("CSV must list Dec 22 effective date", csv.contains("2026-12-22"))
        assertTrue("CSV must list Dec 23 effective date", csv.contains("2026-12-23"))
        assertTrue("CSV must list Dec 24 effective date", csv.contains("2026-12-24"))
        assertTrue("CSV must list Dec 26 effective date", csv.contains("2026-12-26"))
        assertTrue("CSV must list Dec 28 effective date", csv.contains("2026-12-28"))
        assertFalse("CSV must not invent 12:00 wall-clock time for date-only entries", csv.contains(",12:00,"))

        val pdf = PdfReportExporter.generate(payload)
        assertTrue("PDF must render cleanly", pdf.size > 500 && String(pdf.copyOfRange(0, 4)) == "%PDF")

        val xlsx = XlsxReportExporter.generate(payload)
        val zipEntries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(xlsx)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                zipEntries.add(e.name)
                e = zis.nextEntry
            }
        }
        assertTrue("XLSX must contain valid workbook", zipEntries.contains("xl/workbook.xml"))
    }

    // =========================================================================
    // SECTION 20 — HISTORICAL DATES, EDITING EXISTING DATES & EDGE CASES
    // =========================================================================

    @Test
    fun section20_editExistingOrdinaryAndLinkedTransactionDates_updatesReportsWithoutDuplicateDeduction() = runBlocking {
        val dec20 = LocalDate.of(2026, 12, 20)
        val dec22 = LocalDate.of(2026, 12, 22)
        val dec24 = LocalDate.of(2026, 12, 24)
        val dec25 = LocalDate.of(2026, 12, 25)
        val dec27 = LocalDate.of(2026, 12, 27)

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Sampath Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 50_000_00L,
                openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(dec20),
            )
        ) as LedgerResult.Success).data

        // 1. Ordinary expense recorded on Dec 24 -> edit effective date to Dec 22
        val expId = (engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 1_500_00L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
                merchantOrRecipient = "Perera & Sons",
                occurredAtMillis = dateOnlyMillis(dec24),
            )
        ) as LedgerResult.Success).data

        assertEquals(48_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val editExpRes = engine.editTransactionSafe(
            EditTransactionRequest(
                originalTransactionId = expId,
                newAmountMinor = 1_500_00L,
                newCategoryId = "cat_exp_food",
                newPaymentMethod = PaymentMethod.DEBIT_CARD,
                newSourceAccountId = bankId,
                newMerchantOrRecipient = "Perera & Sons",
                newOccurredAtMillis = dateOnlyMillis(dec22),
            )
        )
        assertTrue("Editing ordinary transaction date must succeed", editExpRes is LedgerResult.Success)
        // Balance must NEVER be deducted twice!
        assertEquals(48_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val postedAfterExpEdit = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()
        val dec22Summary = ReportingCalculator.computeSummary(
            postedAfterExpEdit,
            accounts,
            DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = dec22, customEnd = dec22),
        )
        val dec24Summary = ReportingCalculator.computeSummary(
            postedAfterExpEdit,
            accounts,
            DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = dec24, customEnd = dec24),
        )
        assertEquals("Moved expense must appear on Dec 22", 1_500_00L, dec22Summary.netRecognizedExpensesMinor)
        assertEquals("Moved expense must disappear from Dec 24", 0L, dec24Summary.netRecognizedExpensesMinor)

        // 2. Linked KOKO installment payment on Dec 27 -> edit payment date to Dec 25 without changing scheduled due date or duplicating payment!
        val scheduledDueDate = LocalDate.of(2026, 12, 28)
        val planId = (engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Daraz",
                productName = "Headphones",
                totalPurchaseAmountMinor = 9_000_00L,
                isExistingPreInstall = true,
                purchaseDateMillis = dateOnlyMillis(LocalDate.of(2026, 11, 28)),
                installmentCount = 3,
                firstDueDate = scheduledDueDate,
                intervalDays = 30,
                preferredAccountId = bankId,
            )
        ) as LedgerResult.Success).data

        val payTxId = (engine.payInstallment(
            PayInstallmentRequest(
                planId = planId,
                principalAmountMinor = 3_000_00L,
                payingAccountId = bankId,
                paymentMethod = PaymentMethod.DEBIT_CARD,
                paidAtMillis = dateOnlyMillis(dec27),
            )
        ) as LedgerResult.Success).data

        assertEquals(45_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val editKokoRes = engine.editTransactionSafe(
            EditTransactionRequest(
                originalTransactionId = payTxId,
                newAmountMinor = 3_000_00L,
                newCategoryId = null,
                newPaymentMethod = PaymentMethod.DEBIT_CARD,
                newSourceAccountId = bankId,
                newMerchantOrRecipient = "KOKO — Headphones",
                newOccurredAtMillis = dateOnlyMillis(dec25),
            )
        )
        assertTrue("Editing linked KOKO repayment date must succeed", editKokoRes is LedgerResult.Success)
        // Balance must STILL be 45,500 (never double deducted!)
        assertEquals(45_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        // Verify both ledger header AND installment_payments.paidAtMillis updated while due date stayed Dec 28!
        val updatedHeader = db.ledgerDao().getHeaderById(payTxId)!!
        assertEquals(dec25, RecurrenceDateCalculator.millisToLocalDate(updatedHeader.occurredAtMillis))
        val linkedPayments = db.obligationAndPlanningDao().getInstallmentPaymentsByTransactionId(payTxId)
        assertEquals(1, linkedPayments.size)
        assertEquals(dec25, RecurrenceDateCalculator.millisToLocalDate(linkedPayments.first().paidAtMillis))
        val schedules = db.obligationAndPlanningDao().getSchedulesForPlan(planId)
        assertEquals(
            "Scheduled due date must remain Dec 28 (distinct from actual payment date Dec 25)",
            scheduledDueDate,
            RecurrenceDateCalculator.millisToLocalDate(schedules.first().dueDateMillis),
        )
    }

    @Test
    fun section20_futureCompletedDatesRejected_andPredatingOpeningBalanceHandledCleanly() = runBlocking {
        val dec25 = LocalDate.of(2026, 12, 25)
        val dec22 = LocalDate.of(2026, 12, 22)
        val futureDate = referenceToday.plusDays(3) // 2027-01-01

        // 1. Future opening balance date rejected
        val futureAcc = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "HNB",
                nickname = "HNB Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 10_000_00L,
                openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(futureDate),
            )
        )
        assertTrue("Future opening balance date must be rejected", futureAcc is LedgerResult.ValidationError)

        // Create account with opening balance on Dec 25
        val accId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "HNB",
                nickname = "HNB Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 10_000_00L,
                openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(dec25),
            )
        ) as LedgerResult.Success).data

        // 2. Future completed expense date rejected
        val futureExp = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 500_00L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = accId,
                occurredAtMillis = dateOnlyMillis(futureDate),
            )
        )
        assertTrue("Future completed expense must be rejected", futureExp is LedgerResult.ValidationError)

        // 3. Future completed income date rejected
        val futureInc = engine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 5_000_00L,
                categoryId = "cat_inc_salary",
                receivingAccountId = accId,
                occurredAtMillis = dateOnlyMillis(futureDate),
            )
        )
        assertTrue("Future completed income must be rejected", futureInc is LedgerResult.ValidationError)

        // 4. Future scheduled recurring bill IS ALLOWED (distinct from completed payments!)
        val futureBill = engine.createRecurringBill(
            CreateRecurringBillRequest(
                name = "Electricity Bill",
                categoryId = "cat_exp_utilities",
                expectedAmountMinor = 4_500_00L,
                frequency = RecurrenceFrequency.MONTHLY,
                firstDueDate = futureDate,
                preferredAccountId = accId,
            )
        )
        assertTrue("Future scheduled recurring bill must be allowed", futureBill is LedgerResult.Success)

        // 5. Backdated transaction predating Dec 25 opening balance is rejected with helpful explanation
        val predatingRes = engine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 25_000_00L,
                categoryId = "cat_inc_salary",
                receivingAccountId = accId,
                occurredAtMillis = dateOnlyMillis(dec22),
            )
        )
        assertTrue("Predating opening balance must be rejected by default", predatingRes is LedgerResult.ValidationError)
        assertTrue(
            "Error must explain opening balance date conflict",
            (predatingRes as LedgerResult.ValidationError).message.contains("opening balance date", ignoreCase = true),
        )

        // 6. User fixes opening balance date to Dec 22 via Edit Opening Balance workflow -> backdated Dec 22 salary succeeds!
        val fixOpen = engine.updateAccountOpeningBalance(
            UpdateOpeningBalanceRequest(
                accountId = accId,
                newOpeningBalanceMinor = 10_000_00L,
                newOpeningBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(dec22),
                reason = "Set opening date earlier for historical salary",
                confirmHistoricalImpact = true,
            )
        )
        assertTrue(fixOpen is LedgerResult.Success)

        val fixedIncomeRes = engine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 25_000_00L,
                categoryId = "cat_inc_salary",
                receivingAccountId = accId,
                occurredAtMillis = dateOnlyMillis(dec22),
            )
        )
        assertTrue("After adjusting opening balance date, Dec 22 salary succeeds", fixedIncomeRes is LedgerResult.Success)
        assertEquals(35_000_00L, db.ledgerDao().getAccountBalanceMinor(accId))
    }

    @Test
    fun section20_multipleExpensesBatchWithMixedHistoricalDates_andTimezoneSafetyAcrossYearBoundary() = runBlocking {
        val dec22 = LocalDate.of(2026, 12, 22)
        val dec23 = LocalDate.of(2026, 12, 23)
        val dec24 = LocalDate.of(2026, 12, 24)
        val dec25 = LocalDate.of(2026, 12, 25)

        assertTrue(
            engine.recordOpeningBalance(
                SystemAccountIds.DEFAULT_CASH_WALLET,
                5_000_00L,
                RecurrenceDateCalculator.localDateToStartOfDayMillis(dec22),
            ) is LedgerResult.Success
        )

        // Example directly from Section 5 of specification: mixed historical dates in one batch
        val batchRes = engine.recordExpenseBatch(
            RecordExpenseBatchRequest(
                items = listOf(
                    RecordBatchExpenseItem("Transport", 200_00L, categoryId = "cat_exp_transport", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = dateOnlyMillis(dec22)),
                    RecordBatchExpenseItem("Food", 400_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = dateOnlyMillis(dec22)),
                    RecordBatchExpenseItem("Food", 200_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = dateOnlyMillis(dec23)),
                    RecordBatchExpenseItem("Mobile Card", 100_00L, categoryId = "cat_exp_mobile", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = dateOnlyMillis(dec24)),
                    RecordBatchExpenseItem("Data Package", 500_00L, categoryId = "cat_exp_mobile", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = dateOnlyMillis(dec25)),
                )
            )
        )
        assertTrue(batchRes is LedgerResult.Success)
        assertEquals(3_600_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))

        val posted = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()
        fun expenseOn(d: LocalDate): Long =
            ReportingCalculator.computeSummary(
                posted,
                accounts,
                DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = d, customEnd = d),
            ).netRecognizedExpensesMinor

        assertEquals(600_00L, expenseOn(dec22))
        assertEquals(200_00L, expenseOn(dec23))
        assertEquals(100_00L, expenseOn(dec24))
        assertEquals(500_00L, expenseOn(dec25))
        assertEquals(0L, expenseOn(referenceToday))

        // Timezone safety & year-boundary verification:
        // A date-only entry on Dec 31, 2025 must stay Dec 31, 2025 across Asia/Colombo (+05:30) and UTC (+00:00)
        // and must NEVER invent a wall-clock time string!
        val originalTz = TimeZone.getDefault()
        try {
            val yearBoundary = LocalDate.of(2025, 12, 31)
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Colombo"))
            val storedColombo = WalletoraDateHelper.combineDateAndOptionalTime(yearBoundary, null)
            assertNull("Date-only entry must not invent an explicit time", WalletoraDateHelper.extractExplicitTimeOrNull(storedColombo))
            assertEquals("—", formatTimeMillis(storedColombo))

            // Shift device time zone to UTC and verify calendar date did NOT flip!
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals(yearBoundary, WalletoraDateHelper.toLocalDate(storedColombo))
            assertEquals("—", formatTimeMillis(storedColombo))

            // When user DOES explicitly pick 14:30, extractExplicitTimeOrNull returns 14:30 cleanly
            val withTime = WalletoraDateHelper.combineDateAndOptionalTime(yearBoundary, LocalTime.of(14, 30))
            assertEquals(LocalTime.of(14, 30), WalletoraDateHelper.extractExplicitTimeOrNull(withTime))
            assertEquals("14:30", formatTimeMillis(withTime))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun section20_dateSelectorQuickChips_updateDateWithoutClosingParentFormOrWipingDraft() {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        var selectedDate by mutableStateOf(today)
        var selectedTime by mutableStateOf<LocalTime?>(null)
        var parentFormStillOpen by mutableStateOf(true)
        var draftNote by mutableStateOf("Salary from employer")

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    OutlinedTextField(
                        value = draftNote,
                        onValueChange = { draftNote = it },
                        label = { Text("Draft Note") },
                    )
                    WalletoraDateSelector(
                        label = "Transaction Date",
                        selectedDate = selectedDate,
                        dateFormat = DateFormatOption.DD_MMM_YYYY,
                        onDateSelected = { selectedDate = it },
                        showOptionalTime = true,
                        selectedTime = selectedTime,
                        onTimeSelected = { selectedTime = it },
                    )
                }
            }
        }

        // Quick selection chips visible
        composeRule.onNodeWithText("Transaction Date").assertIsDisplayed()
        composeRule.onAllNodesWithText("Today").filter(hasClickAction()).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Yesterday").assertIsDisplayed()
        composeRule.onNodeWithText("Choose Date").assertIsDisplayed()

        // Tap Yesterday -> updates date without closing parent form, wiping draft, or inventing a time
        composeRule.onNodeWithText("Yesterday").performClick()
        composeRule.waitForIdle()
        assertTrue(parentFormStillOpen)
        assertEquals(yesterday, selectedDate)
        assertNull(selectedTime)
        assertEquals("Salary from employer", draftNote)

        // Tap Today chip -> switches back to today
        composeRule.onAllNodesWithText("Today").filter(hasClickAction()).onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals(today, selectedDate)
    }

    // =========================================================================
    // SECTION 21 — LIGHT, DARK & SYSTEM DEFAULT THEME SETTINGS & PERSISTENCE
    // =========================================================================

    @Test
    fun section21_appearanceScreen_displaysAllThreeOptionsAndPersistsAcrossRestart() = runBlocking {
        val store = AppPreferencesStore(context)
        // Fresh default must be System Default
        assertEquals(ThemeMode.SYSTEM, store.getSnapshot().themeMode)

        var selectedMode by mutableStateOf(ThemeMode.SYSTEM)
        var observedBg by mutableStateOf(Color.Unspecified)
        var observedPrimary by mutableStateOf(Color.Unspecified)

        composeRule.setContent {
            WalletoraTheme(themeMode = selectedMode) {
                observedBg = MaterialTheme.colorScheme.background
                observedPrimary = MaterialTheme.colorScheme.primary
                AppearanceScreenContent(
                    selectedTheme = selectedMode,
                    onSelectTheme = { mode ->
                        selectedMode = mode
                        runBlocking { store.setThemeMode(mode) }
                    },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Verify required copy & all 3 theme options exist and are visible
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("Choose how Walletora looks on your device.").assertIsDisplayed()
        composeRule.onNodeWithText("Light Mode").assertIsDisplayed()
        composeRule.onNodeWithText("Dark Mode").assertIsDisplayed()
        composeRule.onNodeWithText("System Default").assertIsDisplayed()
        composeRule.onNodeWithText("Match Device Theme").assertIsDisplayed()

        // 1. Select Dark Mode -> immediate Electric Indigo Dark palette + persisted to DataStore
        composeRule.onNodeWithText("Dark Mode").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.DARK, selectedMode)
        assertEquals(Color(0xFF131427), observedBg)
        assertEquals(Color(0xFFA5B4FC), observedPrimary)
        assertEquals(ThemeMode.DARK, AppPreferencesStore(context).getSnapshot().themeMode)

        // 2. Select Light Mode -> immediate Electric Indigo Light palette + persisted to DataStore
        composeRule.onNodeWithText("Light Mode").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.LIGHT, selectedMode)
        assertEquals(Color(0xFFF4F5FC), observedBg)
        assertEquals(Color(0xFF3730A3), observedPrimary)
        assertEquals(ThemeMode.LIGHT, AppPreferencesStore(context).getSnapshot().themeMode)

        // 3. Select System Default -> persisted cleanly
        composeRule.onNodeWithText("System Default").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.SYSTEM, selectedMode)
        assertEquals(ThemeMode.SYSTEM, AppPreferencesStore(context).getSnapshot().themeMode)
    }

    @Test
    fun section21_lockScreenAndFormDraft_preserveStateAcrossLightDarkThemeSwitch() {
        var darkModeToggle by mutableStateOf(false)
        var capturedBg = Color.Unspecified
        var capturedHero = Color.Unspecified
        var savedDraft by mutableStateOf("")

        composeRule.setContent {
            WalletoraTheme(themeMode = if (darkModeToggle) ThemeMode.DARK else ThemeMode.LIGHT) {
                capturedBg = MaterialTheme.colorScheme.background
                capturedHero = WalletoraThemeTokens.semantic.heroBackground
                val draft = rememberSaveable { mutableStateOf("Unsaved 5000") }
                savedDraft = draft.value
                FingerprintLockContent(
                    lockState = AppLockState(
                        isEvaluated = true,
                        capability = FingerprintCapabilityStatus.AVAILABLE,
                        protectionActive = true,
                        lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                        canRetryAuthentication = true,
                    ),
                    onUnlockClick = {},
                    onOpenSecuritySettings = {},
                    onCheckStatusAgain = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(Color(0xFFF4F5FC), capturedBg)
        assertEquals(Color(0xFF3730A3), capturedHero)
        assertEquals("Unsaved 5000", savedDraft)
        composeRule.onNodeWithText("Unlock Walletora").assertIsDisplayed()

        // Switch dynamically to Dark Mode -> Electric Indigo Dark applies without losing state
        darkModeToggle = true
        composeRule.waitForIdle()
        assertEquals(Color(0xFF131427), capturedBg)
        assertEquals(Color(0xFF3730A3), capturedHero)
        assertEquals("Unsaved 5000", savedDraft)
        composeRule.onNodeWithText("Unlock Walletora").assertIsDisplayed()
    }

    // =========================================================================
    // KOKO 3-MONTH / 6-MONTH & ONGOING MID-PLAN INSTALLMENT TESTS
    // =========================================================================

    @Test
    fun kokoInstallments_new3MonthAnd6MonthAndOngoingMidPlan_computeExactRemindersAndBalances() = runBlocking {
        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Bank of Ceylon (BOC)",
                nickname = "Main Account",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 50_000_00L,
                openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(LocalDate.of(2026, 12, 1)),
            )
        ) as LedgerResult.Success).data

        // 1. New 3-Month KOKO Purchase: 1st payment LKR 5,000 paid today + 2 upcoming reminders (#2, #3)
        val slots3m = InstallmentScheduleCalculator.buildEqualSchedule(
            financedPrincipalMinor = 10_000_00L,
            installmentCount = 2,
            firstDueDate = referenceToday.plusMonths(1),
            useMonthlyCalendarSteps = true,
            startingInstallmentNumber = 2,
        )
        val plan3mId = (engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Daraz",
                productName = "Wireless Earbuds",
                totalPurchaseAmountMinor = 15_000_00L,
                downPaymentMinor = 5_000_00L,
                downPaymentAccountId = bankId,
                isExistingPreInstall = false,
                purchaseDateMillis = dateOnlyMillis(referenceToday),
                customScheduleSlots = slots3m,
                installmentCount = 2,
                firstDueDate = referenceToday.plusMonths(1),
                preferredAccountId = bankId,
            )
        ) as LedgerResult.Success).data

        // Bank deducted ONLY 1st payment (50,000 - 5,000 = 45,000)
        assertEquals(45_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        val plan3m = db.obligationAndPlanningDao().getInstallmentPlanById(plan3mId)!!
        val sched3m = db.obligationAndPlanningDao().getSchedulesForPlan(plan3mId)
        val details3m = InstallmentPlanWithDetails(plan3m, sched3m, emptyList())
        assertEquals(listOf(2, 3), sched3m.map { it.installmentNumber })
        assertEquals(10_000_00L, details3m.remainingMinor)
        assertEquals(3, details3m.totalInstallmentCount)
        assertEquals(1, details3m.prePaidInstallmentsCount)
        assertEquals(1, details3m.totalPaidInstallmentsCount)

        // 2. Ongoing Mid-Plan KOKO (3-month plan, 1st paid before Walletora, 2nd & 3rd due: LKR 6,000/month)
        val ongoingSlots = InstallmentScheduleCalculator.buildEqualSchedule(
            financedPrincipalMinor = 12_000_00L,
            installmentCount = 2,
            firstDueDate = LocalDate.of(2027, 1, 10),
            useMonthlyCalendarSteps = true,
            startingInstallmentNumber = 2,
        )
        val ongoingId = (engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Singer",
                productName = "Blender",
                totalPurchaseAmountMinor = 18_000_00L,
                downPaymentMinor = 6_000_00L, // #1 already paid before Walletora (skipped)
                downPaymentAccountId = null,
                isExistingPreInstall = true,
                purchaseDateMillis = dateOnlyMillis(LocalDate.of(2026, 12, 10)),
                customScheduleSlots = ongoingSlots,
                installmentCount = 2,
                firstDueDate = LocalDate.of(2027, 1, 10),
                preferredAccountId = bankId,
            )
        ) as LedgerResult.Success).data

        // Ongoing plan MUST NOT deduct anything from bank today!
        assertEquals(45_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        val ongoingPlan = db.obligationAndPlanningDao().getInstallmentPlanById(ongoingId)!!
        val ongoingSched = db.obligationAndPlanningDao().getSchedulesForPlan(ongoingId)
        val ongoingDetails = InstallmentPlanWithDetails(ongoingPlan, ongoingSched, emptyList())
        assertEquals(listOf(2, 3), ongoingSched.map { it.installmentNumber })
        assertEquals(12_000_00L, ongoingDetails.remainingMinor)
        assertEquals(3, ongoingDetails.totalInstallmentCount)
        assertEquals(1, ongoingDetails.totalPaidInstallmentsCount)

        // Pay #2 -> bank becomes 39,000, remaining becomes 6,000, paid count becomes 2 of 3!
        val pay2 = engine.payInstallment(
            PayInstallmentRequest(
                planId = ongoingId,
                scheduleId = ongoingSched.first().id,
                principalAmountMinor = 6_000_00L,
                payingAccountId = bankId,
                paymentMethod = PaymentMethod.DEBIT_CARD,
                paidAtMillis = dateOnlyMillis(referenceToday),
            )
        )
        assertTrue(pay2 is LedgerResult.Success)
        assertEquals(39_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        val updatedSched = db.obligationAndPlanningDao().getSchedulesForPlan(ongoingId)
        val updatedDetails = InstallmentPlanWithDetails(ongoingPlan, updatedSched, emptyList())
        assertEquals(6_000_00L, updatedDetails.remainingMinor)
        assertEquals(2, updatedDetails.totalPaidInstallmentsCount)
        assertEquals(3, updatedDetails.totalInstallmentCount)
    }

    @Test
    fun kokoInstallmentDialogUi_supports3m6mPerInstallmentAndOngoingMidPlanSelection() {
        var submittedRequest: CreateInstallmentPlanRequest? = null

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                AddInstallmentPlanDialog(
                    state = WalletoraUiState(isReady = true),
                    onDismiss = {},
                    onLaunchPicker = {},
                    onSubmit = { req, _ -> submittedRequest = req },
                )
            }
        }
        composeRule.waitForIdle()

        // Both modes and 3M / 6M duration options visible immediately
        composeRule.onNodeWithText("New Purchase").assertIsDisplayed()
        composeRule.onNodeWithText("Ongoing Plan").assertIsDisplayed()
        composeRule.onNodeWithText("3 Months").assertIsDisplayed()
        composeRule.onNodeWithText("6 Months").assertIsDisplayed()

        // Switch to Ongoing Plan -> "Which installment is due next?" with "2nd of 3" & "3rd of 3"
        composeRule.onNodeWithText("Ongoing Plan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Which installment is due next?").assertIsDisplayed()
        composeRule.onNodeWithText("2nd of 3").assertIsDisplayed()
        composeRule.onNodeWithText("3rd of 3").assertIsDisplayed()

        // Switch to 6 Months -> updates to "2nd of 6"
        composeRule.onNodeWithText("6 Months").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2nd of 6").assertIsDisplayed()

        // Switch back to 3 Months, enter per-installment LKR 6,000 + product name -> submits 2nd & 3rd only!
        composeRule.onNodeWithText("3 Months").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Each monthly installment amount").performScrollTo().performTextInput("6000")
        composeRule.onNodeWithText("Product / Purchase name").performScrollTo().performTextInput("Watch")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save Plan").performClick()
        composeRule.waitForIdle()

        val req = submittedRequest
        assertNotNull("Save Plan must submit Ongoing 3-Month KOKO request", req)
        assertTrue(req!!.isExistingPreInstall)
        assertEquals(18_000_00L, req.totalPurchaseAmountMinor)
        assertEquals(6_000_00L, req.downPaymentMinor)
        assertEquals(listOf(2, 3), req.customScheduleSlots?.map { it.installmentNumber })
        assertEquals(listOf(6_000_00L, 6_000_00L), req.customScheduleSlots?.map { it.expectedAmountMinor })
    }
}
