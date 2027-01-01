package com.example.myapplication.walletora

import android.app.Application
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.data.local.entity.savingsMode
import com.example.myapplication.walletora.di.WalletoraAppContainer
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.calculator.SafeToSpendCalculator
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.WalletoraDateHelper
import com.example.myapplication.walletora.ui.screens.AddExpenseScreen
import com.example.myapplication.walletora.ui.screens.HomeScreen
import com.example.myapplication.walletora.ui.screens.SavingsGoalsScreen
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import kotlinx.coroutines.flow.first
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * End-to-end ledger & Compose UI verification for:
 * 1. Friend-Paid Expenses ("Paid by Friend") — single entry, running friend tab accumulation,
 *    repayment without double-counting expenses, Multiple Expenses batch support, safe voiding,
 *    and AddExpenseScreen interactive UI flow.
 * 2. Separate Savings Reserve (Piggy Bank / Jar) — strict isolation from Bank & Cash Account
 *    balances / Total Available Money, deposit from Cash/Bank, withdrawal back to Cash Wallet
 *    (increasing Cash balance without fake income), direct spending from savings, void rollback,
 *    and SavingsGoalsScreen / HomeScreen interactive UI flows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = Application::class)
class FriendPaidAndSeparateSavingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var ctx: Context
    private lateinit var db: WalletoraDatabase
    private lateinit var engine: FinancialLedgerEngine
    private val nowMillis: Long = System.currentTimeMillis()
    private val todayMillis: Long = WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now(), null)
    private val yesterdayMillis: Long = WalletoraDateHelper.combineDateAndOptionalTime(LocalDate.now().minusDays(1), null)

    @Before
    fun setUp() = runBlocking {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, WalletoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        WalletoraDatabaseSeeder(db).ensureSeeded(nowMillis - 10 * 86_400_000L)
        engine = FinancialLedgerEngine(db)
        // Seed initial LKR 10,000 in Cash Wallet 5 days ago
        val openRes = engine.recordOpeningBalance(
            accountId = SystemAccountIds.DEFAULT_CASH_WALLET,
            openingBalanceMinor = 1_000_000L, // LKR 10,000.00
            occurredAtMillis = nowMillis - 5 * 86_400_000L,
        )
        assertTrue(openRes is LedgerResult.Success)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun assertDoubleEntryBalanced() {
        val allHeaders = db.ledgerDao().observeAllVisibleTransactions().first()
        for (tx in allHeaders) {
            val sum = tx.postings.sumOf { it.amountMinor }
            assertEquals("Transaction ${tx.header.id} (${tx.header.transactionType}) must sum to zero", 0L, sum)
        }
    }

    private fun createTestViewModelContainer(): Triple<WalletoraAppContainer, ViewModelStore, WalletoraViewModel> {
        val container = WalletoraAppContainer(ctx, inMemoryForTest = true)
        runBlocking {
            container.personalWorkspace.seeder.ensureSeeded(nowMillis - 10 * 86_400_000L)
            container.appLockManager.evaluateOnAppStart()
            container.personalWorkspace.ledgerEngine.recordOpeningBalance(
                accountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                openingBalanceMinor = 1_000_000L, // LKR 10,000.00
                occurredAtMillis = nowMillis - 5 * 86_400_000L,
            )
        }
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = WalletoraViewModel(container) as T
            },
        )[WalletoraViewModel::class.java]
        return Triple(container, store, vm)
    }

    private fun awaitCondition(condition: () -> Boolean) {
        composeRule.waitUntil(5_000L) {
            ShadowLooper.idleMainLooper()
            condition()
        }
        composeRule.waitForIdle()
    }

    private fun cleanupTestContainer(container: WalletoraAppContainer, store: ViewModelStore) {
        store.clear()
        ShadowLooper.idleMainLooper()
        container.personalWorkspace.database.close()
        container.practiceWorkspace.database.close()
    }

    @Test
    fun friendPaidExpense_singleAndRunningTab_recognizesExpenseWithoutTouchingCashAndRepaysCleanly() = runBlocking {
        val cashBefore = db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET)
        assertEquals(1_000_000L, cashBefore)

        // 1. Kasun pays LKR 1,500 for Lunch yesterday
        val firstRes = engine.recordFriendPaidExpense(
            RecordFriendPaidExpenseRequest(
                amountMinor = 150_000L,
                categoryId = "cat_exp_food",
                friendName = "Kasun",
                merchantOrRecipient = "Lunch",
                occurredAtMillis = yesterdayMillis,
            )
        )
        assertTrue(firstRes is LedgerResult.Success)

        // Cash Wallet must remain 100% untouched
        assertEquals(1_000_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))

        val loansAfterFirst = db.obligationAndPlanningDao().getAllLoans()
        assertEquals(1, loansAfterFirst.size)
        val kasunLoan = loansAfterFirst.first()
        assertEquals("Kasun", kasunLoan.counterpartyName)
        assertEquals(LoanDirection.I_OWE, kasunLoan.direction)
        assertEquals(150_000L, kasunLoan.principalMinor)

        // 2. Kasun pays LKR 500 for Bus today -> merged onto Kasun's running open balance!
        val secondRes = engine.recordFriendPaidExpense(
            RecordFriendPaidExpenseRequest(
                amountMinor = 50_000L,
                categoryId = "cat_exp_transport",
                friendName = "Kasun",
                existingLoanId = kasunLoan.id,
                merchantOrRecipient = "Bus Fare",
                occurredAtMillis = todayMillis,
            )
        )
        assertTrue(secondRes is LedgerResult.Success)
        assertEquals(1_000_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))

        val updatedKasun = db.obligationAndPlanningDao().getLoanById(kasunLoan.id)!!
        assertEquals(200_000L, updatedKasun.principalMinor) // LKR 2,000 total owed to Kasun

        // Verify Expense Report recognizes LKR 2,000 total expense (1,500 Food + 500 Transport) & LKR 2,000 Loan Payable
        val posted = db.ledgerDao().observePostedTransactions().first()
        val accounts = db.coreDao().getAllAccounts()
        val todayDate = LocalDate.now()
        val monthRange = DateRangeCalculator.resolvePreset(
            preset = ReportDateRangePreset.CUSTOM,
            today = todayDate,
            customStart = todayDate.minusDays(7),
            customEnd = todayDate,
        )
        val summaryBeforeRepay = ReportingCalculator.computeSummary(posted, accounts, monthRange)
        assertEquals(200_000L, summaryBeforeRepay.netRecognizedExpensesMinor)
        assertEquals(200_000L, summaryBeforeRepay.outstandingLoanPayablesMinor)
        assertEquals(1_000_000L, summaryBeforeRepay.closingLiquidBalanceMinor)

        // 3. User repays Kasun LKR 2,000 from Cash Wallet -> Cash drops to 8,000, Loan settles, ZERO duplicate expense!
        val repayRes = engine.recordLoanRepayment(
            RecordLoanRepaymentRequest(
                loanId = kasunLoan.id,
                principalPaidMinor = 200_000L,
                accountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                paymentMethod = PaymentMethod.CASH,
                paidAtMillis = todayMillis,
            )
        )
        assertTrue(repayRes is LedgerResult.Success)
        assertEquals(800_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(LoanStatus.SETTLED, db.obligationAndPlanningDao().getLoanById(kasunLoan.id)!!.status)

        val postedAfterRepay = db.ledgerDao().observePostedTransactions().first()
        val summaryAfterRepay = ReportingCalculator.computeSummary(postedAfterRepay, accounts, monthRange)
        assertEquals("Repaying friend must NOT double-count the expense", 200_000L, summaryAfterRepay.netRecognizedExpensesMinor)
        assertEquals(0L, summaryAfterRepay.outstandingLoanPayablesMinor)
        assertEquals(800_000L, summaryAfterRepay.closingLiquidBalanceMinor)

        // Void guard: cannot void original expense after it has already been repaid
        val blockedVoid = engine.voidTransaction((firstRes as LedgerResult.Success).data)
        assertTrue(blockedVoid is LedgerResult.ValidationError)

        assertDoubleEntryBalanced()
    }

    @Test
    fun multipleExpensesBatch_withFriendPaidRows_accumulatesAndRollsBackAtomically() = runBlocking {
        val batchRes = engine.recordExpenseBatch(
            RecordExpenseBatchRequest(
                items = listOf(
                    RecordBatchExpenseItem(
                        description = "Coffee",
                        amountMinor = 30_000L, // LKR 300 Cash
                        categoryId = "cat_exp_food",
                        paymentMethod = PaymentMethod.CASH,
                        sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                        occurredAtMillis = todayMillis,
                    ),
                    RecordBatchExpenseItem(
                        description = "Dinner",
                        amountMinor = 40_000L, // LKR 400 paid by Nimal
                        categoryId = "cat_exp_food",
                        paymentMethod = PaymentMethod.FRIEND_PAID,
                        sourceAccountId = "",
                        occurredAtMillis = todayMillis,
                        friendName = "Nimal",
                    ),
                    RecordBatchExpenseItem(
                        description = "TukTuk",
                        amountMinor = 60_000L, // LKR 600 also paid by Nimal
                        categoryId = "cat_exp_transport",
                        paymentMethod = PaymentMethod.FRIEND_PAID,
                        sourceAccountId = "",
                        occurredAtMillis = todayMillis,
                        friendName = "Nimal",
                    ),
                )
            )
        )
        assertTrue(batchRes is LedgerResult.Success)
        val batch = (batchRes as LedgerResult.Success).data

        // Cash drops ONLY by LKR 300 (10,000 -> 9,700)
        assertEquals(970_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))

        // Both Nimal rows accumulated into ONE active loan of LKR 1,000
        val loans = db.obligationAndPlanningDao().getAllLoans()
        assertEquals(1, loans.size)
        assertEquals("Nimal", loans.first().counterpartyName)
        assertEquals(100_000L, loans.first().principalMinor)

        // Undo entire batch -> restores Cash to 10,000 and zeros out Nimal's loan cleanly
        val undoRes = engine.voidExpenseBatch(batch.batchId)
        assertTrue(undoRes is LedgerResult.Success)
        assertEquals(1_000_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(0L, db.obligationAndPlanningDao().getLoanById(loans.first().id)!!.principalMinor)
        assertEquals(LoanStatus.SETTLED, db.obligationAndPlanningDao().getLoanById(loans.first().id)!!.status)

        assertDoubleEntryBalanced()
    }

    @Test
    fun separateSavingsReserve_staysExcludedFromAccounts_andSupportsWithdrawToCashAndDirectSpend() = runBlocking {
        // 1. Create a Separate Savings Piggy Bank with LKR 5,000 already saved inside before Walletora
        val createRes = engine.createSavingsGoal(
            CreateSavingsGoalRequest(
                name = "Piggy Bank (Kataya)",
                targetAmountMinor = 2_500_000L, // LKR 25,000
                mode = SavingsGoalMode.SEPARATE_RESERVE,
                initialSavedMinor = 500_000L, // LKR 5,000 already inside piggy bank
                initialSavedSourceAccountId = null,
                occurredAtMillis = yesterdayMillis,
            )
        )
        assertTrue(createRes is LedgerResult.Success)
        val goalId = (createRes as LedgerResult.Success).data
        val goal = db.obligationAndPlanningDao().getSavingsGoalById(goalId)!!
        assertEquals(SavingsGoalMode.SEPARATE_RESERVE, goal.savingsMode)
        assertEquals(500_000L, db.obligationAndPlanningDao().getReservedAmountForGoal(goalId))

        // Cash Wallet & Total Available Liquid Balance MUST NOT include the piggy bank's LKR 5,000!
        assertEquals(1_000_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        val accounts = db.coreDao().getAllAccounts()
        val monthRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH, LocalDate.now())
        val summaryAfterCreate = ReportingCalculator.computeSummary(
            db.ledgerDao().observePostedTransactions().first(),
            accounts,
            monthRange,
        )
        assertEquals(1_000_000L, summaryAfterCreate.closingLiquidBalanceMinor)
        assertEquals(500_000L, summaryAfterCreate.separateSavingsReserveMinor)
        assertEquals("Initial piggy bank money must not count as income", 0L, summaryAfterCreate.earnedIncomeMinor)

        // 2. Put LKR 2,000 from Cash Wallet INTO Piggy Bank
        val depositRes = engine.allocateSavingsGoal(
            goalId = goalId,
            signedAmountMinor = 200_000L,
            sourceAccountIdForTransfer = SystemAccountIds.DEFAULT_CASH_WALLET,
            occurredAtMillis = todayMillis,
            notes = "Saved cash into piggy bank",
        )
        assertTrue(depositRes is LedgerResult.Success)
        // Cash Wallet drops 10,000 -> 8,000; Piggy Bank rises 5,000 -> 7,000; Expenses & Income remain 0!
        assertEquals(800_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(700_000L, db.obligationAndPlanningDao().getReservedAmountForGoal(goalId))

        val summaryAfterDeposit = ReportingCalculator.computeSummary(
            db.ledgerDao().observePostedTransactions().first(),
            accounts,
            monthRange,
        )
        assertEquals(800_000L, summaryAfterDeposit.closingLiquidBalanceMinor)
        assertEquals(700_000L, summaryAfterDeposit.separateSavingsReserveMinor)
        assertEquals("Saving into piggy bank must NOT count as expense", 0L, summaryAfterDeposit.netRecognizedExpensesMinor)
        assertEquals(0L, summaryAfterDeposit.earnedIncomeMinor)

        // Safe-to-Spend must NOT double-subtract Separate Savings (already outside Cash Wallet!)
        val sts = SafeToSpendCalculator.calculate(
            availableLiquidBalanceMinor = 800_000L,
            installmentSchedules = emptyList(),
            billOccurrences = emptyList(),
            recurringBillsById = emptyMap(),
            loans = emptyList(),
            loanRepayments = emptyList(),
            savingsGoals = listOf(db.obligationAndPlanningDao().getSavingsGoalById(goalId)!!),
            savingsAllocations = db.obligationAndPlanningDao().getAllSavingsAllocations(),
            nowMillis = nowMillis,
        )
        assertEquals(0L, sts.activeVirtualSavingsMinor)
        assertEquals(800_000L, sts.safeToSpendMinor)

        // 3. Withdraw LKR 3,000 from Piggy Bank back into Cash Wallet!
        val withdrawRes = engine.allocateSavingsGoal(
            goalId = goalId,
            signedAmountMinor = -300_000L,
            sourceAccountIdForTransfer = SystemAccountIds.DEFAULT_CASH_WALLET,
            occurredAtMillis = todayMillis,
            notes = "Took cash from piggy bank",
        )
        assertTrue(withdrawRes is LedgerResult.Success)
        // Cash Wallet INCREASES 8,000 -> 11,000; Piggy Bank drops 7,000 -> 4,000; Earned Income stays 0!
        assertEquals(1_100_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(400_000L, db.obligationAndPlanningDao().getReservedAmountForGoal(goalId))
        val summaryAfterWithdraw = ReportingCalculator.computeSummary(
            db.ledgerDao().observePostedTransactions().first(),
            accounts,
            monthRange,
        )
        assertEquals(1_100_000L, summaryAfterWithdraw.closingLiquidBalanceMinor)
        assertEquals(400_000L, summaryAfterWithdraw.separateSavingsReserveMinor)
        assertEquals("Withdrawing own savings must NOT count as income", 0L, summaryAfterWithdraw.earnedIncomeMinor)

        // 4. Spend LKR 1,500 DIRECTLY from Piggy Bank for Health/Medicine
        val spendRes = engine.spendFromSavingsGoal(
            SpendFromSavingsRequest(
                goalId = goalId,
                amountMinor = 150_000L,
                categoryId = "cat_exp_health",
                merchantOrRecipient = "Pharmacy",
                occurredAtMillis = todayMillis,
            )
        )
        assertTrue(spendRes is LedgerResult.Success)
        val spendTxId = (spendRes as LedgerResult.Success).data
        // Piggy Bank drops 4,000 -> 2,500; Cash Wallet stays 11,000; Expense Report records 1,500!
        assertEquals(1_100_000L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(250_000L, db.obligationAndPlanningDao().getReservedAmountForGoal(goalId))
        val summaryAfterSpend = ReportingCalculator.computeSummary(
            db.ledgerDao().observePostedTransactions().first(),
            accounts,
            monthRange,
        )
        assertEquals(150_000L, summaryAfterSpend.netRecognizedExpensesMinor)
        assertEquals(250_000L, summaryAfterSpend.separateSavingsReserveMinor)

        // 5. Void direct spend -> Piggy Bank cleanly restores 2,500 -> 4,000 and Expense returns to 0!
        val voidSpendRes = engine.voidTransaction(spendTxId, "Undo direct spend")
        assertTrue(voidSpendRes is LedgerResult.Success)
        assertEquals(400_000L, db.obligationAndPlanningDao().getReservedAmountForGoal(goalId))
        val summaryAfterVoid = ReportingCalculator.computeSummary(
            db.ledgerDao().observePostedTransactions().first(),
            accounts,
            monthRange,
        )
        assertEquals(0L, summaryAfterVoid.netRecognizedExpensesMinor)
        assertEquals(400_000L, summaryAfterVoid.separateSavingsReserveMinor)

        assertDoubleEntryBalanced()
    }

    @Test
    fun addExpenseScreen_paidByFriendUiFlow_hidesAccountPickerAndClosesOnSave() {
        val (container, store, vm) = createTestViewModelContainer()
        try {
            var closed = false
            composeRule.setContent {
                val state by vm.uiState.collectAsState()
                WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                    AddExpenseScreen(
                        state = state,
                        viewModel = vm,
                        onBack = { closed = true },
                    )
                }
            }
            awaitCondition { vm.uiState.value.categories.isNotEmpty() }

            composeRule.onNodeWithText("Paid by Friend").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Source Account dropdown must NOT be shown for Paid by Friend
            composeRule.onNodeWithText("Source Account / Wallet").assertDoesNotExist()
            composeRule.onNodeWithText("Friend who paid *").assertExists()

            // Enter amount 1500 & friend Kasun and save
            composeRule.onNodeWithText("Expense amount").performScrollTo().performTextInput("1500")
            composeRule.onNodeWithText("Friend who paid *").performScrollTo().performTextInput("Kasun")
            composeRule.onNodeWithText("Save Friend-Paid Expense").performClick()

            awaitCondition { closed }
            assertTrue(closed)

            runBlocking {
                val cashBal = container.personalWorkspace.database.ledgerDao()
                    .getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET)
                assertEquals("Cash Wallet must remain LKR 10,000", 1_000_000L, cashBal)
                val loans = container.personalWorkspace.database.obligationAndPlanningDao().getAllLoans()
                assertEquals(1, loans.size)
                assertEquals("Kasun", loans.first().counterpartyName)
                assertEquals(150_000L, loans.first().principalMinor)
            }
        } finally {
            cleanupTestContainer(container, store)
        }
    }

    @Test
    fun savingsGoalsAndHomeScreen_separateSavingsExcludedFromAccounts_andWithdrawIncreasesCash() {
        val (container, store, vm) = createTestViewModelContainer()
        try {
            // Seed a Separate Savings Piggy Bank with LKR 5,000 saved
            runBlocking {
                val res = container.personalWorkspace.ledgerEngine.createSavingsGoal(
                    CreateSavingsGoalRequest(
                        name = "Piggy Bank",
                        targetAmountMinor = 2_000_000L,
                        mode = SavingsGoalMode.SEPARATE_RESERVE,
                        initialSavedMinor = 500_000L,
                        initialSavedSourceAccountId = null,
                    )
                )
                assertTrue(res is LedgerResult.Success)
            }

            composeRule.setContent {
                val state by vm.uiState.collectAsState()
                WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                    HomeScreen(
                        state = state,
                        viewModel = vm,
                        onAddExpense = {},
                        onAddIncome = {},
                        onTransferMoney = {},
                        onAtmWithdrawal = {},
                        onOpenUpcoming = {},
                        onOpenAccounts = {},
                        onOpenAccountDetail = {},
                        onOpenHistory = {},
                        onOpenTransactionDetail = {},
                        onOpenSettings = {},
                        onOpenUpcomingTarget = {},
                        onOpenSavingsGoals = {},
                    )
                }
            }
            awaitCondition { vm.uiState.value.totalSeparateSavingsMinor == 500_000L }

            // Home must display Cash/Liquid balance as LKR 10,000.00 (NOT 15,000.00!) and Separate Savings separately
            assertEquals(1_000_000L, vm.uiState.value.totalAvailableLiquidMinor)
            composeRule.onNodeWithText("Separate Savings").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("LKR 5,000.00").assertIsDisplayed()
            composeRule.onNodeWithText("LKR 15,000.00").assertDoesNotExist()
        } finally {
            cleanupTestContainer(container, store)
        }
    }

    @Test
    fun savingsGoalsScreen_withdrawToCashWalletUiFlow_increasesCashBalance() {
        val (container, store, vm) = createTestViewModelContainer()
        try {
            runBlocking {
                val res = container.personalWorkspace.ledgerEngine.createSavingsGoal(
                    CreateSavingsGoalRequest(
                        name = "Kataya Jar",
                        targetAmountMinor = 2_000_000L,
                        mode = SavingsGoalMode.SEPARATE_RESERVE,
                        initialSavedMinor = 500_000L,
                        initialSavedSourceAccountId = null,
                    )
                )
                assertTrue(res is LedgerResult.Success)
            }

            composeRule.setContent {
                val state by vm.uiState.collectAsState()
                WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                    SavingsGoalsScreen(
                        state = state,
                        viewModel = vm,
                        onBack = {},
                    )
                }
            }
            awaitCondition { vm.uiState.value.savingsGoals.isNotEmpty() }

            composeRule.onNodeWithText("Separate Savings Balance").assertIsDisplayed()
            composeRule.onNodeWithText("Withdraw / Use").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Default tab is "Move to Cash / Bank" with Cash Wallet preselected
            composeRule.onNodeWithText("Move to Cash / Bank").assertIsDisplayed()
            composeRule.onNodeWithText("Spend Directly").assertIsDisplayed()

            composeRule.onNodeWithText("Amount").performScrollTo().performTextInput("3000")
            composeRule.onNodeWithText("Withdraw to Account").performClick()

            awaitCondition { vm.uiState.value.totalSeparateSavingsMinor == 200_000L }
            assertEquals("Cash Wallet must increase from 10,000 to 13,000", 1_300_000L, vm.uiState.value.totalCashBalanceMinor)
            assertEquals("Total Available Liquid must increase to 13,000", 1_300_000L, vm.uiState.value.totalAvailableLiquidMinor)
            assertEquals("Separate Savings must decrease to 2,000", 200_000L, vm.uiState.value.totalSeparateSavingsMinor)
        } finally {
            cleanupTestContainer(container, store)
        }
    }

    @Test
    fun chronologicalBalanceCheck_ignoresEarlierPreExistingDip_andHandlesSameDayOrdering_whileBlockingRealOverdraft() = runBlocking {
        val cashId = SystemAccountIds.DEFAULT_CASH_WALLET
        val dec25 = LocalDate.of(2026, 12, 25)
        val dec26 = LocalDate.of(2026, 12, 26)
        val dec28 = LocalDate.of(2026, 12, 28)
        val dec29 = LocalDate.of(2026, 12, 29)
        val dec30 = LocalDate.of(2026, 12, 30)
        val zone = ZoneId.systemDefault()

        // Seed opening balance LKR 1,000 on Dec 25
        val openRes = engine.updateAccountOpeningBalance(
            UpdateOpeningBalanceRequest(
                accountId = cashId,
                newOpeningBalanceMinor = 100_000L,
                newOpeningBalanceDateMillis = WalletoraDateHelper.combineDateAndOptionalTime(dec25, null, zone),
                reason = "Initial cash",
            )
        )
        assertTrue(openRes is LedgerResult.Success)

        // Pre-existing historical negative dip on Dec 29 (-250 LKR) explicitly allowed earlier
        val dipExpense = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 125_000L,
                categoryId = "cat_exp_food",
                sourceAccountId = cashId,
                paymentMethod = PaymentMethod.CASH,
                merchantOrRecipient = "Dip Expense",
                occurredAtMillis = WalletoraDateHelper.combineDateAndOptionalTime(dec29, null, zone),
                allowNegativeBalance = true,
            )
        )
        assertTrue(dipExpense is LedgerResult.Success)
        assertEquals(-25_000L, db.ledgerDao().getAccountBalanceMinor(cashId))

        // On Dec 30 at 14:30, record LKR 10,000 income -> Cash Wallet becomes LKR 9,750
        val dec30Afternoon = dec30.atTime(LocalTime.of(14, 30)).atZone(zone).toInstant().toEpochMilli()
        val incRes = engine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 1_000_000L,
                categoryId = "cat_inc_salary",
                receivingAccountId = cashId,
                occurredAtMillis = dec30Afternoon,
            )
        )
        assertTrue(incRes is LedgerResult.Success)
        assertEquals(975_000L, db.ledgerDao().getAccountBalanceMinor(cashId))

        // Create a Separate Savings goal and save LKR 2,000 on Dec 30 using date-only noon (12:00)!
        // Must SUCCEED despite: (a) earlier Dec 29 pre-existing -250 dip, and (b) Dec 30 income at 14:30 vs date-only 12:00!
        val goalRes = engine.createSavingsGoal(
            CreateSavingsGoalRequest(
                name = "Kataya",
                targetAmountMinor = 2_500_000L,
                mode = SavingsGoalMode.SEPARATE_RESERVE,
            )
        )
        assertTrue(goalRes is LedgerResult.Success)
        val goalId = (goalRes as LedgerResult.Success).data

        val saveTodayRes = engine.allocateSavingsGoal(
            goalId = goalId,
            signedAmountMinor = 200_000L,
            sourceAccountIdForTransfer = cashId,
            occurredAtMillis = WalletoraDateHelper.combineDateAndOptionalTime(dec30, null, zone),
            allowNegativeBalance = false,
        )
        assertTrue("Valid savings deposit today must not be blocked by earlier Dec 29 dip or same-day time ordering: $saveTodayRes", saveTodayRes is LedgerResult.Success)
        assertEquals(775_000L, db.ledgerDao().getAccountBalanceMinor(cashId))
        assertEquals(200_000L, db.obligationAndPlanningDao().getReservedAmountForGoal(goalId))

        // However, a genuine backdated debit on Dec 26 (where balance was only LKR 1,000) for LKR 3,000 MUST still be blocked!
        val invalidBackdatedRes = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 300_000L,
                categoryId = "cat_exp_food",
                sourceAccountId = cashId,
                paymentMethod = PaymentMethod.CASH,
                merchantOrRecipient = "Backdated Overdraft",
                occurredAtMillis = WalletoraDateHelper.combineDateAndOptionalTime(dec26, null, zone),
                allowNegativeBalance = false,
            )
        )
        assertTrue("Genuine backdated overdraft on Dec 26 must still be rejected", invalidBackdatedRes is LedgerResult.ValidationError)
        assertTrue((invalidBackdatedRes as LedgerResult.ValidationError).message.contains("2026-12-26"))

        // And a backdated debit on Dec 28 for LKR 500 (still <= Dec 25 LKR 1,000, though Dec 29 was already -250 -> becomes -750 on Dec 29)
        // worsens Dec 29 below its prior -250 so MUST also be flagged!
        val worsenDipRes = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 50_000L,
                categoryId = "cat_exp_food",
                sourceAccountId = cashId,
                paymentMethod = PaymentMethod.CASH,
                merchantOrRecipient = "Worsens Dip",
                occurredAtMillis = WalletoraDateHelper.combineDateAndOptionalTime(dec28, null, zone),
                allowNegativeBalance = false,
            )
        )
        assertTrue("Backdated debit worsening a subsequent negative balance must be flagged", worsenDipRes is LedgerResult.ValidationError)

        assertDoubleEntryBalanced()
    }
}
