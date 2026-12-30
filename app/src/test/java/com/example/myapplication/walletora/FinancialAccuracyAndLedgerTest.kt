package com.example.myapplication.walletora

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.calculator.SafeToSpendCalculator
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FinancialAccuracyAndLedgerTest {

    private lateinit var context: Context
    private lateinit var db: WalletoraDatabase
    private lateinit var seeder: WalletoraDatabaseSeeder
    private lateinit var engine: FinancialLedgerEngine

    private val baseTime = System.currentTimeMillis() // Always synchronized with request defaults

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = WalletoraDatabase.createInMemoryForTest(context)
        seeder = WalletoraDatabaseSeeder(db)
        seeder.ensureSeeded(baseTime)
        engine = FinancialLedgerEngine(db, clockMillis = { baseTime })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun createBankAccount(openingLkr: Long, name: String = "Sampath Savings"): String {
        val res = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = name,
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = openingLkr * 100L,
                openingBalanceDateMillis = baseTime - 86_400_000L,
            )
        )
        return (res as LedgerResult.Success).data
    }

    private suspend fun setCashOpening(openingLkr: Long) {
        val res = engine.recordOpeningBalance(
            accountId = SystemAccountIds.DEFAULT_CASH_WALLET,
            openingBalanceMinor = openingLkr * 100L,
            occurredAtMillis = baseTime - 86_400_000L,
        )
        assertTrue(res is LedgerResult.Success)
    }

    private suspend fun allTimeSummary() = ReportingCalculator.computeSummary(
        allPostedTransactions = db.ledgerDao().getAllPostedTransactionsWithPostings(),
        accounts = db.coreDao().getAllAccounts(),
        range = DateRangeCalculator.resolvePreset(
            preset = ReportDateRangePreset.CUSTOM,
            customStart = LocalDate.of(2020, 1, 1),
            customEnd = LocalDate.of(2035, 12, 31),
        ),
    )

    private suspend fun assertDoubleEntryInvariantHolds() {
        val headers = db.ledgerDao().getAllHeadersRaw()
        for (h in headers) {
            val postings = db.ledgerDao().getPostingsForTransaction(h.id)
            assertTrue("Transaction ${h.id} must have >= 2 postings", postings.size >= 2)
            assertEquals("Transaction ${h.id} (${h.transactionType}) must balance to 0", 0L, postings.sumOf { it.amountMinor })
        }
    }

    /**
     * Tests A, B, C, D, E, F, and G sequentially against exact Section 34 specification values.
     */
    @Test
    fun scenarioA_through_G_completeFinancialAccuracy() = runTest {
        val bankId = createBankAccount(50_000L)
        setCashOpening(2_000L)

        // --- TEST A: ATM Withdrawal LKR 5,000 ---
        val resA = engine.recordInternalTransfer(
            RecordTransferRequest(
                transactionType = TransactionType.ATM_WITHDRAWAL,
                fromAccountId = bankId,
                toAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                amountMinor = 5_000_00L,
                occurredAtMillis = baseTime + 1_000L,
            )
        )
        assertTrue(resA is LedgerResult.Success)
        assertEquals(45_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(7_000_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        val sumA = allTimeSummary()
        assertEquals(52_000_00L, sumA.closingLiquidBalanceMinor)
        assertEquals(0L, sumA.netRecognizedExpensesMinor)

        // --- TEST B: Cash Expenses (Bus 120 + Lunch 450 = 570) ---
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 120_00L,
                    categoryId = "cat_exp_transport",
                    paymentMethod = PaymentMethod.CASH,
                    sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                    merchantOrRecipient = "Bus Fare",
                    occurredAtMillis = baseTime + 2_000L,
                )
            ) is LedgerResult.Success
        )
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 450_00L,
                    categoryId = "cat_exp_food",
                    paymentMethod = PaymentMethod.CASH,
                    sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                    merchantOrRecipient = "Lunch",
                    occurredAtMillis = baseTime + 3_000L,
                )
            ) is LedgerResult.Success
        )
        assertEquals(6_430_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(570_00L, allTimeSummary().netRecognizedExpensesMinor)

        // --- TEST C: Debit Card Payment LKR 2,500 ---
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 2_500_00L,
                    categoryId = "cat_exp_groceries",
                    paymentMethod = PaymentMethod.DEBIT_CARD,
                    sourceAccountId = bankId,
                    merchantOrRecipient = "Keells",
                    occurredAtMillis = baseTime + 4_000L,
                )
            ) is LedgerResult.Success
        )
        assertEquals(42_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(3_070_00L, allTimeSummary().netRecognizedExpensesMinor) // 570 + 2500

        // --- TEST D: Online Transfer (External 1,500 + Fee 25 = 1,525) ---
        assertTrue(
            engine.recordOnlineBankTransaction(
                RecordOnlineTransactionRequest(
                    mode = OnlineTransferMode.EXTERNAL_EXPENSE,
                    senderAccountId = bankId,
                    receiverName = "Dialog Broadband",
                    receiverBankName = "Commercial Bank",
                    amountMinor = 1_500_00L,
                    feeMinor = 25_00L,
                    categoryId = "cat_exp_utilities",
                    occurredAtMillis = baseTime + 5_000L,
                )
            ) is LedgerResult.Success
        )
        assertEquals(40_975_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(4_595_00L, allTimeSummary().netRecognizedExpensesMinor) // 3070 + 1525

        // --- TEST E: Income (Salary 10,000) ---
        assertTrue(
            engine.recordIncome(
                RecordIncomeRequest(
                    amountMinor = 10_000_00L,
                    categoryId = "cat_inc_salary",
                    receivingAccountId = bankId,
                    sourceName = "Employer",
                    occurredAtMillis = baseTime + 6_000L,
                )
            ) is LedgerResult.Success
        )
        assertEquals(50_975_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(10_000_00L, allTimeSummary().earnedIncomeMinor)

        // --- TEST F: Existing KOKO Installment (Obligation 12,000, Pay 3,000) ---
        val kokoRes = engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Tech Store",
                productName = "Headphones",
                totalPurchaseAmountMinor = 12_000_00L,
                downPaymentMinor = 0L,
                isExistingPreInstall = true,
                purchaseDateMillis = baseTime + 7_000L,
                installmentCount = 4,
                firstDueDate = LocalDate.of(2026, 12, 30),
                preferredAccountId = bankId,
            )
        )
        val kokoPlanId = (kokoRes as LedgerResult.Success).data
        // Recording existing obligation must NOT alter bank balance or add expense
        assertEquals(50_975_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(12_000_00L, allTimeSummary().outstandingInstallmentsMinor)
        assertEquals(4_595_00L, allTimeSummary().netRecognizedExpensesMinor)

        val payRes = engine.payInstallment(
            PayInstallmentRequest(
                planId = kokoPlanId,
                principalAmountMinor = 3_000_00L,
                payingAccountId = bankId,
                paidAtMillis = baseTime + 8_000L,
            )
        )
        assertTrue(payRes is LedgerResult.Success)
        assertEquals(47_975_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(9_000_00L, allTimeSummary().outstandingInstallmentsMinor)

        // --- TEST G: Complete Scenario Verification ---
        val finalSummary = allTimeSummary()
        assertEquals(47_975_00L, finalSummary.totalBankBalanceMinor)
        assertEquals(6_430_00L, finalSummary.totalCashBalanceMinor)
        assertEquals(54_405_00L, finalSummary.closingLiquidBalanceMinor)
        assertEquals(10_000_00L, finalSummary.earnedIncomeMinor)
        assertEquals(7_595_00L, finalSummary.externalCashOutflowsMinor)
        assertEquals(4_595_00L, finalSummary.netRecognizedExpensesMinor)
        assertEquals(9_000_00L, finalSummary.outstandingInstallmentsMinor)

        assertDoubleEntryInvariantHolds()
    }

    /**
     * Test H: Personal Loan — Lending 5,000 and receiving 2,000 repayment.
     */
    @Test
    fun scenarioH_personalLoanLendingAndRepayment() = runTest {
        val bankId = createBankAccount(20_000L)

        val loanRes = engine.createLoan(
            CreateLoanRequest(
                direction = LoanDirection.OWED_TO_ME,
                counterpartyName = "Kasun",
                principalMinor = 5_000_00L,
                isExistingPreInstall = false,
                accountId = bankId,
                loanDateMillis = baseTime + 1_000L,
            )
        )
        val loanId = (loanRes as LedgerResult.Success).data
        assertEquals(15_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        var summary = allTimeSummary()
        assertEquals(5_000_00L, summary.totalOutstandingReceivablesMinor)
        assertEquals(0L, summary.netRecognizedExpensesMinor)
        // Receivable must NEVER be included in available liquid cash
        assertEquals(15_000_00L, summary.closingLiquidBalanceMinor)

        val repayRes = engine.recordLoanRepayment(
            RecordLoanRepaymentRequest(
                loanId = loanId,
                principalPaidMinor = 2_000_00L,
                accountId = bankId,
                paidAtMillis = baseTime + 2_000L,
            )
        )
        assertTrue(repayRes is LedgerResult.Success)
        assertEquals(17_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        summary = allTimeSummary()
        assertEquals(3_000_00L, summary.totalOutstandingReceivablesMinor)
        assertEquals(0L, summary.earnedIncomeMinor)
        assertEquals(LoanStatus.PARTIALLY_PAID, db.obligationAndPlanningDao().getLoanById(loanId)?.status)

        // Existing pre-install loan must NOT affect current bank balance
        val preLoanRes = engine.createLoan(
            CreateLoanRequest(
                direction = LoanDirection.I_OWE,
                counterpartyName = "Nimal",
                principalMinor = 4_000_00L,
                isExistingPreInstall = true,
                loanDateMillis = baseTime + 3_000L,
            )
        )
        assertTrue(preLoanRes is LedgerResult.Success)
        assertEquals(17_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(4_000_00L, allTimeSummary().outstandingLoanPayablesMinor)

        assertDoubleEntryInvariantHolds()
    }

    /**
     * Test I: Credit Card purchase LKR 6,000 and repayment LKR 2,000.
     */
    @Test
    fun scenarioI_creditCardPurchaseAndRepayment() = runTest {
        val bankId = createBankAccount(30_000L)
        val ccRes = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Commercial Bank",
                nickname = "ComBank Visa",
                accountType = AccountType.CREDIT_CARD,
                openingBalanceMinor = 0L,
                creditLimitMinor = 100_000_00L,
                statementDayOfMonth = 15,
                paymentDueDayOfMonth = 5,
            )
        )
        val ccId = (ccRes as LedgerResult.Success).data

        // Credit limit must NOT be counted as available cash
        assertEquals(30_000_00L, allTimeSummary().closingLiquidBalanceMinor)

        // Purchase 6,000 on credit card
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 6_000_00L,
                    categoryId = "cat_exp_shopping",
                    paymentMethod = PaymentMethod.CREDIT_CARD,
                    sourceAccountId = ccId,
                    merchantOrRecipient = "ODEL",
                    occurredAtMillis = baseTime + 1_000L,
                )
            ) is LedgerResult.Success
        )
        var summary = allTimeSummary()
        assertEquals(6_000_00L, summary.netRecognizedExpensesMinor)
        assertEquals(6_000_00L, summary.outstandingCreditCardDebtMinor)
        assertEquals(30_000_00L, summary.closingLiquidBalanceMinor)

        // Repay 2,000 from bank
        assertTrue(
            engine.recordCreditCardRepayment(
                RecordCreditCardRepaymentRequest(
                    creditCardAccountId = ccId,
                    payingAccountId = bankId,
                    amountMinor = 2_000_00L,
                    occurredAtMillis = baseTime + 2_000L,
                )
            ) is LedgerResult.Success
        )
        summary = allTimeSummary()
        assertEquals(28_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(4_000_00L, summary.outstandingCreditCardDebtMinor)
        // Recognized expense MUST remain 6,000 (no double expense!)
        assertEquals(6_000_00L, summary.netRecognizedExpensesMinor)

        assertDoubleEntryInvariantHolds()
    }

    @Test
    fun editVoidReversalDuplicateInsufficientFundsSameAccountRefundAndArchive() = runTest {
        val bankId = createBankAccount(10_000L)

        // Duplicate save prevention via idempotencyKey
        val dupKey = "idem-unique-123"
        val first = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 1_000_00L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
                idempotencyKey = dupKey,
            )
        ) as LedgerResult.Success
        val second = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 1_000_00L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
                idempotencyKey = dupKey,
            )
        ) as LedgerResult.Success
        assertFalse(first.duplicateSkipped)
        assertTrue(second.duplicateSkipped)
        assertEquals(first.data, second.data)
        assertEquals(9_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

        // Edit transaction from 1,000 to 1,500
        val edited = engine.editTransactionSafe(
            EditTransactionRequest(
                originalTransactionId = first.data,
                newAmountMinor = 1_500_00L,
                newCategoryId = "cat_exp_food",
                newPaymentMethod = PaymentMethod.DEBIT_CARD,
                newSourceAccountId = bankId,
                newMerchantOrRecipient = "Edited Cafe",
                newOccurredAtMillis = baseTime + 500L,
            )
        ) as LedgerResult.Success
        assertEquals(8_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(1_500_00L, allTimeSummary().netRecognizedExpensesMinor)

        // Void the edited transaction -> bank restores to 10,000 and net expense returns to 0
        val voided = engine.voidTransaction(edited.data, "Entered by mistake")
        assertTrue(voided is LedgerResult.Success)
        assertEquals(10_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(0L, allTimeSummary().netRecognizedExpensesMinor)

        // Insufficient funds rejected by default
        val overdraw = engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 25_000_00L,
                categoryId = "cat_exp_shopping",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
            )
        )
        assertTrue(overdraw is LedgerResult.ValidationError)

        // Same-account transfer rejected
        val sameAcc = engine.recordInternalTransfer(
            RecordTransferRequest(
                fromAccountId = bankId,
                toAccountId = bankId,
                amountMinor = 500_00L,
            )
        )
        assertTrue(sameAcc is LedgerResult.ValidationError)

        // Transfer with fee records fee separately as expense
        val atmWithFee = engine.recordInternalTransfer(
            RecordTransferRequest(
                transactionType = TransactionType.ATM_WITHDRAWAL,
                fromAccountId = bankId,
                toAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                amountMinor = 2_000_00L,
                feeMinor = 30_00L,
            )
        )
        assertTrue(atmWithFee is LedgerResult.Success)
        assertEquals(7_970_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(2_000_00L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(30_00L, allTimeSummary().netRecognizedExpensesMinor)

        // Refund reduces net expense and is NOT earned income
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 1_000_00L,
                    categoryId = "cat_exp_shopping",
                    paymentMethod = PaymentMethod.DEBIT_CARD,
                    sourceAccountId = bankId,
                )
            ) is LedgerResult.Success
        )
        assertTrue(
            engine.recordRefund(
                RecordRefundRequest(
                    amountMinor = 400_00L,
                    receivingAccountId = bankId,
                    categoryId = "cat_exp_shopping",
                )
            ) is LedgerResult.Success
        )
        val afterRefund = allTimeSummary()
        assertEquals(0L, afterRefund.earnedIncomeMinor)
        assertEquals(400_00L, afterRefund.refundsMinor)
        assertEquals(630_00L, afterRefund.netRecognizedExpensesMinor) // 30 fee + 1000 - 400

        // Reconcile balance cleanly without creating fake income/expense
        val preReconIncome = afterRefund.earnedIncomeMinor
        val preReconExpense = afterRefund.netRecognizedExpensesMinor
        assertTrue(
            engine.reconcileAccountBalance(
                accountId = bankId,
                actualBalanceOrDebtMinor = 7_500_00L,
                reason = "Bank statement check",
            ) is LedgerResult.Success
        )
        assertEquals(7_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        val postRecon = allTimeSummary()
        assertEquals(preReconIncome, postRecon.earnedIncomeMinor)
        assertEquals(preReconExpense, postRecon.netRecognizedExpensesMinor)

        // Archive guard for non-zero balance & destructive delete prevention
        assertTrue(engine.archiveAccount(bankId, allowNonZeroArchive = false) is LedgerResult.ValidationError)
        assertTrue(engine.deleteAccountIfUnused(bankId) is LedgerResult.ValidationError)
        assertTrue(engine.archiveAccount(bankId, allowNonZeroArchive = true) is LedgerResult.Success)
        // Cannot post new transactions to archived account
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 100_00L,
                    categoryId = "cat_exp_food",
                    paymentMethod = PaymentMethod.DEBIT_CARD,
                    sourceAccountId = bankId,
                )
            ) is LedgerResult.ValidationError
        )
        // Restore allows transactions again
        assertTrue(engine.restoreAccount(bankId) is LedgerResult.Success)

        assertDoubleEntryInvariantHolds()
    }

    @Test
    fun reversingLinkedInstallmentAndLoanRepaymentsRestoresSchedulesAndBalances() = runTest {
        val bankId = createBankAccount(50_000L)

        // New KOKO installment with down payment (12,000 total, 3,000 down, 3 x 3,000)
        val planId = (engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Abans",
                productName = "Blender",
                totalPurchaseAmountMinor = 12_000_00L,
                downPaymentMinor = 3_000_00L,
                downPaymentAccountId = bankId,
                isExistingPreInstall = false,
                installmentCount = 3,
                firstDueDate = LocalDate.of(2027, 1, 15),
                categoryId = "cat_exp_shopping",
            )
        ) as LedgerResult.Success).data

        assertEquals(47_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(9_000_00L, allTimeSummary().outstandingInstallmentsMinor)
        assertEquals(12_000_00L, allTimeSummary().netRecognizedExpensesMinor)

        // Pay partial installment of 1,500
        val payTxId = (engine.payInstallment(
            PayInstallmentRequest(
                planId = planId,
                principalAmountMinor = 1_500_00L,
                payingAccountId = bankId,
            )
        ) as LedgerResult.Success).data

        assertEquals(45_500_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(7_500_00L, allTimeSummary().outstandingInstallmentsMinor)
        val firstSlotAfterPay = db.obligationAndPlanningDao().getSchedulesForPlan(planId).first()
        assertEquals(InstallmentScheduleStatus.PARTIALLY_PAID, firstSlotAfterPay.status)
        assertEquals(1_500_00L, firstSlotAfterPay.paidAmountMinor)

        // Reverse that installment payment -> bank & schedule restore cleanly!
        assertTrue(engine.voidTransaction(payTxId, "Wrong account") is LedgerResult.Success)
        assertEquals(47_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(9_000_00L, allTimeSummary().outstandingInstallmentsMinor)
        val firstSlotAfterVoid = db.obligationAndPlanningDao().getSchedulesForPlan(planId).first()
        assertEquals(0L, firstSlotAfterVoid.paidAmountMinor)
        assertNotEquals(InstallmentScheduleStatus.PAID, firstSlotAfterVoid.status)

        // Loan repayment reversal restores loan status & receivable
        val loanId = (engine.createLoan(
            CreateLoanRequest(
                direction = LoanDirection.OWED_TO_ME,
                counterpartyName = "Ruwan",
                principalMinor = 5_000_00L,
                accountId = bankId,
            )
        ) as LedgerResult.Success).data
        val repayTxId = (engine.recordLoanRepayment(
            RecordLoanRepaymentRequest(
                loanId = loanId,
                principalPaidMinor = 5_000_00L,
                accountId = bankId,
            )
        ) as LedgerResult.Success).data
        assertEquals(LoanStatus.SETTLED, db.obligationAndPlanningDao().getLoanById(loanId)?.status)

        assertTrue(engine.voidTransaction(repayTxId, "Bounced transfer") is LedgerResult.Success)
        assertEquals(LoanStatus.ACTIVE, db.obligationAndPlanningDao().getLoanById(loanId)?.status)
        assertEquals(5_000_00L, allTimeSummary().totalOutstandingReceivablesMinor)

        assertDoubleEntryInvariantHolds()
    }

    @Test
    fun safeToSpendAndSavingsReservationAndRestartPersistence() = runTest {
        val dbFile = File(context.cacheDir, "walletora_persistence_test.db").apply { delete() }
        val persistentDb = Room.databaseBuilder(context, WalletoraDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        try {
            WalletoraDatabaseSeeder(persistentDb).ensureSeeded(baseTime)
            val pEngine = FinancialLedgerEngine(persistentDb, clockMillis = { baseTime })

            val bankId = (pEngine.createAccountWithOpeningBalance(
                CreateAccountRequest(
                    bankName = "HNB",
                    nickname = "HNB Main",
                    accountType = AccountType.SAVINGS,
                    openingBalanceMinor = 10_000_00L,
                    openingBalanceDateMillis = baseTime,
                )
            ) as LedgerResult.Success).data

            // Create virtual savings goal of 6,000 and reserve 4,000
            val goalId = "goal_emergency"
            persistentDb.obligationAndPlanningDao().upsertSavingsGoal(
                com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity(
                    id = goalId,
                    name = "Emergency Fund",
                    targetAmountMinor = 6_000_00L,
                    isVirtualReservation = true,
                    createdAtMillis = baseTime,
                    updatedAtMillis = baseTime,
                )
            )
            assertTrue(pEngine.allocateSavingsGoal(goalId, 4_000_00L) is LedgerResult.Success)
            // Cannot silently reserve more than remaining eligible 6,000
            assertTrue(pEngine.allocateSavingsGoal(goalId, 7_000_00L) is LedgerResult.ValidationError)

            // Upcoming recurring bill of 8,000 due in 5 days -> Safe-to-spend = 10,000 - 8,000 - 4,000 = -2,000 (shortage!)
            assertTrue(
                pEngine.createRecurringBill(
                    CreateRecurringBillRequest(
                        name = "Rent",
                        categoryId = "cat_exp_utilities",
                        expectedAmountMinor = 8_000_00L,
                        frequency = RecurrenceFrequency.MONTHLY,
                        firstDueDate = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(baseTime), java.time.ZoneId.systemDefault()).plusDays(5),
                    )
                ) is LedgerResult.Success
            )
            val sts = SafeToSpendCalculator.calculate(
                availableLiquidBalanceMinor = persistentDb.ledgerDao().getAccountBalanceMinor(bankId),
                installmentSchedules = persistentDb.obligationAndPlanningDao().getAllInstallmentSchedules(),
                billOccurrences = persistentDb.obligationAndPlanningDao().getAllBillOccurrences(),
                recurringBillsById = persistentDb.obligationAndPlanningDao().getAllRecurringBills().associateBy { it.id },
                loans = persistentDb.obligationAndPlanningDao().getAllLoans(),
                loanRepayments = persistentDb.obligationAndPlanningDao().getAllLoanRepayments(),
                savingsGoals = persistentDb.obligationAndPlanningDao().getAllSavingsGoals(),
                savingsAllocations = persistentDb.obligationAndPlanningDao().getAllSavingsAllocations(),
                nowMillis = baseTime,
                horizonDays = 30,
            )
            assertEquals(-2_000_00L, sts.safeToSpendMinor)

            // Simulate full app restart: close DB and reopen from same file
            persistentDb.close()
            val reopenedDb = Room.databaseBuilder(context, WalletoraDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            try {
                assertEquals(10_000_00L, reopenedDb.ledgerDao().getAccountBalanceMinor(bankId))
                assertEquals(4_000_00L, reopenedDb.obligationAndPlanningDao().getReservedAmountForGoal(goalId))
                assertEquals(1, reopenedDb.obligationAndPlanningDao().getAllRecurringBills().size)
            } finally {
                reopenedDb.close()
            }
        } finally {
            dbFile.delete()
        }
    }
}
