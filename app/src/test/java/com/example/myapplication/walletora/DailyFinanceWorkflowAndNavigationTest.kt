package com.example.myapplication.walletora

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.data.local.entity.CardEntity
import com.example.myapplication.walletora.di.WalletoraAppContainer
import com.example.myapplication.walletora.domain.calculator.*
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.screens.*
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/**
 * Comprehensive verification suite for Walletora's Critical Bug Fixes & Daily Finance Workflows:
 * - Required Financial Test Cases A through J (Multiple Expenses, Mixed Payment Batch,
 *   Backdated Salary & Opening Balance Date, External Bank Transfer, ATM Withdrawal,
 *   Cash Deposit, Debit Card Purchase, KOKO Installment Payment, Atomic Batch Rollback,
 *   Duplicate Save Prevention & Undo All Batch)
 * - Room v1 -> v2 non-destructive schema migration test
 * - Real NavHost + WalletoraViewModel post-save auto-close navigation tests (confirming the
 *   off-main-thread popBackStack save-trap bug is permanently resolved across all forms)
 * - Redesigned Payments & Transfers conditional "Between Cash Wallets" visibility test
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = Application::class)
class DailyFinanceWorkflowAndNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: WalletoraDatabase
    private lateinit var engine: FinancialLedgerEngine

    @Before
    fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WalletoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        WalletoraDatabaseSeeder(db).ensureSeeded()
        engine = FinancialLedgerEngine(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // -------------------------------------------------------------------------
    // TEST A — MULTIPLE CASH EXPENSES
    // -------------------------------------------------------------------------
    @Test
    fun testA_multipleCashExpenses_recordsFiveIndependentTransactionsAndExactCategoryTotals() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(19, 30)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        assertTrue(engine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 5_000_00L, openMillis) is LedgerResult.Success)

        val batchRes = engine.recordExpenseBatch(
            RecordExpenseBatchRequest(
                items = listOf(
                    RecordBatchExpenseItem("Transport", 200_00L, categoryId = "cat_exp_transport", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Food", 400_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Food", 200_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Mobile Card", 100_00L, categoryId = "cat_exp_mobile", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Data Package", 500_00L, categoryId = "cat_exp_mobile", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                )
            )
        )
        assertTrue(batchRes is LedgerResult.Success)
        val batch = (batchRes as LedgerResult.Success).data
        assertEquals(5, batch.transactionIds.size)

        // Verify 5 independent transaction headers sharing the same batchId
        val batchHeaders = db.ledgerDao().getPostedHeadersByBatchId(batch.batchId)
        assertEquals(5, batchHeaders.size)
        assertEquals(3_600_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))

        val posted = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()
        val catsById = db.coreDao().getAllCategories().associateBy { it.id }
        val dayRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = day, customEnd = day)
        val summary = ReportingCalculator.computeSummary(posted, accounts, dayRange)
        val periodTxs = posted.filter { it.header.occurredAtMillis >= dayRange.startInclusiveMillis && it.header.occurredAtMillis < dayRange.endExclusiveMillis }
        val catBreakdown = ReportingCalculator.expenseByCategory(periodTxs, catsById).associateBy { it.categoryId }

        assertEquals(1_400_00L, summary.netRecognizedExpensesMinor)
        assertEquals(3_600_00L, summary.closingLiquidBalanceMinor)
        assertEquals(600_00L, catBreakdown["cat_exp_food"]?.amountMinor)
        assertEquals(2, catBreakdown["cat_exp_food"]?.transactionCount)
        assertEquals(600_00L, catBreakdown["cat_exp_mobile"]?.amountMinor)
        assertEquals(200_00L, catBreakdown["cat_exp_transport"]?.amountMinor)
    }

    // -------------------------------------------------------------------------
    // TEST B — MIXED EXPENSE BATCH
    // -------------------------------------------------------------------------
    @Test
    fun testB_mixedExpenseBatch_updatesCashAndBankIndependentlyWithExactMethodTotals() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(18, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Commercial Bank",
                nickname = "Main Bank",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 10_000_00L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data
        assertTrue(engine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 5_000_00L, openMillis) is LedgerResult.Success)

        val res = engine.recordExpenseBatch(
            RecordExpenseBatchRequest(
                items = listOf(
                    RecordBatchExpenseItem("Transport", 200_00L, categoryId = "cat_exp_transport", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Food", 400_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Shopping", 2_500_00L, categoryId = "cat_exp_shopping", paymentMethod = PaymentMethod.DEBIT_CARD, sourceAccountId = bankId, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Data Package", 500_00L, categoryId = "cat_exp_mobile", paymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER, sourceAccountId = bankId, occurredAtMillis = txMillis),
                )
            )
        )
        assertTrue(res is LedgerResult.Success)
        assertEquals(4, (res as LedgerResult.Success).data.transactionIds.size)

        assertEquals(4_400_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(7_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val posted = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()
        val dayRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = day, customEnd = day)
        val summary = ReportingCalculator.computeSummary(posted, accounts, dayRange)
        assertEquals(3_600_00L, summary.netRecognizedExpensesMinor)
        assertEquals(11_400_00L, summary.closingLiquidBalanceMinor)

        val periodTxs = posted.filter { it.header.occurredAtMillis >= dayRange.startInclusiveMillis && it.header.occurredAtMillis < dayRange.endExclusiveMillis }
        val byMethod = ReportingCalculator.expenseByPaymentMethod(periodTxs).associateBy { it.key }
        assertEquals(600_00L, byMethod[PaymentMethod.CASH.name]?.amountMinor)
        assertEquals(2_500_00L, byMethod[PaymentMethod.DEBIT_CARD.name]?.amountMinor)
        assertEquals(500_00L, byMethod[PaymentMethod.ONLINE_BANK_TRANSFER.name]?.amountMinor)
    }

    // -------------------------------------------------------------------------
    // TEST C — BACKDATED SALARY & OPENING BALANCE DATE
    // -------------------------------------------------------------------------
    @Test
    fun testC_backdatedSalary_assignsEffectiveDateAndExcludesOpeningBalanceFromEarnedIncome() = runBlocking {
        val dec22 = LocalDate.of(2026, 12, 22)
        val dec29 = LocalDate.of(2026, 12, 29)
        val dec29CreatedClock = dec29.atTime(LocalTime.of(16, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val dec22OpeningMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(dec22)
        val dec22SalaryMillis = dec22.atTime(LocalTime.of(9, 30)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val clockedEngine = FinancialLedgerEngine(db, clockMillis = { dec29CreatedClock })

        val bankId = (clockedEngine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Salary Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 15_000_00L,
                openingBalanceDateMillis = dec22OpeningMillis,
            )
        ) as LedgerResult.Success).data

        val salaryRes = clockedEngine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 65_000_00L,
                categoryId = "cat_inc_salary",
                receivingAccountId = bankId,
                sourceName = "Employer Monthly Salary",
                occurredAtMillis = dec22SalaryMillis,
            )
        )
        assertTrue(salaryRes is LedgerResult.Success)
        val salaryHeader = db.ledgerDao().getHeaderById((salaryRes as LedgerResult.Success).data)!!
        assertEquals(dec22SalaryMillis, salaryHeader.occurredAtMillis)
        assertEquals(dec29CreatedClock, salaryHeader.createdAtMillis)
        assertEquals(80_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        // Verify predating opening balance date (Dec 21) is rejected unless explicitly overridden
        val dec21Millis = dec22.minusDays(1).atTime(LocalTime.of(12, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val predatingErr = clockedEngine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 500_00L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
                occurredAtMillis = dec21Millis,
            )
        )
        assertTrue("Transaction predating opening balance date must be rejected by default", predatingErr is LedgerResult.ValidationError)

        val posted = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()

        val dec22Range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = dec22, customEnd = dec22)
        val dec22Summary = ReportingCalculator.computeSummary(posted, accounts, dec22Range)
        assertEquals(15_000_00L, dec22Summary.openingLiquidBalanceMinor)
        assertEquals(65_000_00L, dec22Summary.earnedIncomeMinor) // Opening balance NOT counted as earned income
        assertEquals(80_000_00L, dec22Summary.closingLiquidBalanceMinor)

        val dec29Range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = dec29, customEnd = dec29)
        val dec29Summary = ReportingCalculator.computeSummary(posted, accounts, dec29Range)
        assertEquals(0L, dec29Summary.earnedIncomeMinor) // Salary does NOT appear on creation date Dec 29
        assertEquals(80_000_00L, dec29Summary.openingLiquidBalanceMinor)
        assertEquals(80_000_00L, dec29Summary.closingLiquidBalanceMinor)
    }

    // -------------------------------------------------------------------------
    // TEST D — EXTERNAL BANK TRANSFER
    // -------------------------------------------------------------------------
    @Test
    fun testD_externalBankTransfer_deductsPrincipalPlusFeeAndRetainsRecipientDetails() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(14, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Bank of Ceylon (BOC)",
                nickname = "BOC Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 10_000_00L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data

        val res = engine.recordOnlineBankTransaction(
            RecordOnlineTransactionRequest(
                mode = OnlineTransferMode.EXTERNAL_EXPENSE,
                senderAccountId = bankId,
                senderName = "Shehan",
                receiverName = "Dialog Axiata",
                receiverBankName = "Hatton National Bank (HNB)",
                receiverAccountEnding = "7890",
                amountMinor = 2_000_00L,
                feeMinor = 25_00L,
                categoryId = "cat_exp_utilities",
                occurredAtMillis = txMillis,
                referenceNumber = "CEFTS-99812",
            )
        )
        assertTrue(res is LedgerResult.Success)
        val txId = (res as LedgerResult.Success).data
        assertEquals(7_975_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val header = db.ledgerDao().getHeaderById(txId)!!
        assertEquals("Dialog Axiata", header.merchantOrRecipient)
        assertEquals("Hatton National Bank (HNB)", header.receiverBankName)
        assertEquals("7890", header.receiverAccountEnding)

        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = day, customEnd = day)
        val summary = ReportingCalculator.computeSummary(
            db.ledgerDao().getAllPostedTransactionsWithPostings(),
            db.coreDao().getAllAccounts(),
            range,
        )
        assertEquals(2_025_00L, summary.netRecognizedExpensesMinor)
    }

    // -------------------------------------------------------------------------
    // TEST E — ATM WITHDRAWAL
    // -------------------------------------------------------------------------
    @Test
    fun testE_atmWithdrawal_movesMoneyToCashWalletWithZeroOrdinaryExpense() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(10, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Sampath",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 10_000_00L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data
        assertTrue(engine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 1_000_00L, openMillis) is LedgerResult.Success)

        val res = engine.recordInternalTransfer(
            RecordTransferRequest(
                transactionType = TransactionType.ATM_WITHDRAWAL,
                fromAccountId = bankId,
                toAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                amountMinor = 3_000_00L,
                occurredAtMillis = txMillis,
            )
        )
        assertTrue(res is LedgerResult.Success)
        assertEquals(7_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(4_000_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))

        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = day, customEnd = day)
        val summary = ReportingCalculator.computeSummary(
            db.ledgerDao().getAllPostedTransactionsWithPostings(),
            db.coreDao().getAllAccounts(),
            range,
        )
        assertEquals(11_000_00L, summary.closingLiquidBalanceMinor)
        assertEquals(0L, summary.netRecognizedExpensesMinor)
    }

    // -------------------------------------------------------------------------
    // TEST F — CASH DEPOSIT
    // -------------------------------------------------------------------------
    @Test
    fun testF_cashDeposit_movesCashIntoBankWithZeroIncomeOrExpense() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(11, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Sampath",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 7_000_00L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data
        assertTrue(engine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 4_000_00L, openMillis) is LedgerResult.Success)

        val res = engine.recordInternalTransfer(
            RecordTransferRequest(
                transactionType = TransactionType.CASH_DEPOSIT,
                fromAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                toAccountId = bankId,
                amountMinor = 2_000_00L,
                occurredAtMillis = txMillis,
            )
        )
        assertTrue(res is LedgerResult.Success)
        assertEquals(2_000_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(9_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = day, customEnd = day)
        val summary = ReportingCalculator.computeSummary(
            db.ledgerDao().getAllPostedTransactionsWithPostings(),
            db.coreDao().getAllAccounts(),
            range,
        )
        assertEquals(11_000_00L, summary.closingLiquidBalanceMinor)
        assertEquals(0L, summary.earnedIncomeMinor)
        assertEquals(0L, summary.netRecognizedExpensesMinor)
    }

    // -------------------------------------------------------------------------
    // TEST G — DEBIT CARD PURCHASE
    // -------------------------------------------------------------------------
    @Test
    fun testG_debitCardPurchase_deductsLinkedBankWithoutDuplicateCardBalanceOrExpense() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(15, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Commercial Bank",
                nickname = "Everyday Bank",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 9_000_00L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data

        val cardId = UUID.randomUUID().toString()
        db.coreDao().upsertCard(
            CardEntity(
                id = cardId,
                cardNickname = "ComBank Visa Debit",
                linkedAccountId = bankId,
                cardType = CardType.DEBIT,
                cardNetwork = "Visa",
                lastFourDigits = "4321",
                createdAtMillis = openMillis,
                updatedAtMillis = openMillis,
            )
        )

        val res = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 2_500_00L,
                categoryId = "cat_exp_shopping",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
                linkedCardId = cardId,
                merchantOrRecipient = "Odel",
                occurredAtMillis = txMillis,
            )
        )
        assertTrue(res is LedgerResult.Success)
        assertEquals(6_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = day, customEnd = day)
        val summary = ReportingCalculator.computeSummary(
            db.ledgerDao().getAllPostedTransactionsWithPostings(),
            db.coreDao().getAllAccounts(),
            range,
        )
        assertEquals(2_500_00L, summary.netRecognizedExpensesMinor)
        assertEquals(6_500_00L, summary.closingLiquidBalanceMinor) // Single unified bank balance, no duplicate card balance
    }

    // -------------------------------------------------------------------------
    // TEST H — KOKO INSTALLMENT PAYMENT
    // -------------------------------------------------------------------------
    @Test
    fun testH_kokoInstallmentPayment_reducesBankAndLiabilityWithoutDuplicatePurchaseExpense() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(13, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "HNB",
                nickname = "HNB Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 10_000_00L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data

        val planId = (engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Singer",
                productName = "Bluetooth Speaker",
                totalPurchaseAmountMinor = 12_000_00L,
                downPaymentMinor = 0L,
                installmentCount = 4,
                purchaseDateMillis = openMillis,
                firstDueDate = day,
                isExistingPreInstall = true,
                preferredAccountId = bankId,
            )
        ) as LedgerResult.Success).data

        val payRes = engine.payInstallment(
            PayInstallmentRequest(
                planId = planId,
                principalAmountMinor = 3_000_00L,
                payingAccountId = bankId,
                paidAtMillis = txMillis,
            )
        )
        assertTrue(payRes is LedgerResult.Success)
        assertEquals(7_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.CUSTOM, customStart = day, customEnd = day)
        val summary = ReportingCalculator.computeSummary(
            db.ledgerDao().getAllPostedTransactionsWithPostings(),
            db.coreDao().getAllAccounts(),
            range,
        )
        assertEquals(9_000_00L, summary.outstandingInstallmentsMinor)
        assertEquals(3_000_00L, summary.externalCashOutflowsMinor)
        assertEquals(0L, summary.netRecognizedExpensesMinor) // ZERO duplicate purchase expense!
    }

    // -------------------------------------------------------------------------
    // TEST I — BATCH SAVE FAILURE (ATOMIC ROLLBACK)
    // -------------------------------------------------------------------------
    @Test
    fun testI_batchSaveFailure_rollsBackCompletelyWithZeroPartialCommits() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(18, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        assertTrue(engine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 1_000_00L, openMillis) is LedgerResult.Success)
        val initialTxCount = db.ledgerDao().getAllPostedTransactionsWithPostings().size

        // Combined outflow 600 + 600 = 1,200 exceeds 1,000 available -> must fail atomically
        val overLimitRes = engine.recordExpenseBatch(
            RecordExpenseBatchRequest(
                items = listOf(
                    RecordBatchExpenseItem("Food 1", 600_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Food 2", 600_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                )
            )
        )
        assertTrue(overLimitRes is LedgerResult.ValidationError)
        assertEquals(1_000_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(initialTxCount, db.ledgerDao().getAllPostedTransactionsWithPostings().size)

        // Second item invalid (missing account) -> first valid item must NOT be committed either
        val badAccountRes = engine.recordExpenseBatch(
            RecordExpenseBatchRequest(
                items = listOf(
                    RecordBatchExpenseItem("Lunch", 300_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                    RecordBatchExpenseItem("Broken Row", 200_00L, categoryId = "cat_exp_other", paymentMethod = PaymentMethod.DEBIT_CARD, sourceAccountId = "non_existent_account", occurredAtMillis = txMillis),
                )
            )
        )
        assertTrue(badAccountRes is LedgerResult.ValidationError)
        assertEquals(1_000_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(initialTxCount, db.ledgerDao().getAllPostedTransactionsWithPostings().size)
    }

    // -------------------------------------------------------------------------
    // TEST J — DUPLICATE SAVE PREVENTION & UNDO ALL BATCH
    // -------------------------------------------------------------------------
    @Test
    fun testJ_duplicateSavePreventionAndAtomicUndoAllBatch() = runBlocking {
        val day = LocalDate.of(2026, 12, 29)
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(day.minusDays(1))
        val txMillis = day.atTime(LocalTime.of(18, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        // Duplicate zero-balance account creation with same idempotencyKey -> creates exactly 1 account
        val accKey = UUID.randomUUID().toString()
        val a1 = engine.createAccountWithOpeningBalance(
            CreateAccountRequest("BOC", "Zero Acc", AccountType.SAVINGS, openingBalanceMinor = 0L, idempotencyKey = accKey)
        ) as LedgerResult.Success
        val a2 = engine.createAccountWithOpeningBalance(
            CreateAccountRequest("BOC", "Zero Acc", AccountType.SAVINGS, openingBalanceMinor = 0L, idempotencyKey = accKey)
        ) as LedgerResult.Success
        assertEquals(a1.data, a2.data)
        assertTrue(a2.duplicateSkipped)

        assertTrue(engine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 5_000_00L, openMillis) is LedgerResult.Success)
        val batchReq = RecordExpenseBatchRequest(
            batchId = UUID.randomUUID().toString(),
            idempotencyKey = UUID.randomUUID().toString(),
            items = listOf(
                RecordBatchExpenseItem("Bus", 200_00L, categoryId = "cat_exp_transport", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
                RecordBatchExpenseItem("Tea", 150_00L, categoryId = "cat_exp_food", paymentMethod = PaymentMethod.CASH, sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET, occurredAtMillis = txMillis),
            ),
        )
        val firstBatch = engine.recordExpenseBatch(batchReq) as LedgerResult.Success
        val dupBatch = engine.recordExpenseBatch(batchReq) as LedgerResult.Success
        assertTrue(dupBatch.duplicateSkipped)
        assertEquals(firstBatch.data.transactionIds, dupBatch.data.transactionIds)
        assertEquals(4_650_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))

        // Undo All atomically reverses both entries and restores full 5,000 balance
        val undoRes = engine.voidExpenseBatch(firstBatch.data.batchId)
        assertTrue(undoRes is LedgerResult.Success)
        assertEquals(2, (undoRes as LedgerResult.Success).data)
        assertEquals(5_000_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
    }

    // -------------------------------------------------------------------------
    // ROOM v1 -> v2 NON-DESTRUCTIVE MIGRATION TEST
    // -------------------------------------------------------------------------
    @Test
    fun roomMigration_v1ToV2_preservesExistingAccountsTransactionsAndBalancesIntact() {
        val dbFile = File(System.getProperty("java.io.tmpdir"), "w_mig_${UUID.randomUUID().toString().take(8)}.db")
        try {
            // Create a genuine Room v1 schema SQLite database with pre-existing financial rows
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            rawDb.version = 1
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `user_profile` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `defaultCurrency` TEXT NOT NULL, `weekStartDayOfWeek` INTEGER NOT NULL, `onboardingCompleted` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `app_settings` (`id` TEXT NOT NULL, `themeMode` TEXT NOT NULL, `dateFormat` TEXT NOT NULL, `hideBalancesByDefault` INTEGER NOT NULL, `safeToSpendHorizonDays` INTEGER NOT NULL, `appLockEnabled` INTEGER NOT NULL, `biometricEnabled` INTEGER NOT NULL, `screenshotProtectionEnabled` INTEGER NOT NULL, `autoLockDuration` TEXT NOT NULL, `lastBackupAtMillis` INTEGER, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `bankName` TEXT NOT NULL, `nickname` TEXT NOT NULL, `accountType` TEXT NOT NULL, `accountGroup` TEXT NOT NULL, `currency` TEXT NOT NULL, `openingBalanceDateMillis` INTEGER NOT NULL, `maskedAccountEnding` TEXT, `colorHex` INTEGER NOT NULL, `notes` TEXT, `creditLimitMinor` INTEGER, `statementDayOfMonth` INTEGER, `paymentDueDayOfMonth` INTEGER, `manualStatementBalanceMinor` INTEGER, `manualMinimumPaymentMinor` INTEGER, `isDefaultCashWallet` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `isSystem` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `transaction_headers` (`id` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `transactionType` TEXT NOT NULL, `purpose` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `status` TEXT NOT NULL, `currency` TEXT NOT NULL, `displayAmountMinor` INTEGER NOT NULL, `occurredAtMillis` INTEGER NOT NULL, `merchantOrRecipient` TEXT, `senderName` TEXT, `receiverBankName` TEXT, `receiverAccountEnding` TEXT, `referenceNumber` TEXT, `notes` TEXT, `categoryId` TEXT, `linkedCardId` TEXT, `recipientId` TEXT, `relatedEntityType` TEXT, `relatedEntityId` TEXT, `reversesTransactionId` TEXT, `supersedesTransactionId` TEXT, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                INSERT INTO `transaction_headers` VALUES ('tx_legacy_1', 'key_legacy_1', 'EXPENSE', 'ORDINARY_EXPENSE', 'CASH', 'POSTED', 'LKR', 125000, 1700000000000, 'Legacy Cafe', NULL, NULL, NULL, NULL, 'Before v2', 'cat_exp_food', NULL, NULL, NULL, NULL, NULL, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            rawDb.close()

            // Execute MIGRATION_1_2 via SupportSQLiteDatabase
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbFile.absolutePath)
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                            WalletoraDatabase.MIGRATION_1_2.migrate(db)
                        }
                    })
                    .build()
            )
            val migratedDb = helper.writableDatabase
            migratedDb.query("SELECT id, displayAmountMinor, merchantOrRecipient, batchId FROM transaction_headers WHERE id = 'tx_legacy_1'").use { cursor ->
                assertTrue("Legacy v1 transaction row must survive migration intact", cursor.moveToFirst())
                assertEquals("tx_legacy_1", cursor.getString(0))
                assertEquals(125000L, cursor.getLong(1))
                assertEquals("Legacy Cafe", cursor.getString(2))
                assertTrue("Legacy v1 rows must default batchId to NULL", cursor.isNull(3))
            }
            // Verify index was created
            migratedDb.query("SELECT name FROM sqlite_master WHERE type='index' AND name='index_transaction_headers_batchId'").use { idxCursor ->
                assertTrue("index_transaction_headers_batchId must exist after MIGRATION_1_2", idxCursor.moveToFirst())
            }
            helper.close()
        } finally {
            dbFile.delete()
        }
    }

    // -------------------------------------------------------------------------
    // END-TO-END POST-SAVE NAVIGATION & AUTO-CLOSE UI VERIFICATION
    // -------------------------------------------------------------------------
    @Test
    fun postSaveNavigation_addAccountExpenseIncomeTransferCardAndMultipleExpenses_autoCloseCleanlyWithoutDiscardDialog() {
        val container = WalletoraAppContainer(context, inMemoryForTest = true)
        val vmStore = androidx.lifecycle.ViewModelStore()
        val viewModel = androidx.lifecycle.ViewModelProvider(
            vmStore,
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = WalletoraViewModel(container) as T
            }
        )[WalletoraViewModel::class.java]

        runBlocking {
            container.seeder.ensureSeeded()
            container.appLockManager.evaluateOnAppStart()
            val openMs = RecurrenceDateCalculator.localDateToStartOfDayMillis(LocalDate.now().minusDays(2))
            container.ledgerEngine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 25_000_00L, openMs)
            val bankAccId = (container.ledgerEngine.createAccountWithOpeningBalance(
                CreateAccountRequest(
                    bankName = "Sampath Bank",
                    nickname = "Test Savings",
                    accountType = AccountType.SAVINGS,
                    openingBalanceMinor = 50_000_00L,
                    openingBalanceDateMillis = openMs,
                )
            ) as LedgerResult.Success).data
            container.ledgerEngine.createInstallmentPlan(
                CreateInstallmentPlanRequest(
                    providerName = "KOKO",
                    merchantName = "Abans",
                    productName = "Monitor",
                    totalPurchaseAmountMinor = 12_000_00L,
                    downPaymentMinor = 0L,
                    installmentCount = 3,
                    purchaseDateMillis = openMs,
                    firstDueDate = LocalDate.now().plusDays(5),
                    isExistingPreInstall = true,
                    preferredAccountId = bankAccId,
                )
            )
        }

        var navigateAction by mutableStateOf<((String) -> Unit)?>(null)
        composeRule.setContent {
            val state by viewModel.uiState.collectAsState()
            val navController = rememberNavController()
            SideEffect { navigateAction = { route -> navController.navigate(route) } }
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                NavHost(navController = navController, startDestination = "home_dest") {
                    composable("home_dest") { Text("HOME_DESTINATION_MARKER") }
                    composable("add_account") {
                        AddAccountScreen("SAVINGS", state, viewModel, onBack = { navController.popBackStack() })
                    }
                    composable("add_expense_single") {
                        AddExpenseScreen(state, viewModel, initialMultipleMode = false, onBack = { navController.popBackStack() })
                    }
                    composable("add_expense_multi") {
                        AddExpenseScreen(state, viewModel, initialMultipleMode = true, onBack = { navController.popBackStack() })
                    }
                    composable("add_income") {
                        AddIncomeScreen(state, viewModel, onBack = { navController.popBackStack() })
                    }
                    composable("bank_transfer") {
                        OnlineBankTransferScreen(state, viewModel, onBack = { navController.popBackStack() })
                    }
                    composable("card_payment") {
                        CardPaymentScreen(state, viewModel, onBack = { navController.popBackStack() }, onOpenAddAccount = {})
                    }
                    composable("koko_payment") {
                        KokoPaymentQuickScreen(state, viewModel, onBack = { navController.popBackStack() }, onCreateInstallmentPlan = {})
                    }
                }
            }
        }

        fun awaitCondition(condition: () -> Boolean) {
            composeRule.waitUntil(5_000L) {
                ShadowLooper.idleMainLooper()
                condition()
            }
            composeRule.waitForIdle()
        }

        try {
            awaitCondition { viewModel.uiState.value.activeAccounts.size >= 2 && viewModel.uiState.value.installmentPlans.isNotEmpty() }

            // 1. Add Account -> Save Account -> must close back to HOME_DESTINATION_MARKER without Discard dialog!
            composeRule.runOnUiThread { navigateAction?.invoke("add_account") }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Account nickname").performTextInput("HNB Daily")
            composeRule.onNodeWithText("Opening balance (optional)").performTextInput("12000")
            composeRule.onNodeWithText("Save Account").performClick()
            awaitCondition {
                composeRule.onAllNodesWithText("HOME_DESTINATION_MARKER").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()

            // 2. Single Expense -> Save Expense -> must auto-close cleanly!
            composeRule.runOnUiThread { navigateAction?.invoke("add_expense_single") }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Expense amount").performTextInput("350")
            composeRule.onNodeWithText("Save Expense").performClick()
            awaitCondition {
                composeRule.onAllNodesWithText("HOME_DESTINATION_MARKER").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()

            // 3. Multiple Expenses -> add 2 Food presets -> Save All (2) -> must auto-close cleanly!
            composeRule.runOnUiThread { navigateAction?.invoke("add_expense_multi") }
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("Food")[0].performClick()
            composeRule.onAllNodesWithText("Amount")[0].performTextInput("400")
            composeRule.onAllNodesWithText("Food")[0].performClick()
            composeRule.onAllNodesWithText("Amount")[1].performTextInput("200")
            composeRule.onNodeWithText("Save All (2)").performClick()
            awaitCondition {
                composeRule.onAllNodesWithText("HOME_DESTINATION_MARKER").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
            assertEquals("2 expenses saved successfully", viewModel.uiState.value.snackbar?.message)
            assertNotNull(viewModel.uiState.value.snackbar?.undoBatchId)

            // 4. Add Income -> Save Income -> must auto-close cleanly!
            composeRule.runOnUiThread { navigateAction?.invoke("add_income") }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Income amount").performTextInput("5000")
            composeRule.onNodeWithText("Save Income").performClick()
            awaitCondition {
                composeRule.onAllNodesWithText("HOME_DESTINATION_MARKER").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()

            // 5. Bank Transfer -> Save Transfer -> must auto-close cleanly!
            composeRule.runOnUiThread { navigateAction?.invoke("bank_transfer") }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Receiver name").performScrollTo().performTextInput("SLT Fiber")
            composeRule.onNodeWithText("Transfer amount").performScrollTo().performTextInput("2500")
            composeRule.onNodeWithText("Save Transfer").performClick()
            awaitCondition {
                composeRule.onAllNodesWithText("HOME_DESTINATION_MARKER").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()

            // 6. Card Payment -> Save Card Payment -> must auto-close cleanly!
            composeRule.runOnUiThread { navigateAction?.invoke("card_payment") }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Payment amount").performScrollTo().performTextInput("1500")
            composeRule.onNodeWithText("Merchant or shop name").performScrollTo().performTextInput("Keells")
            composeRule.onNodeWithText("Save Card Payment").performClick()
            awaitCondition {
                composeRule.onAllNodesWithText("HOME_DESTINATION_MARKER").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()

            // 7. KOKO Payment Quick Access -> Pay This Plan -> Confirm Payment -> must auto-close cleanly!
            composeRule.runOnUiThread { navigateAction?.invoke("koko_payment") }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Pay This Plan").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Confirm Payment").performClick()
            awaitCondition {
                composeRule.onAllNodesWithText("HOME_DESTINATION_MARKER").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        } finally {
            vmStore.clear()
            ShadowLooper.idleMainLooper()
            container.personalWorkspace.database.close()
            container.practiceWorkspace.database.close()
        }
    }

    // -------------------------------------------------------------------------
    // REDESIGNED PAYMENTS & TRANSFERS CONDITIONAL WALLET VISIBILITY TEST
    // -------------------------------------------------------------------------
    @Test
    fun paymentsAndTransfersMenu_hidesBetweenCashWalletsForSingleWalletAndShowsWhenMultipleExist() {
        val container = WalletoraAppContainer(context, inMemoryForTest = true)
        val vmStore = androidx.lifecycle.ViewModelStore()
        val viewModel = androidx.lifecycle.ViewModelProvider(
            vmStore,
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = WalletoraViewModel(container) as T
            }
        )[WalletoraViewModel::class.java]
        runBlocking {
            container.seeder.ensureSeeded()
            container.appLockManager.evaluateOnAppStart()
        }

        composeRule.setContent {
            val state by viewModel.uiState.collectAsState()
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                PaymentsAndTransfersScreen(
                    state = state,
                    onBack = {},
                    onBankTransfer = {},
                    onCardPayment = {},
                    onAtmWithdrawal = {},
                    onKokoPayment = {},
                    onBetweenMyAccounts = {},
                    onCashDeposit = {},
                    onBetweenCashWallets = {},
                )
            }
        }

        try {
            composeRule.waitUntil(5_000L) {
                ShadowLooper.idleMainLooper()
                viewModel.uiState.value.activeCashWallets.size == 1
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Payments & Transfers").assertIsDisplayed()
            composeRule.onNodeWithText("Bank Transfer").assertIsDisplayed()
            composeRule.onNodeWithText("Card Payment").assertIsDisplayed()
            composeRule.onNodeWithText("ATM Withdrawal").assertIsDisplayed()
            composeRule.onNodeWithText("KOKO Payment").assertIsDisplayed()
            composeRule.onNodeWithText("Between My Accounts").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Cash Deposit").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Between Cash Wallets").assertDoesNotExist()

            // Add a second Cash Wallet -> "Between Cash Wallets" must now appear dynamically!
            runBlocking {
                container.ledgerEngine.createAccountWithOpeningBalance(
                    CreateAccountRequest(
                        bankName = "Physical Cash",
                        nickname = "Travel Cash",
                        accountType = AccountType.CASH_WALLET,
                        openingBalanceMinor = 2_000_00L,
                    )
                )
            }
            composeRule.waitUntil(5_000L) {
                ShadowLooper.idleMainLooper()
                viewModel.uiState.value.activeCashWallets.size == 2
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Between Cash Wallets").performScrollTo().assertIsDisplayed()
        } finally {
            vmStore.clear()
            ShadowLooper.idleMainLooper()
            container.personalWorkspace.database.close()
            container.practiceWorkspace.database.close()
        }
    }
}
