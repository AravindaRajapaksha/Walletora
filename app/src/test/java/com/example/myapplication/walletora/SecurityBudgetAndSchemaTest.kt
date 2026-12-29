package com.example.myapplication.walletora

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.security.KeystoreCryptoManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SecurityBudgetAndSchemaTest {

    @Test
    fun budgetSpendingExcludesInternalTransfersAndPrincipalRepayments() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = WalletoraDatabase.createInMemoryForTest(context)
        try {
            val now = System.currentTimeMillis()
            WalletoraDatabaseSeeder(db).ensureSeeded(now)
            val engine = FinancialLedgerEngine(db, clockMillis = { now })

            val bankId = (engine.createAccountWithOpeningBalance(
                CreateAccountRequest(
                    bankName = "HNB",
                    nickname = "HNB Main",
                    accountType = AccountType.SAVINGS,
                    openingBalanceMinor = 50_000_00L,
                    openingBalanceDateMillis = now,
                )
            ) as LedgerResult.Success).data

            // 1. ATM withdrawal 5,000 -> MUST NOT count toward budget
            assertTrue(
                engine.recordInternalTransfer(
                    RecordTransferRequest(
                        transactionType = TransactionType.ATM_WITHDRAWAL,
                        fromAccountId = bankId,
                        toAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                        amountMinor = 5_000_00L,
                        occurredAtMillis = now,
                    )
                ) is LedgerResult.Success
            )

            // 2. Lend 4,000 -> MUST NOT count toward budget
            assertTrue(
                engine.createLoan(
                    CreateLoanRequest(
                        direction = LoanDirection.OWED_TO_ME,
                        counterpartyName = "Saman",
                        principalMinor = 4_000_00L,
                        accountId = bankId,
                        loanDateMillis = now,
                    )
                ) is LedgerResult.Success
            )

            // 3. Pay existing KOKO installment 3,000 -> MUST NOT count toward budget
            val kokoId = (engine.createInstallmentPlan(
                CreateInstallmentPlanRequest(
                    providerName = "KOKO",
                    merchantName = "Singer",
                    productName = "Fan",
                    totalPurchaseAmountMinor = 9_000_00L,
                    isExistingPreInstall = true,
                    purchaseDateMillis = now,
                    installmentCount = 3,
                    firstDueDate = LocalDate.now().plusDays(10),
                )
            ) as LedgerResult.Success).data
            assertTrue(
                engine.payInstallment(
                    PayInstallmentRequest(
                        planId = kokoId,
                        principalAmountMinor = 3_000_00L,
                        payingAccountId = bankId,
                        paidAtMillis = now,
                    )
                ) is LedgerResult.Success
            )

            // 4. Actual Food expense 800 + Refund 200 -> Net recognized food expense = 600
            assertTrue(
                engine.recordExpense(
                    RecordExpenseRequest(
                        amountMinor = 800_00L,
                        categoryId = "cat_exp_food",
                        paymentMethod = PaymentMethod.CASH,
                        sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                        occurredAtMillis = now,
                    )
                ) is LedgerResult.Success
            )
            assertTrue(
                engine.recordRefund(
                    RecordRefundRequest(
                        amountMinor = 200_00L,
                        receivingAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                        categoryId = "cat_exp_food",
                        occurredAtMillis = now,
                    )
                ) is LedgerResult.Success
            )

            val (monthRange, _) = DateRangeCalculator.resolveBudgetPeriod(BudgetPeriod.MONTHLY)
            val posted = db.ledgerDao().getAllPostedTransactionsWithPostings()
            val overallSpent = ReportingCalculator.computeBudgetSpentMinor(posted, null, monthRange)
            val foodSpent = ReportingCalculator.computeBudgetSpentMinor(posted, "cat_exp_food", monthRange)

            assertEquals(600_00L, overallSpent)
            assertEquals(600_00L, foodSpent)
        } finally {
            db.close()
        }
    }

    @Test
    fun recurringBillPartialPaymentAndReversalRestoresOccurrenceCleanly() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = WalletoraDatabase.createInMemoryForTest(context)
        try {
            val now = System.currentTimeMillis()
            WalletoraDatabaseSeeder(db).ensureSeeded(now)
            val engine = FinancialLedgerEngine(db, clockMillis = { now })

            val bankId = (engine.createAccountWithOpeningBalance(
                CreateAccountRequest(
                    bankName = "Commercial Bank",
                    nickname = "ComBank",
                    accountType = AccountType.SAVINGS,
                    openingBalanceMinor = 20_000_00L,
                    openingBalanceDateMillis = now,
                )
            ) as LedgerResult.Success).data

            val billId = (engine.createRecurringBill(
                CreateRecurringBillRequest(
                    name = "SLT Fiber",
                    categoryId = "cat_exp_utilities",
                    expectedAmountMinor = 5_000_00L,
                    isVariableAmount = true,
                    frequency = RecurrenceFrequency.MONTHLY,
                    firstDueDate = LocalDate.now(),
                    preferredAccountId = bankId,
                )
            ) as LedgerResult.Success).data

            // Never auto-deducts when due date arrives
            engine.syncAllRecurringBillOccurrences()
            assertEquals(20_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))

            val occ = db.obligationAndPlanningDao().getAllBillOccurrences().first { it.billId == billId }
            val payTxId = (engine.confirmBillOccurrencePayment(
                ConfirmBillOccurrenceRequest(
                    occurrenceId = occ.id,
                    actualAmountMinor = 2_000_00L,
                    accountId = bankId,
                    markFullySettled = false,
                    paidAtMillis = now,
                )
            ) as LedgerResult.Success).data

            assertEquals(18_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
            assertEquals(BillOccurrenceStatus.PARTIALLY_PAID, db.obligationAndPlanningDao().getBillOccurrenceById(occ.id)?.status)

            // Reversing the bill payment restores bank balance and occurrence status
            assertTrue(engine.voidTransaction(payTxId, "Reversed bill") is LedgerResult.Success)
            assertEquals(20_000_00L, db.ledgerDao().getAccountBalanceMinor(bankId))
            assertEquals(BillOccurrenceStatus.PENDING, db.obligationAndPlanningDao().getBillOccurrenceById(occ.id)?.status)
            assertEquals(0L, db.obligationAndPlanningDao().getBillOccurrenceById(occ.id)?.actualPaidAmountMinor)
        } finally {
            db.close()
        }
    }

    @Test
    fun saltedPinVerifierAndConstantTimeComparisonWorkSecurely() {
        val crypto = KeystoreCryptoManager(context = null)
        val salt = crypto.generateRandomBytes(16)
        val hash1 = crypto.hashPinVerifier("482910".toCharArray(), salt)
        val hashSame = crypto.hashPinVerifier("482910".toCharArray(), salt)
        val hashWrong = crypto.hashPinVerifier("482911".toCharArray(), salt)

        assertTrue(crypto.constantTimeEquals(hash1, hashSame))
        assertFalse(crypto.constantTimeEquals(hash1, hashWrong))

        // Different salt produces different hash for same PIN
        val salt2 = crypto.generateRandomBytes(16)
        val hashOtherSalt = crypto.hashPinVerifier("482910".toCharArray(), salt2)
        assertFalse(crypto.constantTimeEquals(hash1, hashOtherSalt))
    }

    @Test
    fun exportedRoomSchemaV1ExistsForFutureMigrations() {
        val schemaFile = File("schemas/com.example.myapplication.walletora.data.local.WalletoraDatabase/1.json")
        assertTrue("Room schema v1 JSON must be exported for tested migrations", schemaFile.exists())
        val content = schemaFile.readText()
        assertTrue(content.contains("transaction_headers"))
        assertTrue(content.contains("ledger_postings"))
        assertTrue(content.contains("installment_schedules"))
        assertTrue(content.contains("audit_events"))
    }
}
