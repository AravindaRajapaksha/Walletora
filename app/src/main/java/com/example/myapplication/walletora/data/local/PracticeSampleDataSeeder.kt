package com.example.myapplication.walletora.data.local

import androidx.room.withTransaction
import com.example.myapplication.walletora.data.local.entity.BudgetEntity
import com.example.myapplication.walletora.data.local.entity.CardEntity
import com.example.myapplication.walletora.data.local.entity.RecipientEntity
import com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity
import com.example.myapplication.walletora.di.WorkspaceEnvironment
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.ledger.CreateAccountRequest
import com.example.myapplication.walletora.domain.ledger.CreateInstallmentPlanRequest
import com.example.myapplication.walletora.domain.ledger.CreateLoanRequest
import com.example.myapplication.walletora.domain.ledger.CreateRecurringBillRequest
import com.example.myapplication.walletora.domain.ledger.LedgerResult
import com.example.myapplication.walletora.domain.ledger.OnlineTransferMode
import com.example.myapplication.walletora.domain.ledger.PayInstallmentRequest
import com.example.myapplication.walletora.domain.ledger.RecordExpenseRequest
import com.example.myapplication.walletora.domain.ledger.RecordIncomeRequest
import com.example.myapplication.walletora.domain.ledger.RecordOnlineTransactionRequest
import com.example.myapplication.walletora.domain.ledger.RecordTransferRequest
import com.example.myapplication.walletora.domain.ledger.UpdateOpeningBalanceRequest
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.BudgetPeriod
import com.example.myapplication.walletora.domain.model.CardType
import com.example.myapplication.walletora.domain.model.LoanDirection
import com.example.myapplication.walletora.domain.model.PaymentMethod
import com.example.myapplication.walletora.domain.model.RecurrenceFrequency
import com.example.myapplication.walletora.domain.model.SystemAccountIds
import com.example.myapplication.walletora.domain.model.TransactionType
import com.example.myapplication.walletora.domain.model.WorkspaceMode

/**
 * Generates realistic Sri Lankan demonstration data EXCLUSIVELY inside the isolated
 * Practice Workspace. Throws [IllegalStateException] if ever invoked against the
 * Personal Workspace so fabricated sample data can never contaminate real records.
 */
object PracticeSampleDataSeeder {

    suspend fun loadSampleDataset(
        practiceWorkspace: WorkspaceEnvironment,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        check(practiceWorkspace.mode == WorkspaceMode.PRACTICE) {
            "Sample data can ONLY be seeded into the isolated Practice Workspace."
        }

        val db = practiceWorkspace.database
        val engine = practiceWorkspace.ledgerEngine
        val repo = practiceWorkspace.repository
        val seeder = practiceWorkspace.seeder

        // Start from a clean Practice Workspace before populating deterministic sample data
        db.withTransaction {
            db.clearAllTables()
            seeder.ensureSeeded(nowMillis)
        }
        practiceWorkspace.attachmentStore.clearAllAttachments()

        val today = RecurrenceDateCalculator.millisToLocalDate(nowMillis)
        fun dayMillis(daysOffset: Long): Long =
            RecurrenceDateCalculator.localDateToStartOfDayMillis(today.plusDays(daysOffset)) + 10 * 3_600_000L

        val openDate20 = dayMillis(-20)

        // 1. Default Cash Wallet opening balance (LKR 8,500)
        engine.updateAccountOpeningBalance(
            UpdateOpeningBalanceRequest(
                accountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                newOpeningBalanceMinor = 850_000L,
                newOpeningBalanceDateMillis = openDate20,
                confirmHistoricalImpact = true,
            )
        )

        // 2. Sample Bank Accounts & Credit Card
        val sampathRes = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Sample Sampath Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 14_500_000L, // LKR 145,000
                openingBalanceDateMillis = openDate20,
                maskedAccountEnding = "4821",
                colorHex = 0xFF3730A3L,
                notes = "Practice sample primary bank account",
                idempotencyKey = "practice_acc_sampath",
            )
        )
        val sampathId = (sampathRes as LedgerResult.Success).data

        val bocRes = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Bank of Ceylon (BOC)",
                nickname = "Sample BOC Current",
                accountType = AccountType.CURRENT,
                openingBalanceMinor = 6_200_000L, // LKR 62,000
                openingBalanceDateMillis = openDate20,
                maskedAccountEnding = "9034",
                colorHex = 0xFF2563EBL,
                notes = "Practice sample bill payments account",
                idempotencyKey = "practice_acc_boc",
            )
        )
        val bocId = (bocRes as LedgerResult.Success).data

        val hnbCcRes = engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Hatton National Bank (HNB)",
                nickname = "Sample HNB Visa",
                accountType = AccountType.CREDIT_CARD,
                openingBalanceMinor = 1_250_000L, // LKR 12,500 existing debt
                openingBalanceDateMillis = openDate20,
                maskedAccountEnding = "7712",
                colorHex = 0xFF4F46E5L,
                creditLimitMinor = 15_000_000L,
                statementDayOfMonth = 20,
                paymentDueDayOfMonth = 10,
                manualMinimumPaymentMinor = 150_000L,
                notes = "Practice sample credit card",
                idempotencyKey = "practice_acc_hnb_cc",
            )
        )
        val hnbCcId = (hnbCcRes as LedgerResult.Success).data

        // Linked Debit Card
        repo.saveCard(
            CardEntity(
                id = "practice_card_sampath_debit",
                cardNickname = "Sampath Visa Debit",
                linkedAccountId = sampathId,
                cardType = CardType.DEBIT,
                cardNetwork = "Visa",
                lastFourDigits = "4821",
                colorHex = 0xFF3730A3L,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            )
        )

        // Saved Recipient
        val recipientId = "practice_recipient_landlord"
        repo.saveRecipient(
            RecipientEntity(
                id = recipientId,
                name = "Kamal Perera (Sample)",
                bankName = "Commercial Bank",
                maskedAccountEnding = "6641",
                defaultCategoryId = "cat_exp_bills",
                notes = "Practice saved recipient",
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            )
        )

        // 3. Salary Income (LKR 185,000)
        engine.recordIncome(
            RecordIncomeRequest(
                amountMinor = 18_500_000L,
                categoryId = "cat_inc_salary",
                receivingAccountId = sampathId,
                sourceName = "Sample Employer Ltd",
                occurredAtMillis = dayMillis(-12),
                notes = "Practice monthly salary",
                idempotencyKey = "practice_inc_salary",
            )
        )

        // 4. ATM Withdrawal (LKR 10,000 + LKR 50 fee)
        engine.recordInternalTransfer(
            RecordTransferRequest(
                transactionType = TransactionType.ATM_WITHDRAWAL,
                fromAccountId = sampathId,
                toAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                amountMinor = 1_000_000L,
                feeMinor = 5_000L,
                occurredAtMillis = dayMillis(-9),
                notes = "Sample ATM withdrawal",
                idempotencyKey = "practice_atm_1",
            )
        )

        // 5. Everyday Expenses (Cash, Debit Card, Online Bank Transfer, Credit Card)
        engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 945_000L,
                categoryId = "cat_exp_groceries",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = sampathId,
                linkedCardId = "practice_card_sampath_debit",
                merchantOrRecipient = "Keells Super (Sample)",
                occurredAtMillis = dayMillis(-7),
                notes = "Weekly groceries",
                idempotencyKey = "practice_exp_groceries",
            )
        )
        engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 320_000L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.CASH,
                sourceAccountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                merchantOrRecipient = "Colombo Cafe (Sample)",
                occurredAtMillis = dayMillis(-4),
                notes = "Lunch with colleagues",
                idempotencyKey = "practice_exp_food",
            )
        )
        engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 750_000L,
                categoryId = "cat_exp_fuel",
                paymentMethod = PaymentMethod.CREDIT_CARD,
                sourceAccountId = hnbCcId,
                merchantOrRecipient = "Ceypetco Filling Station (Sample)",
                occurredAtMillis = dayMillis(-2),
                notes = "Full tank fuel",
                idempotencyKey = "practice_exp_fuel",
            )
        )
        engine.recordOnlineBankTransaction(
            RecordOnlineTransactionRequest(
                mode = OnlineTransferMode.EXTERNAL_EXPENSE,
                senderAccountId = sampathId,
                senderName = "Practice User",
                receiverName = "Kamal Perera (Sample)",
                receiverBankName = "Commercial Bank",
                receiverAccountEnding = "6641",
                recipientId = recipientId,
                amountMinor = 3_500_000L,
                feeMinor = 2_500L,
                categoryId = "cat_exp_bills",
                occurredAtMillis = dayMillis(-5),
                notes = "Monthly apartment rent",
                idempotencyKey = "practice_transfer_rent",
            )
        )

        // 6. KOKO 3-Installment Plan + First Installment Paid
        val kokoRes = engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "TechZone LK (Sample)",
                productName = "Noise-Cancelling Headphones",
                totalPurchaseAmountMinor = 3_600_000L, // LKR 36,000
                downPaymentMinor = 0L,
                installmentCount = 3,
                purchaseDateMillis = dayMillis(-15),
                firstDueDate = today.plusDays(-10),
                intervalDays = 30,
                preferredAccountId = sampathId,
                categoryId = "cat_exp_shopping",
                notes = "Practice KOKO 3x plan",
                idempotencyKey = "practice_koko_plan",
            )
        )
        if (kokoRes is LedgerResult.Success) {
            val firstSched = db.obligationAndPlanningDao().getSchedulesForPlan(kokoRes.data).firstOrNull()
            if (firstSched != null) {
                engine.payInstallment(
                    PayInstallmentRequest(
                        planId = kokoRes.data,
                        scheduleId = firstSched.id,
                        principalAmountMinor = firstSched.expectedAmountMinor,
                        payingAccountId = sampathId,
                        paymentMethod = PaymentMethod.DEBIT_CARD,
                        paidAtMillis = dayMillis(-8),
                        notes = "1st KOKO installment paid",
                        idempotencyKey = "practice_koko_pay_1",
                    )
                )
            }
        }

        // 7. Sample Personal Loan (Money Owed To Me)
        engine.createLoan(
            CreateLoanRequest(
                direction = LoanDirection.OWED_TO_ME,
                counterpartyName = "Nimal Silva (Sample)",
                loanType = "Personal",
                principalMinor = 1_500_000L, // LKR 15,000
                accountId = bocId,
                loanDateMillis = dayMillis(-6),
                dueDateMillis = dayMillis(24),
                notes = "Practice personal loan",
                idempotencyKey = "practice_loan_1",
            )
        )

        // 8. Sample Recurring Bill
        engine.createRecurringBill(
            CreateRecurringBillRequest(
                name = "Electricity Bill — CEB (Sample)",
                categoryId = "cat_exp_bills",
                expectedAmountMinor = 680_000L,
                frequency = RecurrenceFrequency.MONTHLY,
                firstDueDate = today.plusDays(5),
                preferredAccountId = bocId,
                notes = "Practice monthly utility bill",
            )
        )

        // 9. Sample Monthly Budget & Savings Goal
        repo.saveBudget(
            BudgetEntity(
                id = "practice_budget_food",
                name = "Food & Groceries (Sample)",
                categoryId = "cat_exp_food",
                period = BudgetPeriod.MONTHLY,
                limitMinor = 3_500_000L,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            )
        )
        val goalId = "practice_goal_emergency"
        repo.saveSavingsGoal(
            SavingsGoalEntity(
                id = goalId,
                name = "Emergency Reserve (Sample)",
                targetAmountMinor = 20_000_000L,
                targetDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(today.plusMonths(6)),
                colorHex = 0xFF3730A3L,
                linkedAccountId = sampathId,
                isVirtualReservation = true,
                notes = "Practice virtual savings reservation",
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            )
        )
        engine.allocateSavingsGoal(
            goalId = goalId,
            signedAmountMinor = 2_500_000L,
            notes = "Initial practice savings allocation",
            idempotencyKey = "practice_goal_alloc_1",
        )
    }
}
