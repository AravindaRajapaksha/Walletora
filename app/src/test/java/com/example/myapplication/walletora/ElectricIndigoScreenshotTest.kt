package com.example.myapplication.walletora

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.R
import com.example.myapplication.walletora.data.local.entity.BudgetEntity
import com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity
import com.example.myapplication.walletora.data.local.preferences.UserPreferencesSnapshot
import com.example.myapplication.walletora.di.WalletoraAppContainer
import com.example.myapplication.walletora.domain.calculator.*
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.security.AppLockState
import com.example.myapplication.walletora.security.FingerprintCapabilityStatus
import com.example.myapplication.walletora.security.LockMode
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.navigation.WalletoraBottomBar
import com.example.myapplication.walletora.ui.navigation.WalletoraRoutes
import com.example.myapplication.walletora.ui.screens.*
import com.example.myapplication.walletora.ui.theme.WalletoraBrandColors
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.UUID

/**
 * Renders all 16 Walletora screens in both Light Mode and Dark Mode using an isolated
 * in-memory database populated with demonstration data (never touching production data)
 * and writes crisp PNG screenshots into:
 * - docs/screenshots/electric-indigo/light/
 * - docs/screenshots/electric-indigo/dark/
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = Application::class)
class ElectricIndigoScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private enum class DemoScreen(val fileName: String, val bottomRoute: String? = null) {
        SPLASH("01_splash_screen.png"),
        AUTH("02_authentication_screen.png"),
        HOME("03_home_dashboard.png", WalletoraRoutes.HOME),
        ACCOUNTS("04_accounts.png", WalletoraRoutes.ACCOUNTS),
        CASH_WALLET("05_cash_wallet.png"),
        ADD_EXPENSE("06_add_expense.png"),
        ADD_ACCOUNT("07_add_account.png"),
        ONLINE_TRANSFER("08_online_bank_transaction.png"),
        HISTORY("09_transaction_history.png"),
        KOKO("10_koko_installments.png"),
        LOANS("11_personal_loans.png"),
        REPORTS("12_reports.png", WalletoraRoutes.REPORTS),
        BUDGETS("13_budgets.png"),
        SAVINGS_GOALS("14_savings_goals.png"),
        MORE("15_more.png", WalletoraRoutes.MORE),
        SETTINGS("16_settings.png"),
    }

    @Test
    fun captureAllElectricIndigoLightAndDarkScreenshotsWithIsolatedDemoData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = WalletoraAppContainer(context, inMemoryForTest = true)
        val viewModel = WalletoraViewModel(container)

        val demoState = runBlocking { buildIsolatedDemoUiState(container) }
        val docsBase = File("docs").takeIf { it.exists() } ?: File("../docs")
        val lightDir = File(docsBase, "screenshots/electric-indigo/light").apply { mkdirs() }
        val darkDir = File(docsBase, "screenshots/electric-indigo/dark").apply { mkdirs() }

        var activeTheme by mutableStateOf(ThemeMode.LIGHT)
        var activeScreen by mutableStateOf(DemoScreen.SPLASH)

        composeRule.setContent {
            WalletoraTheme(themeMode = activeTheme) {
                val stateForTheme = remember(activeTheme) {
                    demoState.copy(prefs = demoState.prefs.copy(themeMode = activeTheme))
                }
                val screenContent: @Composable () -> Unit = {
                    when (activeScreen) {
                        DemoScreen.SPLASH -> ElectricIndigoSplashPreview()
                        DemoScreen.AUTH -> FingerprintLockContent(
                            lockState = AppLockState(
                                isEvaluated = true,
                                capability = FingerprintCapabilityStatus.AVAILABLE,
                                protectionActive = true,
                                lockMode = LockMode.LOCKED_FINGERPRINT_REQUIRED,
                                lockSessionId = 1L,
                                canRetryAuthentication = true,
                            ),
                            onUnlockClick = {},
                            onOpenSecuritySettings = {},
                            onCheckStatusAgain = {},
                        )
                        DemoScreen.HOME -> HomeScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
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
                        )
                        DemoScreen.ACCOUNTS -> AccountsScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onOpenAccountDetail = {},
                            onOpenAddAccount = {},
                            onOpenTransfer = {},
                        )
                        DemoScreen.CASH_WALLET -> AccountDetailScreen(
                            accountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                            onOpenEditAccount = {},
                            onOpenTransaction = {},
                        )
                        DemoScreen.ADD_EXPENSE -> AddExpenseScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                        )
                        DemoScreen.ADD_ACCOUNT -> AddAccountFormScreen(
                            initialTypeName = AccountType.SAVINGS.name,
                            currency = "LKR",
                            isSaving = false,
                            onBack = {},
                            onSubmit = {},
                        )
                        DemoScreen.ONLINE_TRANSFER -> OnlineBankTransferScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                        )
                        DemoScreen.HISTORY -> TransactionHistoryScreen(
                            state = stateForTheme,
                            onBack = {},
                            onOpenDetail = {},
                        )
                        DemoScreen.KOKO -> KokoInstallmentsScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                        )
                        DemoScreen.LOANS -> LoansScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                        )
                        DemoScreen.REPORTS -> ReportsScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onOpenTransactionDetail = {},
                            onOpenBudgets = {},
                            onOpenSavingsGoals = {},
                        )
                        DemoScreen.BUDGETS -> BudgetsScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                        )
                        DemoScreen.SAVINGS_GOALS -> SavingsGoalsScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                        )
                        DemoScreen.MORE -> MoreScreen(
                            state = stateForTheme,
                            onNavigate = {},
                        )
                        DemoScreen.SETTINGS -> SettingsScreen(
                            state = stateForTheme,
                            viewModel = viewModel,
                            onBack = {},
                            onOpenReportsExport = {},
                            onAfterFullReset = {},
                        )
                    }
                }

                val bottomRoute = activeScreen.bottomRoute
                if (bottomRoute != null) {
                    Scaffold(
                        bottomBar = {
                            WalletoraBottomBar(
                                currentRoute = bottomRoute,
                                onSelectTab = {},
                                onOpenAddSheet = {},
                            )
                        },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            screenContent()
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        screenContent()
                    }
                }
            }
        }

        try {
            listOf(ThemeMode.LIGHT to lightDir, ThemeMode.DARK to darkDir).forEach { (mode, outDir) ->
                activeTheme = mode
                DemoScreen.entries.forEach { screen ->
                    activeScreen = screen
                    composeRule.waitForIdle()
                    ShadowLooper.idleMainLooper()
                    composeRule.waitForIdle()

                    val outFile = File(outDir, screen.fileName)
                    val bgColorInt = when {
                        screen == DemoScreen.SPLASH -> 0xFF3730A3.toInt()
                        mode == ThemeMode.DARK -> 0xFF131427.toInt()
                        else -> 0xFFF4F5FC.toInt()
                    }
                    composeRule.activityRule.scenario.onActivity { activity ->
                        val root = activity.window.decorView.rootView
                        val width = root.width.coerceAtLeast(1)
                        val height = root.height.coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(bgColorInt)
                        root.draw(canvas)
                        FileOutputStream(outFile).use { fos ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        }
                        bitmap.recycle()
                    }
                    assertTrue(
                        "Screenshot must exist and be non-empty: ${outFile.absolutePath}",
                        outFile.exists() && outFile.length() > 1_000L,
                    )
                }
            }
        } finally {
            container.database.close()
        }
    }

    @Composable
    private fun ElectricIndigoSplashPreview() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WalletoraBrandColors.ElectricIndigo),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(id = R.drawable.ic_walletora_splash),
                    contentDescription = "Walletora splash icon",
                    modifier = Modifier.size(128.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Walletora",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Your money. Your control.",
                    color = WalletoraBrandColors.HeroSecondaryLight,
                    fontSize = 14.sp,
                )
            }
        }
    }

    private suspend fun buildIsolatedDemoUiState(container: WalletoraAppContainer): WalletoraUiState {
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        container.seeder.ensureSeeded(now)
        val engine = container.ledgerEngine
        val repo = container.repository

        // Seed realistic isolated demonstration balances & accounts (distinct bank colors preserved)
        engine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 12_500_00L, now - 10 * dayMs)

        val sampathId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Salary Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 148_500_00L,
                maskedAccountEnding = "4821",
                colorHex = 0xFFB85A17,
                openingBalanceDateMillis = now - 10 * dayMs,
            )
        ) as LedgerResult.Success).data

        val comBankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Commercial Bank",
                nickname = "Everyday Account",
                accountType = AccountType.CURRENT,
                openingBalanceMinor = 64_200_00L,
                maskedAccountEnding = "9034",
                colorHex = 0xFF144B8A,
                openingBalanceDateMillis = now - 10 * dayMs,
            )
        ) as LedgerResult.Success).data

        val hnbCardId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Hatton National Bank (HNB)",
                nickname = "HNB Platinum Visa",
                accountType = AccountType.CREDIT_CARD,
                openingBalanceMinor = 18_400_00L,
                creditLimitMinor = 150_000_00L,
                statementDayOfMonth = 15,
                paymentDueDayOfMonth = 2,
                maskedAccountEnding = "7712",
                colorHex = 0xFF1B4F72,
                openingBalanceDateMillis = now - 10 * dayMs,
            )
        ) as LedgerResult.Success).data

        // Income, ATM withdrawal, expenses, online payment
        engine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 185_000_00L,
                categoryId = "cat_inc_salary",
                receivingAccountId = sampathId,
                sourceName = "Monthly Salary",
                occurredAtMillis = now - 5 * dayMs,
            )
        )
        engine.recordInternalTransfer(
            RecordTransferRequest(
                transactionType = TransactionType.ATM_WITHDRAWAL,
                fromAccountId = sampathId,
                toAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                amountMinor = 10_000_00L,
                feeMinor = 30_00L,
                occurredAtMillis = now - 3 * dayMs,
            )
        )
        engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 4_850_00L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.CASH,
                sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                merchantOrRecipient = "Perera & Sons",
                occurredAtMillis = now - 2 * 3_600_000L,
            )
        )
        engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 14_200_00L,
                categoryId = "cat_exp_groceries",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = comBankId,
                merchantOrRecipient = "Keells Super",
                occurredAtMillis = now - dayMs,
            )
        )
        engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 6_500_00L,
                categoryId = "cat_exp_transport",
                paymentMethod = PaymentMethod.CREDIT_CARD,
                sourceAccountId = hnbCardId,
                merchantOrRecipient = "Ceypetco Fuel",
                occurredAtMillis = now - 2 * dayMs,
            )
        )
        engine.recordOnlineBankTransaction(
            RecordOnlineTransactionRequest(
                mode = OnlineTransferMode.EXTERNAL_EXPENSE,
                senderAccountId = sampathId,
                receiverName = "SLT-Mobitel Fiber",
                receiverBankName = "Bank of Ceylon",
                amountMinor = 8_900_00L,
                feeMinor = 50_00L,
                categoryId = "cat_exp_utilities",
                occurredAtMillis = now - 3 * dayMs,
            )
        )

        // KOKO 3-installment plan + Personal Loan + Recurring Bill
        engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Singer Sri Lanka",
                productName = "Sony WH-1000XM5 Headphones",
                totalPurchaseAmountMinor = 45_000_00L,
                downPaymentMinor = 15_000_00L,
                downPaymentAccountId = sampathId,
                installmentCount = 3,
                firstDueDate = LocalDate.now().plusDays(7),
                preferredAccountId = sampathId,
                categoryId = "cat_exp_shopping",
            )
        )
        engine.createLoan(
            CreateLoanRequest(
                direction = LoanDirection.OWED_TO_ME,
                counterpartyName = "Kasun Perera",
                loanType = "Personal",
                principalMinor = 25_000_00L,
                accountId = comBankId,
                dueDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(LocalDate.now().plusDays(14)),
            )
        )
        engine.createLoan(
            CreateLoanRequest(
                direction = LoanDirection.I_OWE,
                counterpartyName = "Nimal Silva",
                loanType = "Family",
                principalMinor = 15_000_00L,
                isExistingPreInstall = true,
                dueDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(LocalDate.now().plusDays(10)),
            )
        )
        engine.createRecurringBill(
            CreateRecurringBillRequest(
                name = "CEB Electricity Bill",
                categoryId = "cat_exp_utilities",
                expectedAmountMinor = 9_500_00L,
                frequency = RecurrenceFrequency.MONTHLY,
                firstDueDate = LocalDate.now().plusDays(4),
                preferredAccountId = sampathId,
            )
        )

        // Budgets (normal indigo, 80% amber warning, 100%+ red)
        repo.saveBudget(
            BudgetEntity(
                id = UUID.randomUUID().toString(),
                name = "Monthly Overall",
                categoryId = null,
                period = BudgetPeriod.MONTHLY,
                limitMinor = 120_000_00L,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
        repo.saveBudget(
            BudgetEntity(
                id = UUID.randomUUID().toString(),
                name = "Groceries (Monthly)",
                categoryId = "cat_exp_groceries",
                period = BudgetPeriod.MONTHLY,
                limitMinor = 16_000_00L,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
        repo.saveBudget(
            BudgetEntity(
                id = UUID.randomUUID().toString(),
                name = "Transport (Monthly)",
                categoryId = "cat_exp_transport",
                period = BudgetPeriod.MONTHLY,
                limitMinor = 5_000_00L,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )

        // Savings Goal + virtual reservation
        val goalId = UUID.randomUUID().toString()
        repo.saveSavingsGoal(
            SavingsGoalEntity(
                id = goalId,
                name = "Emergency Reserve Fund",
                targetAmountMinor = 250_000_00L,
                isVirtualReservation = true,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
        engine.allocateSavingsGoal(
            goalId = goalId,
            signedAmountMinor = 100_000_00L,
            sourceAccountIdForTransfer = null,
            notes = "Initial reserve",
        )

        val accounts = repo.accountsWithBalancesFlow.first()
        val categories = repo.observeCategories().first()
        val visibleTxs = repo.observeVisibleTransactions().first()
        val postedTxs = visibleTxs.filter { it.header.status == TransactionStatus.POSTED }
        val loans = repo.loansFlow.first()
        val plans = repo.installmentPlansFlow.first()
        val bills = repo.recurringBillsFlow.first()
        val budgets = repo.observeBudgetsWithProgress(1).first()
        val goals = repo.savingsGoalsFlow.first()
        val upcoming = repo.observeUpcomingPayments(45).first()
        val templates = repo.observeTemplates().first()
        val recipients = repo.observeRecipients().first()
        val reminders = repo.observeReminderPreferences().first()

        val rawAccounts = accounts.map { it.account }
        val todayRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.TODAY)
        val monthRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH)
        val todaySummary = ReportingCalculator.computeSummary(postedTxs, rawAccounts, todayRange)
        val monthSummary = ReportingCalculator.computeSummary(postedTxs, rawAccounts, monthRange)
        val catsById = categories.associateBy { it.id }
        val catBreakdown = ReportingCalculator.expenseByCategory(postedTxs, catsById)
        val methodBreakdown = ReportingCalculator.expenseByPaymentMethod(postedTxs)
        val insights = ReportingCalculator.generateLocalInsights(monthSummary, catBreakdown, methodBreakdown, "LKR", false)
        val activeLiquidTotal = accounts.filter { !it.account.isArchived && it.account.accountType.isLiquidAsset }.sumOf { it.displayBalanceMinor }
        val safeToSpend = SafeToSpendCalculator.calculate(
            availableLiquidBalanceMinor = activeLiquidTotal,
            installmentSchedules = plans.flatMap { it.schedules },
            billOccurrences = bills.flatMap { it.occurrences },
            recurringBillsById = bills.associate { it.bill.id to it.bill },
            loans = loans.map { it.loan },
            loanRepayments = loans.flatMap { it.repayments },
            savingsGoals = goals.map { it.goal },
            savingsAllocations = goals.flatMap { it.allocations },
            nowMillis = now,
            horizonDays = 30,
        )

        return WalletoraUiState(
            isReady = true,
            prefs = UserPreferencesSnapshot(
                onboardingCompleted = true,
                displayName = "Shehan",
                currency = "LKR",
                themeMode = ThemeMode.LIGHT,
                fingerprintProtectionActivated = true,
                autoLockDuration = AutoLockDuration.IMMEDIATE,
                lastBackupAtMillis = now - 2 * dayMs,
            ),
            lockState = AppLockState(
                isEvaluated = true,
                capability = FingerprintCapabilityStatus.AVAILABLE,
                protectionActive = true,
                lockMode = LockMode.UNLOCKED,
            ),
            accounts = accounts,
            categories = categories,
            visibleTransactions = visibleTxs,
            postedTransactions = postedTxs,
            loans = loans,
            installmentPlans = plans,
            recurringBills = bills,
            budgets = budgets,
            savingsGoals = goals,
            recipients = recipients,
            templates = templates,
            reminderPreferences = reminders,
            upcomingPayments = upcoming,
            todaySummary = todaySummary,
            monthSummary = monthSummary,
            safeToSpend = safeToSpend,
            localInsights = insights,
        )
    }
}
