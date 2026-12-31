package com.example.myapplication.walletora.domain.ledger

import androidx.room.withTransaction
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.entity.AccountEntity
import com.example.myapplication.walletora.data.local.entity.AttachmentEntity
import com.example.myapplication.walletora.data.local.entity.AuditEventEntity
import com.example.myapplication.walletora.data.local.entity.BillOccurrenceEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentPaymentEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentPlanEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentScheduleEntity
import com.example.myapplication.walletora.data.local.entity.LedgerPostingEntity
import com.example.myapplication.walletora.data.local.entity.LoanEntity
import com.example.myapplication.walletora.data.local.entity.LoanRepaymentEntity
import com.example.myapplication.walletora.data.local.entity.RecurringBillEntity
import com.example.myapplication.walletora.data.local.entity.SavingsAllocationEntity
import com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity
import com.example.myapplication.walletora.data.local.entity.TransactionHeaderEntity
import com.example.myapplication.walletora.data.local.entity.savingsMode
import com.example.myapplication.walletora.domain.calculator.InstallmentScheduleCalculator
import com.example.myapplication.walletora.domain.calculator.PlannedInstallmentSlot
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.model.AccountGroup
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.BillOccurrenceStatus
import com.example.myapplication.walletora.domain.model.InstallmentPlanStatus
import com.example.myapplication.walletora.domain.model.InstallmentScheduleStatus
import com.example.myapplication.walletora.domain.model.LoanDirection
import com.example.myapplication.walletora.domain.model.LoanStatus
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.PaymentMethod
import com.example.myapplication.walletora.domain.model.PostingRole
import com.example.myapplication.walletora.domain.model.RecurrenceFrequency
import com.example.myapplication.walletora.domain.model.SavingsAllocationType
import com.example.myapplication.walletora.domain.model.SavingsGoalMode
import com.example.myapplication.walletora.domain.model.SavingsGoalStatus
import com.example.myapplication.walletora.domain.model.SystemAccountIds
import com.example.myapplication.walletora.domain.model.TransactionPurpose
import com.example.myapplication.walletora.domain.model.TransactionStatus
import com.example.myapplication.walletora.domain.model.TransactionType
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

sealed class LedgerResult<out T> {
    data class Success<T>(val data: T, val duplicateSkipped: Boolean = false) : LedgerResult<T>()
    data class ValidationError(val message: String) : LedgerResult<Nothing>()
}

enum class OnlineTransferMode {
    EXTERNAL_EXPENSE,
    INTERNAL_TRANSFER,
    LOAN_GIVEN,
    DEBT_REPAYMENT,
}

data class CreateAccountRequest(
    val bankName: String,
    val nickname: String,
    val accountType: AccountType,
    val openingBalanceMinor: Long = 0L,
    val openingBalanceDateMillis: Long = System.currentTimeMillis(),
    val currency: String = Money.DEFAULT_CURRENCY,
    val maskedAccountEnding: String? = null,
    val colorHex: Long = 0xFF3730A3,
    val notes: String? = null,
    val creditLimitMinor: Long? = null,
    val statementDayOfMonth: Int? = null,
    val paymentDueDayOfMonth: Int? = null,
    val manualStatementBalanceMinor: Long? = null,
    val manualMinimumPaymentMinor: Long? = null,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class UpdateOpeningBalanceRequest(
    val accountId: String,
    val newOpeningBalanceMinor: Long,
    val newOpeningBalanceDateMillis: Long,
    val reason: String? = null,
    val confirmHistoricalImpact: Boolean = false,
)

data class OpeningBalanceImpactPreview(
    val account: AccountEntity,
    val currentOpeningBalanceMinor: Long,
    val currentOpeningDateMillis: Long,
    val currentBalanceMinor: Long,
    val projectedNewBalanceMinor: Long,
    val balanceDeltaMinor: Long,
    val subsequentTransactionCount: Int,
    val transactionsBeforeNewDateCount: Int,
    val earliestNonOpeningTxMillis: Long?,
    val willCauseNegativeHistoricalBalance: Boolean,
    val historicalWarningMessage: String?,
)

data class AccountDeletionImpact(
    val account: AccountEntity,
    val currentBalanceMinor: Long,
    val totalTransactionCount: Int,
    val nonOpeningTransactionCount: Int,
    val openingBalanceOnly: Boolean,
    val linkedCardCount: Int,
    val linkedTransferCount: Int,
    val linkedInstallmentPlanCount: Int,
    val linkedLoanCount: Int,
    val linkedRecurringBillCount: Int,
    val linkedSavingsGoalCount: Int,
    val attachmentCount: Int,
    val canSafelyDeletePermanently: Boolean,
    val requiresCascadeConfirmation: Boolean,
    val blockingReasons: List<String>,
    val cascadeSummaryItems: List<String>,
)

data class AccountDeletionSummary(
    val accountId: String,
    val accountNickname: String,
    val deletedTransactionCount: Int,
    val deletedCardCount: Int,
    val deletedAttachments: List<AttachmentEntity>,
)

data class AccountClearSummary(
    val accountId: String,
    val accountNickname: String,
    val clearedTransactionCount: Int,
    val clearedTransferCount: Int,
    val deletedAttachments: List<AttachmentEntity>,
)

data class TransactionDeletionSummary(
    val transactionId: String,
    val label: String,
    val deletedAttachments: List<AttachmentEntity>,
)

data class HistoryClearSummary(
    val clearedTransactionCount: Int,
    val deletedAttachments: List<AttachmentEntity>,
)

object BalanceAdjustmentReasons {
    val presets: List<String> = listOf(
        "Balance correction",
        "Incorrect opening balance",
        "Missing transactions",
        "Testing data correction",
        "Other",
    )
}

data class RecordExpenseRequest(
    val amountMinor: Long,
    val feeMinor: Long = 0L,
    val categoryId: String?,
    val paymentMethod: PaymentMethod,
    val sourceAccountId: String,
    val linkedCardId: String? = null,
    val merchantOrRecipient: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val notes: String? = null,
    val referenceNumber: String? = null,
    val allowNegativeBalance: Boolean = false,
    val allowPredatingOpening: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

/**
 * Records an expense that a friend paid on the user's behalf.
 *
 * Double-entry behavior:
 * - Debit SYS_EXPENSE (+amountMinor) so Expense Reports, Category charts, and Budgets include it.
 * - Credit SYS_LOANS_PAYABLE (-amountMinor) and create/increment an I_OWE LoanEntity for the friend.
 * - Zero change to the user's Cash Wallet or Bank balances until repayment is recorded.
 */
data class RecordFriendPaidExpenseRequest(
    val amountMinor: Long,
    val categoryId: String?,
    val friendName: String,
    val existingLoanId: String? = null,
    val merchantOrRecipient: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val dueDateMillis: Long? = null,
    val notes: String? = null,
    val referenceNumber: String? = null,
    val reminderEnabled: Boolean = true,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class CreateSavingsGoalRequest(
    val name: String,
    val targetAmountMinor: Long,
    val mode: SavingsGoalMode = SavingsGoalMode.SEPARATE_RESERVE,
    val linkedAccountId: String? = null,
    val initialSavedMinor: Long = 0L,
    val initialSavedSourceAccountId: String? = null, // null = already saved before Walletora (no account deduction)
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val allowPredatingOpening: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

/**
 * Spends directly from a Separate Savings Reserve (Piggy Bank / Jar) without touching Cash Wallet
 * or Bank balances while accurately recognizing the expense in Reports and Budgets.
 */
data class SpendFromSavingsRequest(
    val goalId: String,
    val amountMinor: Long,
    val categoryId: String?,
    val merchantOrRecipient: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val notes: String? = null,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class RecordBatchExpenseItem(
    val description: String,
    val amountMinor: Long,
    val feeMinor: Long = 0L,
    val categoryId: String?,
    val paymentMethod: PaymentMethod,
    val sourceAccountId: String,
    val linkedCardId: String? = null,
    val merchantOrRecipient: String? = null,
    val occurredAtMillis: Long,
    val notes: String? = null,
    val referenceNumber: String? = null,
    val friendName: String? = null,
    val existingLoanId: String? = null,
    val dueDateMillis: Long? = null,
)

data class RecordExpenseBatchRequest(
    val batchId: String = UUID.randomUUID().toString(),
    val items: List<RecordBatchExpenseItem>,
    val allowNegativeBalance: Boolean = false,
    val allowPredatingOpening: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class BatchExpenseResult(
    val batchId: String,
    val transactionIds: List<String>,
)

data class RecordOnlineTransactionRequest(
    val mode: OnlineTransferMode,
    val senderAccountId: String,
    val senderName: String? = null,
    val receiverName: String,
    val receiverBankName: String? = null,
    val receiverAccountEnding: String? = null,
    val destinationAccountId: String? = null, // Required for INTERNAL_TRANSFER
    val linkedLoanIdForRepayment: String? = null, // Required for DEBT_REPAYMENT
    val recipientId: String? = null,
    val amountMinor: Long,
    val feeMinor: Long = 0L,
    val categoryId: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val dueDateMillisForLoan: Long? = null,
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val allowPredatingOpening: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class RecordIncomeRequest(
    val amountMinor: Long,
    val categoryId: String?,
    val receivingAccountId: String,
    val sourceName: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowPredatingOpening: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class RecordTransferRequest(
    val transactionType: TransactionType = TransactionType.INTERNAL_TRANSFER,
    val fromAccountId: String,
    val toAccountId: String,
    val amountMinor: Long,
    val feeMinor: Long = 0L,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val allowPredatingOpening: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class RecordRefundRequest(
    val amountMinor: Long,
    val receivingAccountId: String,
    val categoryId: String? = null,
    val merchantOrRecipient: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowPredatingOpening: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class CreateLoanRequest(
    val direction: LoanDirection,
    val counterpartyName: String,
    val loanType: String = "Personal",
    val principalMinor: Long,
    val isExistingPreInstall: Boolean = false,
    val accountId: String? = null, // Required when isExistingPreInstall == false
    val loanDateMillis: Long = System.currentTimeMillis(),
    val dueDateMillis: Long? = null,
    val preferredAccountId: String? = null,
    val reminderEnabled: Boolean = true,
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class RecordLoanRepaymentRequest(
    val loanId: String,
    val principalPaidMinor: Long,
    val interestMinor: Long = 0L,
    val feeMinor: Long = 0L,
    val accountId: String,
    val paymentMethod: PaymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
    val paidAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class RecordCreditCardRepaymentRequest(
    val creditCardAccountId: String,
    val payingAccountId: String,
    val amountMinor: Long,
    val feeMinor: Long = 0L,
    val paymentMethod: PaymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class CreateInstallmentPlanRequest(
    val providerName: String,
    val merchantName: String,
    val productName: String,
    val totalPurchaseAmountMinor: Long,
    val downPaymentMinor: Long = 0L,
    val downPaymentAccountId: String? = null,
    val isExistingPreInstall: Boolean = false,
    val purchaseDateMillis: Long = System.currentTimeMillis(),
    val customScheduleSlots: List<PlannedInstallmentSlot>? = null,
    val installmentCount: Int = 3,
    val firstDueDate: LocalDate = LocalDate.now().plusDays(30),
    val intervalDays: Int = 30,
    val preferredAccountId: String? = null,
    val categoryId: String? = null,
    val reminderLeadDaysCsv: String = "7,3,1,0",
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class PayInstallmentRequest(
    val planId: String,
    val scheduleId: String? = null, // If null, applies to earliest unpaid schedules (supports early/partial/extra)
    val principalAmountMinor: Long,
    val feeMinor: Long = 0L,
    val payingAccountId: String,
    val paymentMethod: PaymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
    val paidAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class CreateRecurringBillRequest(
    val name: String,
    val categoryId: String?,
    val expectedAmountMinor: Long,
    val isVariableAmount: Boolean = false,
    val frequency: RecurrenceFrequency,
    val customIntervalDays: Int? = null,
    val firstDueDate: LocalDate,
    val preferredAccountId: String? = null,
    val reminderLeadDaysCsv: String = "3,1,0",
    val isExpectedIncome: Boolean = false,
    val notes: String? = null,
)

data class ConfirmBillOccurrenceRequest(
    val occurrenceId: String,
    val actualAmountMinor: Long,
    val accountId: String,
    val paymentMethod: PaymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
    val paidAtMillis: Long = System.currentTimeMillis(),
    val markFullySettled: Boolean = true,
    val referenceNumber: String? = null,
    val notes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

data class EditTransactionRequest(
    val originalTransactionId: String,
    val newAmountMinor: Long,
    val newCategoryId: String?,
    val newPaymentMethod: PaymentMethod,
    val newSourceAccountId: String,
    val newDestinationAccountId: String? = null,
    val newMerchantOrRecipient: String? = null,
    val newOccurredAtMillis: Long,
    val newReferenceNumber: String? = null,
    val newNotes: String? = null,
    val allowNegativeBalance: Boolean = false,
    val allowPredatingOpening: Boolean = false,
)

/**
 * Single centralized double-entry financial ledger engine.
 *
 * All accounts, transactions, loans, credit cards, KOKO installments, recurring bills,
 * reconciliations, edits, and voids flow through this engine atomically inside Room transactions.
 */
class FinancialLedgerEngine(
    private val database: WalletoraDatabase,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val coreDao get() = database.coreDao()
    private val ledgerDao get() = database.ledgerDao()
    private val obligationDao get() = database.obligationAndPlanningDao()

    suspend fun createAccountWithOpeningBalance(request: CreateAccountRequest): LedgerResult<String> {
        if (request.nickname.isBlank()) return LedgerResult.ValidationError("Account nickname is required")
        if (request.bankName.isBlank()) return LedgerResult.ValidationError("Bank or wallet name is required")
        checkNotFutureCompletedDate(request.openingBalanceDateMillis, "Opening balance date")?.let {
            return LedgerResult.ValidationError(it)
        }
        if (request.openingBalanceMinor < 0L && request.accountType == AccountType.CREDIT_CARD) {
            return LedgerResult.ValidationError("Existing credit card debt cannot be negative")
        }
        if (request.accountType == AccountType.CREDIT_CARD && (request.creditLimitMinor == null || request.creditLimitMinor <= 0L)) {
            return LedgerResult.ValidationError("Credit limit must be greater than zero")
        }
        if (request.accountType == AccountType.SYSTEM_CONTROL) {
            return LedgerResult.ValidationError("Cannot create a system control account")
        }

        return database.withTransaction {
            val accountId = request.idempotencyKey.trim().ifBlank { UUID.randomUUID().toString() }
            val existingAccount = coreDao.getAccountById(accountId)
            if (existingAccount != null) {
                return@withTransaction LedgerResult.Success(existingAccount.id, duplicateSkipped = true)
            }
            val existingOpeningTx = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existingOpeningTx?.relatedEntityId != null) {
                return@withTransaction LedgerResult.Success(existingOpeningTx.relatedEntityId, duplicateSkipped = true)
            }

            val now = clockMillis()
            // Opening balance represents the balance at the beginning of the selected calendar date
            // before transactions recorded for that day.
            val openingStartOfDayMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(
                RecurrenceDateCalculator.millisToLocalDate(request.openingBalanceDateMillis)
            )
            val account = AccountEntity(
                id = accountId,
                bankName = request.bankName.trim(),
                nickname = request.nickname.trim(),
                accountType = request.accountType,
                accountGroup = request.accountType.group,
                currency = request.currency,
                openingBalanceDateMillis = openingStartOfDayMillis,
                maskedAccountEnding = request.maskedAccountEnding?.trim()?.takeLast(4)?.ifBlank { null },
                colorHex = request.colorHex,
                notes = request.notes?.trim()?.ifBlank { null },
                creditLimitMinor = request.creditLimitMinor,
                statementDayOfMonth = request.statementDayOfMonth?.coerceIn(1, 31),
                paymentDueDayOfMonth = request.paymentDueDayOfMonth?.coerceIn(1, 31),
                manualStatementBalanceMinor = request.manualStatementBalanceMinor,
                manualMinimumPaymentMinor = request.manualMinimumPaymentMinor,
                isDefaultCashWallet = false,
                isArchived = false,
                isSystem = false,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            coreDao.upsertAccount(account)

            if (request.openingBalanceMinor != 0L) {
                val txId = UUID.randomUUID().toString()
                val postings = if (request.accountType == AccountType.CREDIT_CARD) {
                    // Existing debt on credit card: Debit Equity (+), Credit CreditCard Liability (-)
                    listOf(
                        posting(txId, SystemAccountIds.OPENING_EQUITY, request.openingBalanceMinor, PostingRole.EQUITY, now),
                        posting(txId, accountId, -request.openingBalanceMinor, PostingRole.LIABILITY, now),
                    )
                } else {
                    // Opening asset balance: Debit Asset (+), Credit Equity (-)
                    listOf(
                        posting(txId, accountId, request.openingBalanceMinor, PostingRole.PRINCIPAL, now),
                        posting(txId, SystemAccountIds.OPENING_EQUITY, -request.openingBalanceMinor, PostingRole.EQUITY, now),
                    )
                }
                insertBalancedHeaderAndPostings(
                    header = TransactionHeaderEntity(
                        id = txId,
                        idempotencyKey = request.idempotencyKey,
                        transactionType = TransactionType.OPENING_BALANCE,
                        purpose = TransactionPurpose.OPENING_OR_RECONCILIATION,
                        paymentMethod = if (request.accountType == AccountType.CASH_WALLET) PaymentMethod.CASH else PaymentMethod.OTHER,
                        status = TransactionStatus.POSTED,
                        currency = request.currency,
                        displayAmountMinor = kotlin.math.abs(request.openingBalanceMinor),
                        occurredAtMillis = openingStartOfDayMillis,
                        merchantOrRecipient = "Opening Balance — ${account.nickname}",
                        notes = request.notes?.trim()?.ifBlank { null },
                        relatedEntityType = "ACCOUNT",
                        relatedEntityId = accountId,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    ),
                    postings = postings,
                )
            }

            logAudit("ACCOUNT", accountId, "ACCOUNT_CREATED", "Created ${account.nickname} (${account.accountType.displayName})", now)
            LedgerResult.Success(accountId)
        }
    }

    /**
     * Safely updates an existing account's opening balance and/or opening balance date.
     * Requires explicit [UpdateOpeningBalanceRequest.confirmHistoricalImpact] confirmation whenever
     * historical transactions already exist on the account, never classifies opening balances as
     * earned income, and preserves full ledger audit history by reversing any prior opening entry.
     */
    suspend fun updateAccountOpeningBalance(request: UpdateOpeningBalanceRequest): LedgerResult<Unit> {
        return database.withTransaction {
            val account = coreDao.getAccountById(request.accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isSystem) return@withTransaction LedgerResult.ValidationError("System accounts cannot be modified")
            if (request.newOpeningBalanceMinor < 0L && account.accountType == AccountType.CREDIT_CARD) {
                return@withTransaction LedgerResult.ValidationError("Credit card opening debt cannot be negative")
            }
            checkNotFutureCompletedDate(request.newOpeningBalanceDateMillis, "Opening balance date")?.let {
                return@withTransaction LedgerResult.ValidationError(it)
            }

            val newOpeningStartOfDay = RecurrenceDateCalculator.localDateToStartOfDayMillis(
                RecurrenceDateCalculator.millisToLocalDate(request.newOpeningBalanceDateMillis)
            )
            val earliestNonOpening = ledgerDao.getEarliestNonOpeningTxMillisForAccount(account.id)
            if (earliestNonOpening != null && !request.confirmHistoricalImpact) {
                val earliestDate = RecurrenceDateCalculator.millisToLocalDate(earliestNonOpening)
                val targetDate = RecurrenceDateCalculator.millisToLocalDate(newOpeningStartOfDay)
                val extra = if (earliestDate.isBefore(targetDate)) {
                    " Note: recorded transactions already exist from $earliestDate (before $targetDate)."
                } else ""
                return@withTransaction LedgerResult.ValidationError(
                    "Updating the opening balance or date will affect existing historical transactions on ${account.nickname}.$extra Please confirm before continuing."
                )
            }

            val existingOpening = ledgerDao.getPostedOpeningBalanceHeaderForAccount(account.id)
            val cleanedReason = request.reason?.trim()?.ifBlank { null }
            if (existingOpening != null) {
                val voidRes = voidTransaction(
                    existingOpening.id,
                    reason = cleanedReason ?: "Opening balance updated",
                )
                if (voidRes is LedgerResult.ValidationError) return@withTransaction voidRes
            }

            val now = clockMillis()
            coreDao.upsertAccount(
                account.copy(
                    openingBalanceDateMillis = newOpeningStartOfDay,
                    updatedAtMillis = now,
                )
            )
            if (request.newOpeningBalanceMinor != 0L) {
                val txId = UUID.randomUUID().toString()
                val postings = if (account.accountType == AccountType.CREDIT_CARD) {
                    listOf(
                        posting(txId, SystemAccountIds.OPENING_EQUITY, request.newOpeningBalanceMinor, PostingRole.EQUITY, now),
                        posting(txId, account.id, -request.newOpeningBalanceMinor, PostingRole.LIABILITY, now),
                    )
                } else {
                    listOf(
                        posting(txId, account.id, request.newOpeningBalanceMinor, PostingRole.PRINCIPAL, now),
                        posting(txId, SystemAccountIds.OPENING_EQUITY, -request.newOpeningBalanceMinor, PostingRole.EQUITY, now),
                    )
                }
                insertBalancedHeaderAndPostings(
                    header = TransactionHeaderEntity(
                        id = txId,
                        idempotencyKey = "opening_update_${account.id}_$now",
                        transactionType = TransactionType.OPENING_BALANCE,
                        purpose = TransactionPurpose.OPENING_OR_RECONCILIATION,
                        paymentMethod = if (account.accountType == AccountType.CASH_WALLET) PaymentMethod.CASH else PaymentMethod.OTHER,
                        status = TransactionStatus.POSTED,
                        currency = account.currency,
                        displayAmountMinor = kotlin.math.abs(request.newOpeningBalanceMinor),
                        occurredAtMillis = newOpeningStartOfDay,
                        merchantOrRecipient = "Opening Balance — ${account.nickname}",
                        notes = cleanedReason,
                        relatedEntityType = "ACCOUNT",
                        relatedEntityId = account.id,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    ),
                    postings = postings,
                )
            }

            val reasonSuffix = cleanedReason?.let { " ($it)" } ?: ""
            logAudit(
                entityType = "ACCOUNT",
                entityId = account.id,
                action = "OPENING_BALANCE_UPDATED",
                summary = "Updated opening balance of ${account.nickname} to ${Money.format(request.newOpeningBalanceMinor, account.currency)} as of ${RecurrenceDateCalculator.millisToLocalDate(newOpeningStartOfDay)}$reasonSuffix",
                nowMillis = now,
            )
            LedgerResult.Success(Unit)
        }
    }

    /**
     * Simulates the exact financial impact of changing an account's opening balance and/or
     * opening balance date before committing any ledger mutation.
     */
    suspend fun previewOpeningBalanceImpact(
        accountId: String,
        newOpeningBalanceMinor: Long,
        newOpeningBalanceDateMillis: Long,
    ): LedgerResult<OpeningBalanceImpactPreview> {
        val account = coreDao.getAccountById(accountId)
            ?: return LedgerResult.ValidationError("Account not found")
        if (account.isSystem) return LedgerResult.ValidationError("System accounts cannot be modified")
        if (newOpeningBalanceMinor < 0L && account.accountType == AccountType.CREDIT_CARD) {
            return LedgerResult.ValidationError("Credit card opening debt cannot be negative")
        }

        val existingOpeningHeader = ledgerDao.getPostedOpeningBalanceHeaderForAccount(accountId)
        val currentOpeningMinor = if (existingOpeningHeader != null) {
            val postingSum = ledgerDao.getPostingsForTransaction(existingOpeningHeader.id)
                .filter { it.accountId == accountId }
                .sumOf { it.amountMinor }
            if (account.accountType == AccountType.CREDIT_CARD) -postingSum else postingSum
        } else {
            0L
        }
        val currentOpeningDateMillis = existingOpeningHeader?.occurredAtMillis ?: account.openingBalanceDateMillis
        val rawCurrentBal = ledgerDao.getAccountBalanceMinor(accountId)
        val currentDisplayBal = if (account.accountType == AccountType.CREDIT_CARD) -rawCurrentBal else rawCurrentBal
        val delta = newOpeningBalanceMinor - currentOpeningMinor
        val projectedDisplayBal = Money.safeAdd(currentDisplayBal, delta)

        val newOpeningStartOfDay = RecurrenceDateCalculator.localDateToStartOfDayMillis(
            RecurrenceDateCalculator.millisToLocalDate(newOpeningBalanceDateMillis)
        )
        val newOpeningLocalDate = RecurrenceDateCalculator.millisToLocalDate(newOpeningStartOfDay)

        val postedTxs = ledgerDao.getPostedTransactionsForAccountChronological(accountId)
        val nonOpeningTxs = postedTxs.filter { it.header.transactionType != TransactionType.OPENING_BALANCE }
        val earliestNonOpening = nonOpeningTxs.minOfOrNull { it.header.occurredAtMillis }
        val beforeNewDateCount = nonOpeningTxs.count {
            RecurrenceDateCalculator.millisToLocalDate(it.header.occurredAtMillis).isBefore(newOpeningLocalDate)
        }

        var negativeHistorical = false
        var firstNegativeDate: LocalDate? = null
        if (account.accountType.isLiquidAsset) {
            val events = mutableListOf<Triple<Long, Int, Long>>()
            if (newOpeningBalanceMinor != 0L) {
                events.add(Triple(newOpeningStartOfDay, 0, newOpeningBalanceMinor))
            }
            nonOpeningTxs.forEach { tx ->
                val txDelta = tx.postings.filter { it.accountId == accountId }.sumOf { it.amountMinor }
                if (txDelta != 0L) {
                    events.add(Triple(tx.header.occurredAtMillis, 1, txDelta))
                }
            }
            events.sortWith(compareBy<Triple<Long, Int, Long>>({ it.first }, { it.second }))
            var running = 0L
            for ((ts, _, d) in events) {
                running += d
                if (running < 0L) {
                    negativeHistorical = true
                    firstNegativeDate = RecurrenceDateCalculator.millisToLocalDate(ts)
                    break
                }
            }
        }

        val warnings = mutableListOf<String>()
        if (beforeNewDateCount > 0) {
            warnings.add("$beforeNewDateCount recorded transaction(s) occur before $newOpeningLocalDate.")
        }
        if (negativeHistorical && firstNegativeDate != null) {
            warnings.add("Historical running balance would drop below zero starting on $firstNegativeDate.")
        }

        return LedgerResult.Success(
            OpeningBalanceImpactPreview(
                account = account,
                currentOpeningBalanceMinor = currentOpeningMinor,
                currentOpeningDateMillis = currentOpeningDateMillis,
                currentBalanceMinor = currentDisplayBal,
                projectedNewBalanceMinor = projectedDisplayBal,
                balanceDeltaMinor = delta,
                subsequentTransactionCount = nonOpeningTxs.size,
                transactionsBeforeNewDateCount = beforeNewDateCount,
                earliestNonOpeningTxMillis = earliestNonOpening,
                willCauseNegativeHistoricalBalance = negativeHistorical,
                historicalWarningMessage = warnings.joinToString(" ").ifBlank { null },
            )
        )
    }

    /**
     * Checks whether changing an account's type preserves double-entry ledger validity.
     * Liquid bank/digital/other asset accounts share identical debit/credit semantics and can
     * switch freely even with transaction history; Asset <-> Liability (Credit Card) or
     * Cash Wallet <-> Bank transitions are blocked once ledger history exists.
     */
    fun isAccountTypeChangeCompatible(
        currentType: AccountType,
        newType: AccountType,
        hasLedgerHistory: Boolean,
        isDefaultCashWallet: Boolean = false,
    ): Boolean {
        if (currentType == AccountType.SYSTEM_CONTROL || newType == AccountType.SYSTEM_CONTROL) return false
        if (isDefaultCashWallet && newType != AccountType.CASH_WALLET) return false
        if (currentType == newType) return true
        if (!hasLedgerHistory) return true

        val bankLikeTypes = setOf(
            AccountType.SAVINGS,
            AccountType.CURRENT,
            AccountType.DIGITAL_WALLET,
            AccountType.OTHER_ASSET,
        )
        return currentType in bankLikeTypes && newType in bankLikeTypes
    }

    /**
     * Updates account metadata safely without altering balances or transaction history,
     * rejecting account type transitions that would invalidate existing ledger entries.
     */
    suspend fun updateAccountDetails(updatedAccount: AccountEntity): LedgerResult<Unit> {
        if (updatedAccount.nickname.isBlank()) {
            return LedgerResult.ValidationError("Account nickname is required")
        }
        if (updatedAccount.bankName.isBlank()) {
            return LedgerResult.ValidationError("Bank or institution name is required")
        }
        return database.withTransaction {
            val existing = coreDao.getAccountById(updatedAccount.id)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (existing.isSystem) {
                return@withTransaction LedgerResult.ValidationError("System accounts cannot be edited")
            }
            val hasHistory = ledgerDao.getPostingCountForAccount(existing.id) > 0
            if (!isAccountTypeChangeCompatible(
                    currentType = existing.accountType,
                    newType = updatedAccount.accountType,
                    hasLedgerHistory = hasHistory,
                    isDefaultCashWallet = existing.isDefaultCashWallet,
                )
            ) {
                val reason = when {
                    existing.isDefaultCashWallet -> "The default Cash Wallet must remain a Cash Wallet."
                    existing.accountType == AccountType.CREDIT_CARD || updatedAccount.accountType == AccountType.CREDIT_CARD ->
                        "Cannot switch between an Asset account and a Credit Card liability after transactions exist."
                    else ->
                        "Cannot change account type from ${existing.accountType.displayName} to ${updatedAccount.accountType.displayName} after transactions have been recorded."
                }
                return@withTransaction LedgerResult.ValidationError(reason)
            }

            val now = clockMillis()
            val sanitized = existing.copy(
                bankName = updatedAccount.bankName.trim(),
                nickname = updatedAccount.nickname.trim(),
                accountType = updatedAccount.accountType,
                accountGroup = updatedAccount.accountType.group,
                maskedAccountEnding = updatedAccount.maskedAccountEnding?.trim()?.ifBlank { null },
                colorHex = updatedAccount.colorHex,
                notes = updatedAccount.notes?.trim()?.ifBlank { null },
                creditLimitMinor = if (updatedAccount.accountType == AccountType.CREDIT_CARD) updatedAccount.creditLimitMinor else null,
                statementDayOfMonth = if (updatedAccount.accountType == AccountType.CREDIT_CARD) updatedAccount.statementDayOfMonth else null,
                paymentDueDayOfMonth = if (updatedAccount.accountType == AccountType.CREDIT_CARD) updatedAccount.paymentDueDayOfMonth else null,
                manualStatementBalanceMinor = if (updatedAccount.accountType == AccountType.CREDIT_CARD) updatedAccount.manualStatementBalanceMinor else null,
                manualMinimumPaymentMinor = if (updatedAccount.accountType == AccountType.CREDIT_CARD) updatedAccount.manualMinimumPaymentMinor else null,
                updatedAtMillis = now,
            )
            coreDao.updateAccount(sanitized)
            logAudit(
                entityType = "ACCOUNT",
                entityId = existing.id,
                action = "ACCOUNT_UPDATED",
                summary = "Updated metadata for ${sanitized.nickname} (${sanitized.accountType.displayName})",
                nowMillis = now,
            )
            LedgerResult.Success(Unit)
        }
    }

    suspend fun recordOpeningBalance(
        accountId: String,
        openingBalanceMinor: Long,
        occurredAtMillis: Long = clockMillis(),
        idempotencyKey: String = UUID.randomUUID().toString(),
    ): LedgerResult<String> {
        if (openingBalanceMinor == 0L) {
            return LedgerResult.Success("NO_OP_ZERO")
        }
        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isArchived) return@withTransaction LedgerResult.ValidationError("Cannot post opening balance to an archived account")

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            val postings = if (account.accountType == AccountType.CREDIT_CARD) {
                listOf(
                    posting(txId, SystemAccountIds.OPENING_EQUITY, openingBalanceMinor, PostingRole.EQUITY, now),
                    posting(txId, accountId, -openingBalanceMinor, PostingRole.LIABILITY, now),
                )
            } else {
                listOf(
                    posting(txId, accountId, openingBalanceMinor, PostingRole.PRINCIPAL, now),
                    posting(txId, SystemAccountIds.OPENING_EQUITY, -openingBalanceMinor, PostingRole.EQUITY, now),
                )
            }
            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = idempotencyKey,
                    transactionType = TransactionType.OPENING_BALANCE,
                    purpose = TransactionPurpose.OPENING_OR_RECONCILIATION,
                    paymentMethod = if (account.accountType == AccountType.CASH_WALLET) PaymentMethod.CASH else PaymentMethod.OTHER,
                    status = TransactionStatus.POSTED,
                    currency = account.currency,
                    displayAmountMinor = kotlin.math.abs(openingBalanceMinor),
                    occurredAtMillis = occurredAtMillis,
                    merchantOrRecipient = "Opening Balance — ${account.nickname}",
                    relatedEntityType = "ACCOUNT",
                    relatedEntityId = accountId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )
            LedgerResult.Success(txId)
        }
    }

    suspend fun recordExpense(request: RecordExpenseRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Expense amount must be greater than zero")
        if (request.feeMinor < 0L) return LedgerResult.ValidationError("Fee cannot be negative")
        checkNotFutureCompletedDate(request.occurredAtMillis, "Expense date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val sourceAccount = coreDao.getAccountById(request.sourceAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Selected account was not found")
            if (sourceAccount.isSystem) return@withTransaction LedgerResult.ValidationError("Invalid account selected")
            if (sourceAccount.isArchived) {
                return@withTransaction LedgerResult.ValidationError("Account '${sourceAccount.nickname}' is archived. Restore it before recording transactions.")
            }

            val totalOutflow = Money.safeAdd(request.amountMinor, request.feeMinor)
            validateBackdatedAccountMovement(
                account = sourceAccount,
                occurredAtMillis = request.occurredAtMillis,
                debitMinor = totalOutflow,
                allowNegativeBalance = request.allowNegativeBalance,
                allowPredatingOpening = request.allowPredatingOpening,
            )?.let { err -> return@withTransaction LedgerResult.ValidationError(err) }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            val postings = mutableListOf(
                posting(txId, SystemAccountIds.EXPENSE, request.amountMinor, PostingRole.PRINCIPAL, now, categoryId = request.categoryId),
                posting(txId, sourceAccount.id, -request.amountMinor, PostingRole.PRINCIPAL, now, categoryId = request.categoryId),
            )
            if (request.feeMinor > 0L) {
                postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now, categoryId = request.categoryId))
                postings.add(posting(txId, sourceAccount.id, -request.feeMinor, PostingRole.FEE, now, categoryId = request.categoryId))
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = TransactionType.EXPENSE,
                    purpose = TransactionPurpose.ORDINARY_EXPENSE,
                    paymentMethod = request.paymentMethod,
                    status = TransactionStatus.POSTED,
                    currency = sourceAccount.currency,
                    displayAmountMinor = totalOutflow,
                    occurredAtMillis = request.occurredAtMillis,
                    merchantOrRecipient = request.merchantOrRecipient?.trim()?.ifBlank { null },
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = request.categoryId,
                    linkedCardId = request.linkedCardId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )
            LedgerResult.Success(txId)
        }
    }

    /**
     * Records an expense paid by a friend on the user's behalf.
     *
     * Accounting invariant:
     * - Recognizes the expense in SYS_EXPENSE under [RecordFriendPaidExpenseRequest.categoryId] on
     *   [RecordFriendPaidExpenseRequest.occurredAtMillis] so Reports & Budgets include it accurately.
     * - Credits SYS_LOANS_PAYABLE and creates or increments an active I_OWE [LoanEntity] for the friend.
     * - Leaves all Cash Wallet, Bank, and Credit Card balances completely untouched until the user
     *   repays the friend (at which point [recordLoanRepayment] deducts Cash/Bank without creating a
     *   duplicate expense).
     */
    suspend fun recordFriendPaidExpense(request: RecordFriendPaidExpenseRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Expense amount must be greater than zero")
        val friendName = request.friendName.trim()
        if (friendName.isBlank()) return LedgerResult.ValidationError("Enter the friend's name who paid for this expense")
        checkNotFutureCompletedDate(request.occurredAtMillis, "Expense date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            val resolvedLoanId: String
            val resolvedCounterparty: String

            val targetExistingLoan = request.existingLoanId?.let { obligationDao.getLoanById(it) }
            if (targetExistingLoan != null) {
                if (targetExistingLoan.direction != LoanDirection.I_OWE || targetExistingLoan.status == LoanStatus.SETTLED) {
                    return@withTransaction LedgerResult.ValidationError(
                        "Selected friend balance is already settled or not a 'Money I Owe' record."
                    )
                }
                resolvedLoanId = targetExistingLoan.id
                resolvedCounterparty = targetExistingLoan.counterpartyName
                val updatedPrincipal = Money.safeAdd(targetExistingLoan.principalMinor, request.amountMinor)
                val updatedDueDate = targetExistingLoan.dueDateMillis ?: request.dueDateMillis
                obligationDao.upsertLoan(
                    targetExistingLoan.copy(
                        principalMinor = updatedPrincipal,
                        dueDateMillis = updatedDueDate,
                        updatedAtMillis = now,
                    )
                )
                recomputeLoanStatus(resolvedLoanId, now)
            } else {
                resolvedLoanId = UUID.randomUUID().toString()
                resolvedCounterparty = friendName
                val initialStatus = if (request.dueDateMillis != null && request.dueDateMillis < now) {
                    LoanStatus.OVERDUE
                } else {
                    LoanStatus.ACTIVE
                }
                obligationDao.upsertLoan(
                    LoanEntity(
                        id = resolvedLoanId,
                        direction = LoanDirection.I_OWE,
                        counterpartyName = friendName,
                        loanType = "Paid by Friend",
                        principalMinor = request.amountMinor,
                        isExistingPreInstall = false,
                        loanDateMillis = request.occurredAtMillis,
                        dueDateMillis = request.dueDateMillis,
                        preferredAccountId = null,
                        reminderEnabled = request.reminderEnabled,
                        notes = request.notes?.trim()?.ifBlank { null },
                        status = initialStatus,
                        initialTransactionId = txId,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    )
                )
            }

            val merchantLabel = request.merchantOrRecipient?.trim()?.ifBlank { null }?.let {
                "$it (Paid by $resolvedCounterparty)"
            } ?: "Paid by $resolvedCounterparty"

            val postings = listOf(
                posting(
                    txId = txId,
                    accountId = SystemAccountIds.EXPENSE,
                    amountMinor = request.amountMinor,
                    role = PostingRole.PRINCIPAL,
                    now = now,
                    categoryId = request.categoryId,
                    relatedType = "LOAN",
                    relatedId = resolvedLoanId,
                ),
                posting(
                    txId = txId,
                    accountId = SystemAccountIds.LOANS_PAYABLE,
                    amountMinor = -request.amountMinor,
                    role = PostingRole.LIABILITY,
                    now = now,
                    categoryId = request.categoryId,
                    relatedType = "LOAN",
                    relatedId = resolvedLoanId,
                ),
            )

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = TransactionType.EXPENSE,
                    purpose = TransactionPurpose.ORDINARY_EXPENSE,
                    paymentMethod = PaymentMethod.FRIEND_PAID,
                    status = TransactionStatus.POSTED,
                    currency = Money.DEFAULT_CURRENCY,
                    displayAmountMinor = request.amountMinor,
                    occurredAtMillis = request.occurredAtMillis,
                    merchantOrRecipient = merchantLabel,
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = request.categoryId,
                    relatedEntityType = "LOAN",
                    relatedEntityId = resolvedLoanId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            logAudit(
                entityType = "LOAN",
                entityId = resolvedLoanId,
                action = "FRIEND_PAID_EXPENSE",
                summary = "Recorded ${Money.format(request.amountMinor)} expense paid by $resolvedCounterparty",
                nowMillis = now,
            )
            LedgerResult.Success(txId)
        }
    }

    /**
     * Records multiple independent expenses atomically inside a single Room database transaction.
     *
     * Guarantees:
     * - Every item produces its own independent [TransactionHeaderEntity] and balanced postings,
     *   linked by a shared [RecordExpenseBatchRequest.batchId].
     * - Aggregate outflows per liquid asset account (both current and chronological historical
     *   balances) are validated across the entire batch before committing.
     * - Credit card purchases increase credit card liability and NEVER deduct unrelated banks.
     * - If any single item fails validation or encounters an error, the entire batch rolls back
     *   with zero partial writes.
     * - Repeated calls with the same [RecordExpenseBatchRequest.idempotencyKey] or `batchId`
     *   are safely idempotent.
     */
    suspend fun recordExpenseBatch(request: RecordExpenseBatchRequest): LedgerResult<BatchExpenseResult> {
        if (request.items.isEmpty()) {
            return LedgerResult.ValidationError("Add at least one valid expense before saving.")
        }
        request.items.forEachIndexed { idx, item ->
            checkNotFutureCompletedDate(item.occurredAtMillis, "Expense #${idx + 1} date")?.let {
                return LedgerResult.ValidationError(it)
            }
        }

        return database.withTransaction {
            val existingBatchHeaders = ledgerDao.getPostedHeadersByBatchId(request.batchId)
            if (existingBatchHeaders.isNotEmpty()) {
                return@withTransaction LedgerResult.Success(
                    data = BatchExpenseResult(
                        batchId = request.batchId,
                        transactionIds = existingBatchHeaders.map { it.id },
                    ),
                    duplicateSkipped = true,
                )
            }
            val firstItemKey = "${request.idempotencyKey}_item_0"
            val existingFirst = ledgerDao.getHeaderByIdempotencyKey(firstItemKey)
            if (existingFirst != null) {
                val ids = existingFirst.batchId?.let { bId ->
                    ledgerDao.getPostedHeadersByBatchId(bId).map { it.id }
                } ?: listOf(existingFirst.id)
                return@withTransaction LedgerResult.Success(
                    data = BatchExpenseResult(
                        batchId = existingFirst.batchId ?: request.batchId,
                        transactionIds = ids,
                    ),
                    duplicateSkipped = true,
                )
            }

            // 1. Validate every individual item & resolve authoritative accounts upfront
            val resolvedAccounts = mutableMapOf<String, AccountEntity>()
            val aggregateOutflowByLiquidAccount = mutableMapOf<String, Long>()
            val pendingLiquidDebitsByAccount = mutableMapOf<String, MutableList<Pair<Long, Long>>>()

            request.items.forEachIndexed { idx, item ->
                val rowLabel = item.description.trim().ifBlank { "Row #${idx + 1}" }
                if (item.amountMinor <= 0L) {
                    return@withTransaction LedgerResult.ValidationError("$rowLabel: amount must be greater than zero.")
                }
                if (item.feeMinor < 0L) {
                    return@withTransaction LedgerResult.ValidationError("$rowLabel: fee cannot be negative.")
                }
                if (item.paymentMethod == PaymentMethod.FRIEND_PAID) {
                    if (item.friendName.isNullOrBlank()) {
                        return@withTransaction LedgerResult.ValidationError("$rowLabel: enter the friend's name who paid.")
                    }
                    if (item.existingLoanId != null) {
                        val existingLoan = obligationDao.getLoanById(item.existingLoanId)
                            ?: return@withTransaction LedgerResult.ValidationError("$rowLabel: selected friend balance was not found.")
                        if (existingLoan.direction != LoanDirection.I_OWE || existingLoan.status == LoanStatus.SETTLED) {
                            return@withTransaction LedgerResult.ValidationError("$rowLabel: selected friend balance is already settled.")
                        }
                    }
                    return@forEachIndexed
                }

                val account = resolvedAccounts.getOrPut(item.sourceAccountId) {
                    coreDao.getAccountById(item.sourceAccountId)
                        ?: return@withTransaction LedgerResult.ValidationError("$rowLabel: selected account was not found.")
                }
                if (account.isSystem) {
                    return@withTransaction LedgerResult.ValidationError("$rowLabel: invalid system account selected.")
                }
                if (account.isArchived) {
                    return@withTransaction LedgerResult.ValidationError("$rowLabel: account '${account.nickname}' is archived.")
                }
                if (item.paymentMethod == PaymentMethod.CREDIT_CARD && account.accountType != AccountType.CREDIT_CARD) {
                    return@withTransaction LedgerResult.ValidationError("$rowLabel: select a credit card account for Credit Card payment.")
                }
                if (item.paymentMethod != PaymentMethod.CREDIT_CARD && account.accountType == AccountType.CREDIT_CARD) {
                    return@withTransaction LedgerResult.ValidationError("$rowLabel: credit card account requires Credit Card payment method.")
                }

                // Check opening balance date boundary for this account
                checkPredatingOpeningBalance(account, item.occurredAtMillis, request.allowPredatingOpening)?.let { err ->
                    return@withTransaction LedgerResult.ValidationError("$rowLabel: $err")
                }

                val totalRowOutflow = Money.safeAdd(item.amountMinor, item.feeMinor)
                if (account.accountType.isLiquidAsset) {
                    aggregateOutflowByLiquidAccount[account.id] = Money.safeAdd(
                        aggregateOutflowByLiquidAccount[account.id] ?: 0L,
                        totalRowOutflow,
                    )
                    pendingLiquidDebitsByAccount
                        .getOrPut(account.id) { mutableListOf() }
                        .add(item.occurredAtMillis to totalRowOutflow)
                }
            }

            // 2. Validate aggregate current & historical chronological balances across all liquid accounts
            if (!request.allowNegativeBalance) {
                for ((accId, combinedOutflow) in aggregateOutflowByLiquidAccount) {
                    val account = resolvedAccounts[accId]!!
                    val currentBalance = ledgerDao.getAccountBalanceMinor(accId)
                    if (currentBalance < combinedOutflow) {
                        return@withTransaction LedgerResult.ValidationError(
                            "Combined expenses from ${account.nickname} (${Money.format(combinedOutflow, account.currency)}) exceed available balance (${Money.format(currentBalance, account.currency)})."
                        )
                    }
                    val chronologicalErr = checkChronologicalLiquidBalance(
                        account = account,
                        additionalDebits = pendingLiquidDebitsByAccount[accId].orEmpty(),
                    )
                    if (chronologicalErr != null) {
                        return@withTransaction LedgerResult.ValidationError(chronologicalErr)
                    }
                }
            }

            // 3. Commit all N independent balanced transactions atomically
            val baseNow = clockMillis()
            val committedIds = mutableListOf<String>()
            val batchFriendLoanIdsByName = mutableMapOf<String, String>()
            request.items.forEachIndexed { idx, item ->
                val rowNow = baseNow + idx.toLong()
                val txId = UUID.randomUUID().toString()
                val totalOutflow = Money.safeAdd(item.amountMinor, item.feeMinor)

                if (item.paymentMethod == PaymentMethod.FRIEND_PAID) {
                    val friendName = item.friendName!!.trim()
                    val normalizedKey = friendName.lowercase()
                    val targetLoanId = item.existingLoanId ?: batchFriendLoanIdsByName[normalizedKey]
                    val resolvedLoanId: String
                    val resolvedCounterparty: String
                    val existingLoan = targetLoanId?.let { obligationDao.getLoanById(it) }
                    if (existingLoan != null) {
                        resolvedLoanId = existingLoan.id
                        resolvedCounterparty = existingLoan.counterpartyName
                        obligationDao.upsertLoan(
                            existingLoan.copy(
                                principalMinor = Money.safeAdd(existingLoan.principalMinor, totalOutflow),
                                dueDateMillis = existingLoan.dueDateMillis ?: item.dueDateMillis,
                                updatedAtMillis = rowNow,
                            )
                        )
                        recomputeLoanStatus(resolvedLoanId, rowNow)
                    } else {
                        resolvedLoanId = UUID.randomUUID().toString()
                        resolvedCounterparty = friendName
                        val initialStatus = if (item.dueDateMillis != null && item.dueDateMillis < rowNow) {
                            LoanStatus.OVERDUE
                        } else {
                            LoanStatus.ACTIVE
                        }
                        obligationDao.upsertLoan(
                            LoanEntity(
                                id = resolvedLoanId,
                                direction = LoanDirection.I_OWE,
                                counterpartyName = friendName,
                                loanType = "Paid by Friend",
                                principalMinor = totalOutflow,
                                isExistingPreInstall = false,
                                loanDateMillis = item.occurredAtMillis,
                                dueDateMillis = item.dueDateMillis,
                                preferredAccountId = null,
                                reminderEnabled = true,
                                notes = item.notes?.trim()?.ifBlank { null },
                                status = initialStatus,
                                initialTransactionId = txId,
                                createdAtMillis = rowNow,
                                updatedAtMillis = rowNow,
                            )
                        )
                    }
                    batchFriendLoanIdsByName[normalizedKey] = resolvedLoanId

                    val rawTitle = item.merchantOrRecipient?.trim()?.ifBlank { null }
                        ?: item.description.trim().ifBlank { null }
                    val titleLabel = rawTitle?.let { "$it (Paid by $resolvedCounterparty)" }
                        ?: "Paid by $resolvedCounterparty"
                    val combinedNotes = buildList {
                        val desc = item.description.trim()
                        if (desc.isNotBlank() && rawTitle != desc) add(desc)
                        item.notes?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }.joinToString(" • ").ifBlank { null }

                    val postings = listOf(
                        posting(
                            txId = txId,
                            accountId = SystemAccountIds.EXPENSE,
                            amountMinor = totalOutflow,
                            role = PostingRole.PRINCIPAL,
                            now = rowNow,
                            categoryId = item.categoryId,
                            relatedType = "LOAN",
                            relatedId = resolvedLoanId,
                        ),
                        posting(
                            txId = txId,
                            accountId = SystemAccountIds.LOANS_PAYABLE,
                            amountMinor = -totalOutflow,
                            role = PostingRole.LIABILITY,
                            now = rowNow,
                            categoryId = item.categoryId,
                            relatedType = "LOAN",
                            relatedId = resolvedLoanId,
                        ),
                    )
                    insertBalancedHeaderAndPostings(
                        header = TransactionHeaderEntity(
                            id = txId,
                            idempotencyKey = "${request.idempotencyKey}_item_$idx",
                            transactionType = TransactionType.EXPENSE,
                            purpose = TransactionPurpose.ORDINARY_EXPENSE,
                            paymentMethod = PaymentMethod.FRIEND_PAID,
                            status = TransactionStatus.POSTED,
                            currency = Money.DEFAULT_CURRENCY,
                            displayAmountMinor = totalOutflow,
                            occurredAtMillis = item.occurredAtMillis,
                            merchantOrRecipient = titleLabel,
                            referenceNumber = item.referenceNumber?.trim()?.ifBlank { null },
                            notes = combinedNotes,
                            categoryId = item.categoryId,
                            relatedEntityType = "LOAN",
                            relatedEntityId = resolvedLoanId,
                            batchId = request.batchId,
                            createdAtMillis = rowNow,
                            updatedAtMillis = rowNow,
                        ),
                        postings = postings,
                    )
                    committedIds.add(txId)
                    return@forEachIndexed
                }

                val account = resolvedAccounts[item.sourceAccountId]!!
                val postings = mutableListOf(
                    posting(txId, SystemAccountIds.EXPENSE, item.amountMinor, PostingRole.PRINCIPAL, rowNow, categoryId = item.categoryId),
                    posting(txId, account.id, -item.amountMinor, PostingRole.PRINCIPAL, rowNow, categoryId = item.categoryId),
                )
                if (item.feeMinor > 0L) {
                    postings.add(posting(txId, SystemAccountIds.EXPENSE, item.feeMinor, PostingRole.FEE, rowNow, categoryId = item.categoryId))
                    postings.add(posting(txId, account.id, -item.feeMinor, PostingRole.FEE, rowNow, categoryId = item.categoryId))
                }
                val titleLabel = item.merchantOrRecipient?.trim()?.ifBlank { null }
                    ?: item.description.trim().ifBlank { null }
                val combinedNotes = buildList {
                    val desc = item.description.trim()
                    if (desc.isNotBlank() && titleLabel != desc) add(desc)
                    item.notes?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" • ").ifBlank { null }

                insertBalancedHeaderAndPostings(
                    header = TransactionHeaderEntity(
                        id = txId,
                        idempotencyKey = "${request.idempotencyKey}_item_$idx",
                        transactionType = if (item.paymentMethod == PaymentMethod.ONLINE_BANK_TRANSFER) {
                            TransactionType.ONLINE_PAYMENT
                        } else {
                            TransactionType.EXPENSE
                        },
                        purpose = TransactionPurpose.ORDINARY_EXPENSE,
                        paymentMethod = item.paymentMethod,
                        status = TransactionStatus.POSTED,
                        currency = account.currency,
                        displayAmountMinor = totalOutflow,
                        occurredAtMillis = item.occurredAtMillis,
                        merchantOrRecipient = titleLabel,
                        referenceNumber = item.referenceNumber?.trim()?.ifBlank { null },
                        notes = combinedNotes,
                        categoryId = item.categoryId,
                        linkedCardId = item.linkedCardId,
                        batchId = request.batchId,
                        createdAtMillis = rowNow,
                        updatedAtMillis = rowNow,
                    ),
                    postings = postings,
                )
                committedIds.add(txId)
            }

            val grandTotal = request.items.fold(0L) { acc, i -> Money.safeAdd(acc, Money.safeAdd(i.amountMinor, i.feeMinor)) }
            logAudit(
                entityType = "EXPENSE_BATCH",
                entityId = request.batchId,
                action = "EXPENSE_BATCH_CREATED",
                summary = "Recorded ${committedIds.size} expenses atomically totaling ${Money.format(grandTotal)}",
                nowMillis = baseNow,
            )

            LedgerResult.Success(BatchExpenseResult(batchId = request.batchId, transactionIds = committedIds))
        }
    }

    /**
     * Safely reverses every active posted transaction belonging to an expense batch atomically.
     */
    suspend fun voidExpenseBatch(batchId: String, reason: String = "Batch undone by user"): LedgerResult<Int> {
        return database.withTransaction {
            val headers = ledgerDao.getPostedHeadersByBatchId(batchId)
            if (headers.isEmpty()) {
                return@withTransaction LedgerResult.ValidationError("No active transactions found in this batch")
            }
            for (header in headers) {
                val res = voidTransaction(header.id, reason)
                if (res is LedgerResult.ValidationError) {
                    throw InsufficientFundsRollbackException(res.message)
                }
            }
            LedgerResult.Success(headers.size)
        }
    }

    suspend fun recordOnlineBankTransaction(request: RecordOnlineTransactionRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Transfer amount must be greater than zero")
        if (request.feeMinor < 0L) return LedgerResult.ValidationError("Transaction fee cannot be negative")
        checkNotFutureCompletedDate(request.occurredAtMillis, "Transfer date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return when (request.mode) {
            OnlineTransferMode.INTERNAL_TRANSFER -> {
                val destId = request.destinationAccountId
                    ?: return LedgerResult.ValidationError("Select a destination account for internal transfer")
                recordInternalTransfer(
                    RecordTransferRequest(
                        transactionType = TransactionType.INTERNAL_TRANSFER,
                        fromAccountId = request.senderAccountId,
                        toAccountId = destId,
                        amountMinor = request.amountMinor,
                        feeMinor = request.feeMinor,
                        occurredAtMillis = request.occurredAtMillis,
                        referenceNumber = request.referenceNumber,
                        notes = request.notes,
                        allowNegativeBalance = request.allowNegativeBalance,
                        allowPredatingOpening = request.allowPredatingOpening,
                        idempotencyKey = request.idempotencyKey,
                    )
                )
            }
            OnlineTransferMode.DEBT_REPAYMENT -> {
                val loanId = request.linkedLoanIdForRepayment
                    ?: return LedgerResult.ValidationError("Select an active loan/debt to repay")
                val combinedNotes = buildList {
                    request.receiverBankName?.trim()?.takeIf { it.isNotBlank() }?.let { add("Bank: $it") }
                    request.receiverAccountEnding?.trim()?.takeIf { it.isNotBlank() }?.let { add("•••• $it") }
                    request.notes?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" • ").ifBlank { null }
                recordLoanRepayment(
                    RecordLoanRepaymentRequest(
                        loanId = loanId,
                        principalPaidMinor = request.amountMinor,
                        interestMinor = 0L,
                        feeMinor = request.feeMinor,
                        accountId = request.senderAccountId,
                        paymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
                        paidAtMillis = request.occurredAtMillis,
                        referenceNumber = request.referenceNumber,
                        notes = combinedNotes,
                        allowNegativeBalance = request.allowNegativeBalance,
                        idempotencyKey = request.idempotencyKey,
                    )
                )
            }
            OnlineTransferMode.LOAN_GIVEN -> {
                if (request.receiverName.isBlank()) {
                    return LedgerResult.ValidationError("Receiver name is required for a loan given")
                }
                database.withTransaction {
                    val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
                    if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

                    val sender = coreDao.getAccountById(request.senderAccountId)
                        ?: return@withTransaction LedgerResult.ValidationError("Sender account not found")
                    if (sender.isArchived) return@withTransaction LedgerResult.ValidationError("Sender account is archived")

                    val totalDebit = Money.safeAdd(request.amountMinor, request.feeMinor)
                    validateBackdatedAccountMovement(
                        account = sender,
                        occurredAtMillis = request.occurredAtMillis,
                        debitMinor = totalDebit,
                        allowNegativeBalance = request.allowNegativeBalance,
                        allowPredatingOpening = request.allowPredatingOpening,
                    )?.let { err -> return@withTransaction LedgerResult.ValidationError(err) }

                    val now = clockMillis()
                    val loanId = UUID.randomUUID().toString()
                    val txId = UUID.randomUUID().toString()
                    val postings = mutableListOf(
                        posting(txId, SystemAccountIds.LOANS_RECEIVABLE, request.amountMinor, PostingRole.RECEIVABLE, now, relatedType = "LOAN", relatedId = loanId),
                        posting(txId, sender.id, -request.amountMinor, PostingRole.PRINCIPAL, now, relatedType = "LOAN", relatedId = loanId),
                    )
                    if (request.feeMinor > 0L) {
                        postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now, categoryId = request.categoryId))
                        postings.add(posting(txId, sender.id, -request.feeMinor, PostingRole.FEE, now, categoryId = request.categoryId))
                    }
                    insertBalancedHeaderAndPostings(
                        header = TransactionHeaderEntity(
                            id = txId,
                            idempotencyKey = request.idempotencyKey,
                            transactionType = TransactionType.LOAN_GIVEN,
                            purpose = TransactionPurpose.DEBT_ORIGINATION,
                            paymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
                            status = TransactionStatus.POSTED,
                            currency = sender.currency,
                            displayAmountMinor = totalDebit,
                            occurredAtMillis = request.occurredAtMillis,
                            merchantOrRecipient = request.receiverName.trim(),
                            senderName = request.senderName?.trim()?.ifBlank { null },
                            receiverBankName = request.receiverBankName?.trim()?.ifBlank { null },
                            receiverAccountEnding = request.receiverAccountEnding?.trim()?.takeLast(4)?.ifBlank { null },
                            referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                            notes = request.notes?.trim()?.ifBlank { null },
                            recipientId = request.recipientId,
                            relatedEntityType = "LOAN",
                            relatedEntityId = loanId,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                        ),
                        postings = postings,
                    )
                    obligationDao.upsertLoan(
                        LoanEntity(
                            id = loanId,
                            direction = LoanDirection.OWED_TO_ME,
                            counterpartyName = request.receiverName.trim(),
                            loanType = "Bank Transfer Loan",
                            principalMinor = request.amountMinor,
                            isExistingPreInstall = false,
                            loanDateMillis = request.occurredAtMillis,
                            dueDateMillis = request.dueDateMillisForLoan,
                            preferredAccountId = sender.id,
                            notes = request.notes?.trim()?.ifBlank { null },
                            status = LoanStatus.ACTIVE,
                            initialTransactionId = txId,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                        )
                    )
                    LedgerResult.Success(txId)
                }
            }
            OnlineTransferMode.EXTERNAL_EXPENSE -> {
                if (request.receiverName.isBlank()) {
                    return LedgerResult.ValidationError("Receiver name is required")
                }
                database.withTransaction {
                    val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
                    if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

                    val sender = coreDao.getAccountById(request.senderAccountId)
                        ?: return@withTransaction LedgerResult.ValidationError("Sender account not found")
                    if (sender.isArchived) return@withTransaction LedgerResult.ValidationError("Sender account is archived")

                    val totalOutflow = Money.safeAdd(request.amountMinor, request.feeMinor)
                    validateBackdatedAccountMovement(
                        account = sender,
                        occurredAtMillis = request.occurredAtMillis,
                        debitMinor = totalOutflow,
                        allowNegativeBalance = request.allowNegativeBalance,
                        allowPredatingOpening = request.allowPredatingOpening,
                    )?.let { err -> return@withTransaction LedgerResult.ValidationError(err) }

                    val now = clockMillis()
                    val txId = UUID.randomUUID().toString()
                    val postings = mutableListOf(
                        posting(txId, SystemAccountIds.EXPENSE, request.amountMinor, PostingRole.PRINCIPAL, now, categoryId = request.categoryId),
                        posting(txId, sender.id, -request.amountMinor, PostingRole.PRINCIPAL, now, categoryId = request.categoryId),
                    )
                    if (request.feeMinor > 0L) {
                        postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now, categoryId = request.categoryId))
                        postings.add(posting(txId, sender.id, -request.feeMinor, PostingRole.FEE, now, categoryId = request.categoryId))
                    }
                    insertBalancedHeaderAndPostings(
                        header = TransactionHeaderEntity(
                            id = txId,
                            idempotencyKey = request.idempotencyKey,
                            transactionType = TransactionType.ONLINE_PAYMENT,
                            purpose = TransactionPurpose.ORDINARY_EXPENSE,
                            paymentMethod = PaymentMethod.ONLINE_BANK_TRANSFER,
                            status = TransactionStatus.POSTED,
                            currency = sender.currency,
                            displayAmountMinor = totalOutflow,
                            occurredAtMillis = request.occurredAtMillis,
                            merchantOrRecipient = request.receiverName.trim(),
                            senderName = request.senderName?.trim()?.ifBlank { null },
                            receiverBankName = request.receiverBankName?.trim()?.ifBlank { null },
                            receiverAccountEnding = request.receiverAccountEnding?.trim()?.takeLast(4)?.ifBlank { null },
                            referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                            notes = request.notes?.trim()?.ifBlank { null },
                            categoryId = request.categoryId,
                            recipientId = request.recipientId,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                        ),
                        postings = postings,
                    )
                    LedgerResult.Success(txId)
                }
            }
        }
    }

    suspend fun recordIncome(request: RecordIncomeRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Income amount must be greater than zero")
        checkNotFutureCompletedDate(request.occurredAtMillis, "Income date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val account = coreDao.getAccountById(request.receivingAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Receiving account not found")
            if (account.isSystem || !account.accountType.isLiquidAsset) {
                return@withTransaction LedgerResult.ValidationError("Income must be received into a bank account or cash wallet")
            }
            if (account.isArchived) {
                return@withTransaction LedgerResult.ValidationError("Account '${account.nickname}' is archived. Restore it first.")
            }
            checkPredatingOpeningBalance(account, request.occurredAtMillis, request.allowPredatingOpening)?.let { err ->
                return@withTransaction LedgerResult.ValidationError(err)
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            val postings = listOf(
                posting(txId, account.id, request.amountMinor, PostingRole.PRINCIPAL, now, categoryId = request.categoryId),
                posting(txId, SystemAccountIds.INCOME, -request.amountMinor, PostingRole.PRINCIPAL, now, categoryId = request.categoryId),
            )
            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = TransactionType.INCOME,
                    purpose = TransactionPurpose.EARNED_INCOME,
                    paymentMethod = if (account.accountType == AccountType.CASH_WALLET) PaymentMethod.CASH else PaymentMethod.ONLINE_BANK_TRANSFER,
                    status = TransactionStatus.POSTED,
                    currency = account.currency,
                    displayAmountMinor = request.amountMinor,
                    occurredAtMillis = request.occurredAtMillis,
                    merchantOrRecipient = request.sourceName?.trim()?.ifBlank { null },
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = request.categoryId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )
            LedgerResult.Success(txId)
        }
    }

    suspend fun recordInternalTransfer(request: RecordTransferRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Transfer amount must be greater than zero")
        if (request.feeMinor < 0L) return LedgerResult.ValidationError("Fee cannot be negative")
        if (request.fromAccountId == request.toAccountId) {
            return LedgerResult.ValidationError("Source and destination accounts must be different")
        }
        checkNotFutureCompletedDate(request.occurredAtMillis, "Transfer date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val fromAcc = coreDao.getAccountById(request.fromAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Source account not found")
            val toAcc = coreDao.getAccountById(request.toAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Destination account not found")
            if (fromAcc.isArchived || toAcc.isArchived) {
                return@withTransaction LedgerResult.ValidationError("Cannot transfer using an archived account")
            }
            if (!fromAcc.accountType.isLiquidAsset || !toAcc.accountType.isLiquidAsset) {
                return@withTransaction LedgerResult.ValidationError("Internal transfers must move between liquid bank/cash accounts")
            }

            val totalOutflowFromSource = Money.safeAdd(request.amountMinor, request.feeMinor)
            validateBackdatedAccountMovement(
                account = fromAcc,
                occurredAtMillis = request.occurredAtMillis,
                debitMinor = totalOutflowFromSource,
                allowNegativeBalance = request.allowNegativeBalance,
                allowPredatingOpening = request.allowPredatingOpening,
            )?.let { err -> return@withTransaction LedgerResult.ValidationError(err) }
            checkPredatingOpeningBalance(toAcc, request.occurredAtMillis, request.allowPredatingOpening)?.let { err ->
                return@withTransaction LedgerResult.ValidationError(err)
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            val postings = mutableListOf(
                posting(txId, toAcc.id, request.amountMinor, PostingRole.PRINCIPAL, now),
                posting(txId, fromAcc.id, -request.amountMinor, PostingRole.PRINCIPAL, now),
            )
            if (request.feeMinor > 0L) {
                postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now))
                postings.add(posting(txId, fromAcc.id, -request.feeMinor, PostingRole.FEE, now))
            }

            val paymentMethod = when (request.transactionType) {
                TransactionType.ATM_WITHDRAWAL -> PaymentMethod.DEBIT_CARD
                TransactionType.CASH_DEPOSIT, TransactionType.WALLET_TRANSFER -> PaymentMethod.CASH
                else -> PaymentMethod.ONLINE_BANK_TRANSFER
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = request.transactionType,
                    purpose = TransactionPurpose.INTERNAL_MOVEMENT,
                    paymentMethod = paymentMethod,
                    status = TransactionStatus.POSTED,
                    currency = fromAcc.currency,
                    displayAmountMinor = request.amountMinor,
                    occurredAtMillis = request.occurredAtMillis,
                    merchantOrRecipient = "${fromAcc.nickname} → ${toAcc.nickname}",
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )
            LedgerResult.Success(txId)
        }
    }

    suspend fun recordRefund(request: RecordRefundRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Refund amount must be greater than zero")
        checkNotFutureCompletedDate(request.occurredAtMillis, "Refund date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val account = coreDao.getAccountById(request.receivingAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isSystem || account.isArchived) {
                return@withTransaction LedgerResult.ValidationError("Refund requires an active user account")
            }
            checkPredatingOpeningBalance(account, request.occurredAtMillis, request.allowPredatingOpening)?.let { err ->
                return@withTransaction LedgerResult.ValidationError(err)
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            // Debit receiving account (increases liquid asset or reduces credit card liability),
            // Credit SYS_REFUND contra-expense (reduces net recognized expense, never inflates earned income).
            val postings = listOf(
                posting(txId, account.id, request.amountMinor, PostingRole.REFUND, now, categoryId = request.categoryId),
                posting(txId, SystemAccountIds.REFUND, -request.amountMinor, PostingRole.REFUND, now, categoryId = request.categoryId),
            )
            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = TransactionType.REFUND,
                    purpose = TransactionPurpose.EXPENSE_REFUND,
                    paymentMethod = request.paymentMethod,
                    status = TransactionStatus.POSTED,
                    currency = account.currency,
                    displayAmountMinor = request.amountMinor,
                    occurredAtMillis = request.occurredAtMillis,
                    merchantOrRecipient = request.merchantOrRecipient?.trim()?.ifBlank { null } ?: "Refund",
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = request.categoryId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )
            LedgerResult.Success(txId)
        }
    }

    suspend fun reconcileAccountBalance(
        accountId: String,
        actualBalanceOrDebtMinor: Long,
        reason: String,
        notes: String? = null,
        occurredAtMillis: Long = clockMillis(),
        idempotencyKey: String = UUID.randomUUID().toString(),
    ): LedgerResult<String> {
        if (reason.isBlank()) return LedgerResult.ValidationError("Provide a reconciliation reason")
        checkNotFutureCompletedDate(occurredAtMillis, "Adjustment date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isSystem) return@withTransaction LedgerResult.ValidationError("Cannot reconcile system account")

            val rawBalance = ledgerDao.getAccountBalanceMinor(accountId)
            val postingDeltaOnAccount = if (account.accountType == AccountType.CREDIT_CARD) {
                // For credit cards, recorded debt = -rawBalance; desired rawBalance = -actualDebt
                (-actualBalanceOrDebtMinor) - rawBalance
            } else {
                actualBalanceOrDebtMinor - rawBalance
            }

            if (postingDeltaOnAccount == 0L) {
                return@withTransaction LedgerResult.ValidationError("Recorded balance already matches actual balance")
            }

            val combinedNotes = buildString {
                append(reason.trim())
                val extra = notes?.trim().orEmpty()
                if (extra.isNotBlank()) {
                    append(" — ")
                    append(extra)
                }
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            val postings = listOf(
                posting(txId, accountId, postingDeltaOnAccount, PostingRole.EQUITY, now, relatedType = "ACCOUNT", relatedId = accountId),
                posting(txId, SystemAccountIds.OPENING_EQUITY, -postingDeltaOnAccount, PostingRole.EQUITY, now, relatedType = "ACCOUNT", relatedId = accountId),
            )
            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = idempotencyKey,
                    transactionType = TransactionType.BALANCE_ADJUSTMENT,
                    purpose = TransactionPurpose.OPENING_OR_RECONCILIATION,
                    paymentMethod = PaymentMethod.OTHER,
                    status = TransactionStatus.POSTED,
                    currency = account.currency,
                    displayAmountMinor = kotlin.math.abs(postingDeltaOnAccount),
                    occurredAtMillis = occurredAtMillis,
                    merchantOrRecipient = "Balance Adjustment — ${account.nickname}",
                    notes = combinedNotes,
                    relatedEntityType = "ACCOUNT",
                    relatedEntityId = accountId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )
            logAudit(
                entityType = "ACCOUNT",
                entityId = accountId,
                action = "BALANCE_RECONCILED",
                summary = "Adjusted ${account.nickname} by ${Money.format(postingDeltaOnAccount, account.currency, showSign = true)} to ${Money.format(actualBalanceOrDebtMinor, account.currency)} ($combinedNotes)",
                nowMillis = now,
            )
            LedgerResult.Success(txId)
        }
    }

    suspend fun createLoan(request: CreateLoanRequest): LedgerResult<String> {
        if (request.counterpartyName.isBlank()) return LedgerResult.ValidationError("Person or organization name is required")
        if (request.principalMinor <= 0L) return LedgerResult.ValidationError("Principal amount must be greater than zero")
        if (!request.isExistingPreInstall) {
            checkNotFutureCompletedDate(request.loanDateMillis, "Loan date")?.let {
                return LedgerResult.ValidationError(it)
            }
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) {
                return@withTransaction LedgerResult.Success(existing.relatedEntityId ?: existing.id, duplicateSkipped = true)
            }

            val now = clockMillis()
            val loanId = UUID.randomUUID().toString()
            val txId = UUID.randomUUID().toString()

            val postings: List<LedgerPostingEntity>
            val txType: TransactionType
            val paymentMethod: PaymentMethod

            if (request.isExistingPreInstall) {
                // Recording pre-existing debt must NOT change current bank or cash balances
                txType = TransactionType.EXISTING_DEBT_SETUP
                paymentMethod = PaymentMethod.OTHER
                postings = when (request.direction) {
                    LoanDirection.I_OWE -> listOf(
                        posting(txId, SystemAccountIds.OPENING_EQUITY, request.principalMinor, PostingRole.EQUITY, now, relatedType = "LOAN", relatedId = loanId),
                        posting(txId, SystemAccountIds.LOANS_PAYABLE, -request.principalMinor, PostingRole.LIABILITY, now, relatedType = "LOAN", relatedId = loanId),
                    )
                    LoanDirection.OWED_TO_ME -> listOf(
                        posting(txId, SystemAccountIds.LOANS_RECEIVABLE, request.principalMinor, PostingRole.RECEIVABLE, now, relatedType = "LOAN", relatedId = loanId),
                        posting(txId, SystemAccountIds.OPENING_EQUITY, -request.principalMinor, PostingRole.EQUITY, now, relatedType = "LOAN", relatedId = loanId),
                    )
                }
            } else {
                val accId = request.accountId
                    ?: return@withTransaction LedgerResult.ValidationError("Select the account used for this loan")
                val account = coreDao.getAccountById(accId)
                    ?: return@withTransaction LedgerResult.ValidationError("Selected account not found")
                if (account.isArchived || !account.accountType.isLiquidAsset) {
                    return@withTransaction LedgerResult.ValidationError("Loan must use an active bank account or cash wallet")
                }

                paymentMethod = if (account.accountType == AccountType.CASH_WALLET) PaymentMethod.CASH else PaymentMethod.ONLINE_BANK_TRANSFER
                when (request.direction) {
                    LoanDirection.OWED_TO_ME -> {
                        // Lending money: decrease source asset, increase receivable; Expense = 0
                        if (!request.allowNegativeBalance) {
                            val bal = ledgerDao.getAccountBalanceMinor(account.id)
                            if (bal < request.principalMinor) {
                                return@withTransaction LedgerResult.ValidationError(
                                    "Insufficient balance in ${account.nickname} (available: ${Money.format(bal, account.currency)})"
                                )
                            }
                        }
                        txType = TransactionType.LOAN_GIVEN
                        postings = listOf(
                            posting(txId, SystemAccountIds.LOANS_RECEIVABLE, request.principalMinor, PostingRole.RECEIVABLE, now, relatedType = "LOAN", relatedId = loanId),
                            posting(txId, account.id, -request.principalMinor, PostingRole.PRINCIPAL, now, relatedType = "LOAN", relatedId = loanId),
                        )
                    }
                    LoanDirection.I_OWE -> {
                        // Borrowing money: increase receiving asset, increase liability; Earned income = 0
                        txType = TransactionType.LOAN_RECEIVED
                        postings = listOf(
                            posting(txId, account.id, request.principalMinor, PostingRole.PRINCIPAL, now, relatedType = "LOAN", relatedId = loanId),
                            posting(txId, SystemAccountIds.LOANS_PAYABLE, -request.principalMinor, PostingRole.LIABILITY, now, relatedType = "LOAN", relatedId = loanId),
                        )
                    }
                }
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = txType,
                    purpose = if (request.isExistingPreInstall) TransactionPurpose.OPENING_OR_RECONCILIATION else TransactionPurpose.DEBT_ORIGINATION,
                    paymentMethod = paymentMethod,
                    status = TransactionStatus.POSTED,
                    displayAmountMinor = request.principalMinor,
                    occurredAtMillis = request.loanDateMillis,
                    merchantOrRecipient = request.counterpartyName.trim(),
                    notes = request.notes?.trim()?.ifBlank { null },
                    relatedEntityType = "LOAN",
                    relatedEntityId = loanId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            val initialStatus = if (request.dueDateMillis != null && request.dueDateMillis < now) {
                LoanStatus.OVERDUE
            } else {
                LoanStatus.ACTIVE
            }

            obligationDao.upsertLoan(
                LoanEntity(
                    id = loanId,
                    direction = request.direction,
                    counterpartyName = request.counterpartyName.trim(),
                    loanType = request.loanType.trim().ifBlank { "Personal" },
                    principalMinor = request.principalMinor,
                    isExistingPreInstall = request.isExistingPreInstall,
                    loanDateMillis = request.loanDateMillis,
                    dueDateMillis = request.dueDateMillis,
                    preferredAccountId = request.preferredAccountId ?: request.accountId,
                    reminderEnabled = request.reminderEnabled,
                    notes = request.notes?.trim()?.ifBlank { null },
                    status = initialStatus,
                    initialTransactionId = txId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            )
            LedgerResult.Success(loanId)
        }
    }

    suspend fun recordLoanRepayment(request: RecordLoanRepaymentRequest): LedgerResult<String> {
        if (request.principalPaidMinor <= 0L && request.interestMinor <= 0L && request.feeMinor <= 0L) {
            return LedgerResult.ValidationError("Repayment amount must be greater than zero")
        }
        if (request.principalPaidMinor < 0L || request.interestMinor < 0L || request.feeMinor < 0L) {
            return LedgerResult.ValidationError("Amounts cannot be negative")
        }
        checkNotFutureCompletedDate(request.paidAtMillis, "Repayment date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val loan = obligationDao.getLoanById(request.loanId)
                ?: return@withTransaction LedgerResult.ValidationError("Loan record not found")
            val account = coreDao.getAccountById(request.accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Selected account not found")
            if (account.isArchived || !account.accountType.isLiquidAsset) {
                return@withTransaction LedgerResult.ValidationError("Select an active bank account or cash wallet")
            }

            val paidSoFar = obligationDao.getActiveRepaymentsForLoan(loan.id).sumOf { it.principalPaidMinor }
            val remainingPrincipal = (loan.principalMinor - paidSoFar).coerceAtLeast(0L)
            if (request.principalPaidMinor > remainingPrincipal) {
                return@withTransaction LedgerResult.ValidationError(
                    "Principal repayment exceeds remaining balance (${Money.format(remainingPrincipal, account.currency)})"
                )
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            val postings = mutableListOf<LedgerPostingEntity>()
            val txType: TransactionType
            val displayAmount: Long

            when (loan.direction) {
                LoanDirection.I_OWE -> {
                    val totalOutflow = Money.safeAdd(Money.safeAdd(request.principalPaidMinor, request.interestMinor), request.feeMinor)
                    if (!request.allowNegativeBalance) {
                        val bal = ledgerDao.getAccountBalanceMinor(account.id)
                        if (bal < totalOutflow) {
                            return@withTransaction LedgerResult.ValidationError(
                                "Insufficient balance in ${account.nickname} (available: ${Money.format(bal, account.currency)})"
                            )
                        }
                    }
                    txType = TransactionType.LOAN_REPAYMENT_PAID
                    displayAmount = totalOutflow
                    if (request.principalPaidMinor > 0L) {
                        postings.add(posting(txId, SystemAccountIds.LOANS_PAYABLE, request.principalPaidMinor, PostingRole.LIABILITY, now, relatedType = "LOAN", relatedId = loan.id))
                        postings.add(posting(txId, account.id, -request.principalPaidMinor, PostingRole.PRINCIPAL, now, relatedType = "LOAN", relatedId = loan.id))
                    }
                    if (request.interestMinor > 0L) {
                        postings.add(posting(txId, SystemAccountIds.EXPENSE, request.interestMinor, PostingRole.INTEREST, now, relatedType = "LOAN", relatedId = loan.id))
                        postings.add(posting(txId, account.id, -request.interestMinor, PostingRole.INTEREST, now, relatedType = "LOAN", relatedId = loan.id))
                    }
                    if (request.feeMinor > 0L) {
                        postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now, relatedType = "LOAN", relatedId = loan.id))
                        postings.add(posting(txId, account.id, -request.feeMinor, PostingRole.FEE, now, relatedType = "LOAN", relatedId = loan.id))
                    }
                }
                LoanDirection.OWED_TO_ME -> {
                    txType = TransactionType.LOAN_REPAYMENT_RECEIVED
                    val totalInflow = Money.safeAdd(request.principalPaidMinor, request.interestMinor)
                    displayAmount = totalInflow
                    if (request.principalPaidMinor > 0L) {
                        postings.add(posting(txId, account.id, request.principalPaidMinor, PostingRole.PRINCIPAL, now, relatedType = "LOAN", relatedId = loan.id))
                        postings.add(posting(txId, SystemAccountIds.LOANS_RECEIVABLE, -request.principalPaidMinor, PostingRole.RECEIVABLE, now, relatedType = "LOAN", relatedId = loan.id))
                    }
                    if (request.interestMinor > 0L) {
                        postings.add(posting(txId, account.id, request.interestMinor, PostingRole.INTEREST, now, relatedType = "LOAN", relatedId = loan.id))
                        postings.add(posting(txId, SystemAccountIds.INCOME, -request.interestMinor, PostingRole.INTEREST, now, relatedType = "LOAN", relatedId = loan.id))
                    }
                    if (request.feeMinor > 0L) {
                        postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now, relatedType = "LOAN", relatedId = loan.id))
                        postings.add(posting(txId, account.id, -request.feeMinor, PostingRole.FEE, now, relatedType = "LOAN", relatedId = loan.id))
                    }
                }
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = txType,
                    purpose = TransactionPurpose.DEBT_REPAYMENT,
                    paymentMethod = request.paymentMethod,
                    status = TransactionStatus.POSTED,
                    currency = account.currency,
                    displayAmountMinor = displayAmount,
                    occurredAtMillis = request.paidAtMillis,
                    merchantOrRecipient = loan.counterpartyName,
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    relatedEntityType = "LOAN",
                    relatedEntityId = loan.id,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            obligationDao.upsertLoanRepayment(
                LoanRepaymentEntity(
                    id = UUID.randomUUID().toString(),
                    loanId = loan.id,
                    principalPaidMinor = request.principalPaidMinor,
                    interestMinor = request.interestMinor,
                    feeMinor = request.feeMinor,
                    accountId = account.id,
                    transactionId = txId,
                    paidAtMillis = request.paidAtMillis,
                    notes = request.notes?.trim()?.ifBlank { null },
                    isReversed = false,
                    createdAtMillis = now,
                )
            )

            recomputeLoanStatus(loan.id, now)
            LedgerResult.Success(txId)
        }
    }

    suspend fun recordCreditCardRepayment(request: RecordCreditCardRepaymentRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Repayment amount must be greater than zero")
        if (request.feeMinor < 0L) return LedgerResult.ValidationError("Fee cannot be negative")
        checkNotFutureCompletedDate(request.occurredAtMillis, "Payment date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val ccAccount = coreDao.getAccountById(request.creditCardAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Credit card account not found")
            if (ccAccount.accountType != AccountType.CREDIT_CARD) {
                return@withTransaction LedgerResult.ValidationError("Selected target is not a credit card account")
            }
            val payAccount = coreDao.getAccountById(request.payingAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Paying account not found")
            if (payAccount.isArchived || !payAccount.accountType.isLiquidAsset) {
                return@withTransaction LedgerResult.ValidationError("Select an active bank account or cash wallet to pay the card")
            }

            val totalOutflow = Money.safeAdd(request.amountMinor, request.feeMinor)
            if (!request.allowNegativeBalance) {
                val bal = ledgerDao.getAccountBalanceMinor(payAccount.id)
                if (bal < totalOutflow) {
                    return@withTransaction LedgerResult.ValidationError(
                        "Insufficient balance in ${payAccount.nickname} (available: ${Money.format(bal, payAccount.currency)})"
                    )
                }
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            // Debit credit card liability (+ reduces credit balance / debt), Credit paying asset (-)
            // Notice: ZERO posting to SYS_EXPENSE for principal repayment -> no double expense!
            val postings = mutableListOf(
                posting(txId, ccAccount.id, request.amountMinor, PostingRole.LIABILITY, now),
                posting(txId, payAccount.id, -request.amountMinor, PostingRole.PRINCIPAL, now),
            )
            if (request.feeMinor > 0L) {
                postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now))
                postings.add(posting(txId, payAccount.id, -request.feeMinor, PostingRole.FEE, now))
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = TransactionType.CREDIT_CARD_REPAYMENT,
                    purpose = TransactionPurpose.DEBT_REPAYMENT,
                    paymentMethod = request.paymentMethod,
                    status = TransactionStatus.POSTED,
                    currency = payAccount.currency,
                    displayAmountMinor = totalOutflow,
                    occurredAtMillis = request.occurredAtMillis,
                    merchantOrRecipient = "Credit Card Payment — ${ccAccount.nickname}",
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    relatedEntityType = "ACCOUNT",
                    relatedEntityId = ccAccount.id,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )
            LedgerResult.Success(txId)
        }
    }

    suspend fun createInstallmentPlan(request: CreateInstallmentPlanRequest): LedgerResult<String> {
        if (request.providerName.isBlank()) return LedgerResult.ValidationError("Provider name is required")
        if (request.productName.isBlank()) return LedgerResult.ValidationError("Product or purchase name is required")
        if (request.totalPurchaseAmountMinor <= 0L) return LedgerResult.ValidationError("Total amount must be greater than zero")
        if (request.downPaymentMinor < 0L) return LedgerResult.ValidationError("First / already-paid amount cannot be negative")
        if (request.downPaymentMinor >= request.totalPurchaseAmountMinor) {
            return LedgerResult.ValidationError("First / already-paid amount must be less than total purchase amount")
        }
        if (!request.isExistingPreInstall) {
            checkNotFutureCompletedDate(request.purchaseDateMillis, "Purchase date")?.let {
                return LedgerResult.ValidationError(it)
            }
        }

        val financedPrincipal = Money.safeSubtract(request.totalPurchaseAmountMinor, request.downPaymentMinor)
        val scheduleSlots = request.customScheduleSlots ?: InstallmentScheduleCalculator.buildEqualSchedule(
            financedPrincipalMinor = financedPrincipal,
            installmentCount = request.installmentCount,
            firstDueDate = request.firstDueDate,
            intervalDays = request.intervalDays,
        )
        if (!InstallmentScheduleCalculator.validateScheduleSum(scheduleSlots, financedPrincipal)) {
            return LedgerResult.ValidationError(
                "Installment schedule must sum exactly to ${Money.format(financedPrincipal)}"
            )
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) {
                return@withTransaction LedgerResult.Success(existing.relatedEntityId ?: existing.id, duplicateSkipped = true)
            }

            val now = clockMillis()
            val planId = UUID.randomUUID().toString()
            val txId = UUID.randomUUID().toString()
            val postings = mutableListOf<LedgerPostingEntity>()

            val txType: TransactionType
            val purpose: TransactionPurpose
            val paymentMethod: PaymentMethod

            if (request.isExistingPreInstall) {
                // Existing obligation: record liability against Opening Equity; ZERO purchase expense or cash change
                txType = TransactionType.EXISTING_INSTALLMENT_SETUP
                purpose = TransactionPurpose.OPENING_OR_RECONCILIATION
                paymentMethod = PaymentMethod.OTHER
                postings.add(posting(txId, SystemAccountIds.OPENING_EQUITY, financedPrincipal, PostingRole.EQUITY, now, relatedType = "INSTALLMENT_PLAN", relatedId = planId))
                postings.add(posting(txId, SystemAccountIds.INSTALLMENTS_PAYABLE, -financedPrincipal, PostingRole.LIABILITY, now, relatedType = "INSTALLMENT_PLAN", relatedId = planId))
            } else {
                // New installment purchase: recognize purchase expense ONCE, deduct down payment if any, create liability
                txType = TransactionType.INSTALLMENT_PURCHASE
                purpose = TransactionPurpose.INSTALLMENT_OBLIGATION
                paymentMethod = PaymentMethod.OTHER
                postings.add(posting(txId, SystemAccountIds.EXPENSE, request.totalPurchaseAmountMinor, PostingRole.PRINCIPAL, now, categoryId = request.categoryId, relatedType = "INSTALLMENT_PLAN", relatedId = planId))
                if (request.downPaymentMinor > 0L) {
                    val dpAccId = request.downPaymentAccountId
                        ?: return@withTransaction LedgerResult.ValidationError("Select an account for the down payment")
                    val dpAcc = coreDao.getAccountById(dpAccId)
                        ?: return@withTransaction LedgerResult.ValidationError("Down payment account not found")
                    if (dpAcc.isArchived) return@withTransaction LedgerResult.ValidationError("Down payment account is archived")
                    if (dpAcc.accountType.isLiquidAsset && !request.allowNegativeBalance) {
                        val bal = ledgerDao.getAccountBalanceMinor(dpAcc.id)
                        if (bal < request.downPaymentMinor) {
                            return@withTransaction LedgerResult.ValidationError(
                                "Insufficient balance in ${dpAcc.nickname} for down payment"
                            )
                        }
                    }
                    postings.add(posting(txId, dpAcc.id, -request.downPaymentMinor, PostingRole.DOWN_PAYMENT, now, categoryId = request.categoryId, relatedType = "INSTALLMENT_PLAN", relatedId = planId))
                }
                postings.add(posting(txId, SystemAccountIds.INSTALLMENTS_PAYABLE, -financedPrincipal, PostingRole.LIABILITY, now, categoryId = request.categoryId, relatedType = "INSTALLMENT_PLAN", relatedId = planId))
            }

            val cleanProvider = request.providerName.trim()
            val cleanProduct = request.productName.trim()
            val cleanMerchant = request.merchantName.trim()
            val purchaseDisplayTitle = when {
                cleanMerchant.isBlank() ||
                    cleanMerchant.equals(cleanProvider, ignoreCase = true) ||
                    cleanMerchant.equals(cleanProduct, ignoreCase = true) -> "$cleanProvider — $cleanProduct"
                else -> "$cleanProvider — $cleanProduct ($cleanMerchant)"
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = txType,
                    purpose = purpose,
                    paymentMethod = paymentMethod,
                    status = TransactionStatus.POSTED,
                    displayAmountMinor = if (request.isExistingPreInstall) financedPrincipal else request.totalPurchaseAmountMinor,
                    occurredAtMillis = request.purchaseDateMillis,
                    merchantOrRecipient = purchaseDisplayTitle,
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = request.categoryId,
                    relatedEntityType = "INSTALLMENT_PLAN",
                    relatedEntityId = planId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            obligationDao.upsertInstallmentPlan(
                InstallmentPlanEntity(
                    id = planId,
                    providerName = cleanProvider,
                    merchantName = cleanMerchant.ifBlank { cleanProvider },
                    productName = cleanProduct,
                    totalPurchaseAmountMinor = request.totalPurchaseAmountMinor,
                    downPaymentMinor = request.downPaymentMinor,
                    financedPrincipalMinor = financedPrincipal,
                    purchaseDateMillis = request.purchaseDateMillis,
                    isExistingPreInstall = request.isExistingPreInstall,
                    preferredAccountId = request.preferredAccountId,
                    categoryId = request.categoryId,
                    reminderLeadDaysCsv = request.reminderLeadDaysCsv,
                    notes = request.notes?.trim()?.ifBlank { null },
                    status = InstallmentPlanStatus.ACTIVE,
                    initialTransactionId = txId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            )

            val scheduleEntities = scheduleSlots.map { slot ->
                InstallmentScheduleEntity(
                    id = UUID.randomUUID().toString(),
                    planId = planId,
                    installmentNumber = slot.installmentNumber,
                    dueDateMillis = slot.dueDateMillis,
                    expectedAmountMinor = slot.expectedAmountMinor,
                    feeAmountMinor = 0L,
                    paidAmountMinor = 0L,
                    status = if (slot.dueDateMillis < now) InstallmentScheduleStatus.OVERDUE else InstallmentScheduleStatus.UPCOMING,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            }
            obligationDao.upsertInstallmentSchedules(scheduleEntities)
            LedgerResult.Success(planId)
        }
    }

    suspend fun updateInstallmentScheduleSlots(
        planId: String,
        updatedSlots: List<InstallmentScheduleEntity>,
    ): LedgerResult<Unit> {
        return database.withTransaction {
            val plan = obligationDao.getInstallmentPlanById(planId)
                ?: return@withTransaction LedgerResult.ValidationError("Installment plan not found")
            if (updatedSlots.isEmpty() || updatedSlots.any { it.expectedAmountMinor <= 0L }) {
                return@withTransaction LedgerResult.ValidationError("Every installment must have a positive amount")
            }
            if (updatedSlots.sumOf { it.expectedAmountMinor } != plan.financedPrincipalMinor) {
                return@withTransaction LedgerResult.ValidationError(
                    "Edited schedule must sum to ${Money.format(plan.financedPrincipalMinor)}"
                )
            }
            if (updatedSlots.any { it.paidAmountMinor > it.expectedAmountMinor }) {
                return@withTransaction LedgerResult.ValidationError("Installment amount cannot be less than already paid amount")
            }
            val now = clockMillis()
            val startNumber = updatedSlots.minOfOrNull { it.installmentNumber }?.coerceAtLeast(1) ?: 1
            obligationDao.upsertInstallmentSchedules(
                updatedSlots.mapIndexed { index, item ->
                    val status = computeScheduleStatus(item.expectedAmountMinor, item.paidAmountMinor, item.dueDateMillis, now)
                    item.copy(installmentNumber = startNumber + index, status = status, updatedAtMillis = now)
                }
            )
            recomputeInstallmentPlanStatus(planId, now)
            LedgerResult.Success(Unit)
        }
    }

    suspend fun payInstallment(request: PayInstallmentRequest): LedgerResult<String> {
        if (request.principalAmountMinor <= 0L && request.feeMinor <= 0L) {
            return LedgerResult.ValidationError("Payment amount must be greater than zero")
        }
        if (request.principalAmountMinor < 0L || request.feeMinor < 0L) {
            return LedgerResult.ValidationError("Amounts cannot be negative")
        }
        checkNotFutureCompletedDate(request.paidAtMillis, "Payment date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val plan = obligationDao.getInstallmentPlanById(request.planId)
                ?: return@withTransaction LedgerResult.ValidationError("Installment plan not found")
            val payingAccount = coreDao.getAccountById(request.payingAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Paying account not found")
            if (payingAccount.isArchived || !payingAccount.accountType.isLiquidAsset) {
                return@withTransaction LedgerResult.ValidationError("Select an active bank account or cash wallet")
            }

            val schedules = obligationDao.getSchedulesForPlan(plan.id)
            val totalRemaining = schedules.sumOf { (it.expectedAmountMinor - it.paidAmountMinor).coerceAtLeast(0L) }
            if (request.principalAmountMinor > totalRemaining) {
                return@withTransaction LedgerResult.ValidationError(
                    "Payment exceeds remaining plan obligation (${Money.format(totalRemaining, payingAccount.currency)})"
                )
            }

            val totalOutflow = Money.safeAdd(request.principalAmountMinor, request.feeMinor)
            if (!request.allowNegativeBalance) {
                val bal = ledgerDao.getAccountBalanceMinor(payingAccount.id)
                if (bal < totalOutflow) {
                    return@withTransaction LedgerResult.ValidationError(
                        "Insufficient balance in ${payingAccount.nickname} (available: ${Money.format(bal, payingAccount.currency)})"
                    )
                }
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()
            // Principal reduces SYS_INSTALLMENTS_PAYABLE (NOT SYS_EXPENSE -> zero double counting!)
            val postings = mutableListOf<LedgerPostingEntity>()
            if (request.principalAmountMinor > 0L) {
                postings.add(posting(txId, SystemAccountIds.INSTALLMENTS_PAYABLE, request.principalAmountMinor, PostingRole.LIABILITY, now, relatedType = "INSTALLMENT_PLAN", relatedId = plan.id))
                postings.add(posting(txId, payingAccount.id, -request.principalAmountMinor, PostingRole.PRINCIPAL, now, relatedType = "INSTALLMENT_PLAN", relatedId = plan.id))
            }
            if (request.feeMinor > 0L) {
                postings.add(posting(txId, SystemAccountIds.EXPENSE, request.feeMinor, PostingRole.FEE, now, categoryId = plan.categoryId, relatedType = "INSTALLMENT_PLAN", relatedId = plan.id))
                postings.add(posting(txId, payingAccount.id, -request.feeMinor, PostingRole.FEE, now, categoryId = plan.categoryId, relatedType = "INSTALLMENT_PLAN", relatedId = plan.id))
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = TransactionType.INSTALLMENT_PAYMENT,
                    purpose = TransactionPurpose.INSTALLMENT_OBLIGATION,
                    paymentMethod = request.paymentMethod,
                    status = TransactionStatus.POSTED,
                    currency = payingAccount.currency,
                    displayAmountMinor = totalOutflow,
                    occurredAtMillis = request.paidAtMillis,
                    merchantOrRecipient = "${plan.providerName} — ${plan.productName}",
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = plan.categoryId,
                    relatedEntityType = "INSTALLMENT_PLAN",
                    relatedEntityId = plan.id,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            // Distribute principal payment across target schedule first, then remaining earliest unpaid schedules (supports early/partial/multi-installment payments)
            val orderedTargets = buildList {
                if (request.scheduleId != null) {
                    schedules.find { it.id == request.scheduleId }?.let { add(it) }
                }
                schedules.filter { it.id != request.scheduleId }.forEach { add(it) }
            }

            var unallocatedPrincipal = request.principalAmountMinor
            var feeAssigned = false
            for (slot in orderedTargets) {
                val slotRemaining = (slot.expectedAmountMinor - slot.paidAmountMinor).coerceAtLeast(0L)
                if (slotRemaining == 0L && feeAssigned) continue
                val appliedPrincipal = minOf(unallocatedPrincipal, slotRemaining)
                val appliedFee = if (!feeAssigned) {
                    feeAssigned = true
                    request.feeMinor
                } else {
                    0L
                }
                if (appliedPrincipal > 0L || appliedFee > 0L) {
                    val newPaid = slot.paidAmountMinor + appliedPrincipal
                    val newStatus = computeScheduleStatus(slot.expectedAmountMinor, newPaid, slot.dueDateMillis, now)
                    obligationDao.upsertInstallmentSchedule(
                        slot.copy(
                            paidAmountMinor = newPaid,
                            feeAmountMinor = slot.feeAmountMinor + appliedFee,
                            status = newStatus,
                            updatedAtMillis = now,
                        )
                    )
                    obligationDao.upsertInstallmentPayment(
                        InstallmentPaymentEntity(
                            id = UUID.randomUUID().toString(),
                            planId = plan.id,
                            scheduleId = slot.id,
                            principalPaidMinor = appliedPrincipal,
                            feePaidMinor = appliedFee,
                            accountId = payingAccount.id,
                            transactionId = txId,
                            paidAtMillis = request.paidAtMillis,
                            notes = request.notes?.trim()?.ifBlank { null },
                            isReversed = false,
                            createdAtMillis = now,
                        )
                    )
                    unallocatedPrincipal -= appliedPrincipal
                }
                if (unallocatedPrincipal <= 0L && feeAssigned) break
            }

            recomputeInstallmentPlanStatus(plan.id, now)
            LedgerResult.Success(txId)
        }
    }

    suspend fun createRecurringBill(request: CreateRecurringBillRequest): LedgerResult<String> {
        if (request.name.isBlank()) return LedgerResult.ValidationError("Recurring payment name is required")
        if (request.expectedAmountMinor <= 0L) return LedgerResult.ValidationError("Expected amount must be greater than zero")
        if (request.frequency == RecurrenceFrequency.CUSTOM_DAYS && (request.customIntervalDays == null || request.customIntervalDays <= 0)) {
            return LedgerResult.ValidationError("Custom interval must be at least 1 day")
        }

        return database.withTransaction {
            val now = clockMillis()
            val billId = UUID.randomUUID().toString()
            val firstDueMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(request.firstDueDate)
            val bill = RecurringBillEntity(
                id = billId,
                name = request.name.trim(),
                categoryId = request.categoryId,
                expectedAmountMinor = request.expectedAmountMinor,
                isVariableAmount = request.isVariableAmount,
                frequency = request.frequency,
                customIntervalDays = request.customIntervalDays,
                dayOfMonthAnchor = request.firstDueDate.dayOfMonth,
                nextDueDateMillis = firstDueMillis,
                preferredAccountId = request.preferredAccountId,
                reminderLeadDaysCsv = request.reminderLeadDaysCsv,
                isExpectedIncome = request.isExpectedIncome,
                notes = request.notes?.trim()?.ifBlank { null },
                isArchived = false,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            obligationDao.upsertRecurringBill(bill)
            generateOccurrencesForBillInternal(bill, horizonDays = 90, nowMillis = now)
            LedgerResult.Success(billId)
        }
    }

    suspend fun syncAllRecurringBillOccurrences(horizonDays: Int = 90) {
        database.withTransaction {
            val now = clockMillis()
            val bills = obligationDao.getAllRecurringBills().filter { !it.isArchived }
            for (bill in bills) {
                generateOccurrencesForBillInternal(bill, horizonDays, now)
            }
            // Update overdue status on pending occurrences WITHOUT ever auto-deducting money
            val todayStart = RecurrenceDateCalculator.localDateToStartOfDayMillis(
                RecurrenceDateCalculator.millisToLocalDate(now)
            )
            val allOccs = obligationDao.getAllBillOccurrences()
            for (occ in allOccs) {
                if (occ.status == BillOccurrenceStatus.PENDING && occ.dueDateMillis < todayStart) {
                    obligationDao.upsertBillOccurrence(
                        occ.copy(status = BillOccurrenceStatus.OVERDUE, updatedAtMillis = now)
                    )
                }
            }
            // Also refresh overdue flags on unpaid installment schedules & loans
            for (sched in obligationDao.getAllInstallmentSchedules()) {
                if (sched.status == InstallmentScheduleStatus.UPCOMING && sched.dueDateMillis < todayStart) {
                    obligationDao.upsertInstallmentSchedule(
                        sched.copy(status = InstallmentScheduleStatus.OVERDUE, updatedAtMillis = now)
                    )
                }
            }
            for (loan in obligationDao.getAllLoans()) {
                if (loan.status == LoanStatus.ACTIVE && loan.dueDateMillis != null && loan.dueDateMillis < todayStart) {
                    obligationDao.upsertLoan(loan.copy(status = LoanStatus.OVERDUE, updatedAtMillis = now))
                }
            }
        }
    }

    private suspend fun generateOccurrencesForBillInternal(
        bill: RecurringBillEntity,
        horizonDays: Int,
        nowMillis: Long,
    ) {
        val zone = ZoneId.systemDefault()
        val startDate = RecurrenceDateCalculator.millisToLocalDate(bill.nextDueDateMillis, zone)
        val endDate = RecurrenceDateCalculator.millisToLocalDate(nowMillis, zone).plusDays(horizonDays.toLong())
        val dueDates = RecurrenceDateCalculator.generateOccurrenceDatesUpTo(
            startDate = startDate,
            inclusiveEndDate = if (endDate.isBefore(startDate)) startDate else endDate,
            frequency = bill.frequency,
            dayOfMonthAnchor = bill.dayOfMonthAnchor,
            customIntervalDays = bill.customIntervalDays,
            maxCount = 24,
        )
        val todayStart = RecurrenceDateCalculator.localDateToStartOfDayMillis(
            RecurrenceDateCalculator.millisToLocalDate(nowMillis, zone),
            zone,
        )
        for (date in dueDates) {
            val dueMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(date, zone)
            val occ = BillOccurrenceEntity(
                id = UUID.randomUUID().toString(),
                billId = bill.id,
                dueDateMillis = dueMillis,
                expectedAmountMinor = bill.expectedAmountMinor,
                actualPaidAmountMinor = 0L,
                status = if (dueMillis < todayStart) BillOccurrenceStatus.OVERDUE else BillOccurrenceStatus.PENDING,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            )
            // UNIQUE(billId, dueDateMillis) prevents duplicates atomically
            obligationDao.insertBillOccurrenceIgnore(occ)
        }
    }

    suspend fun confirmBillOccurrencePayment(request: ConfirmBillOccurrenceRequest): LedgerResult<String> {
        if (request.actualAmountMinor <= 0L) return LedgerResult.ValidationError("Payment amount must be greater than zero")
        checkNotFutureCompletedDate(request.paidAtMillis, "Payment date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val occurrence = obligationDao.getBillOccurrenceById(request.occurrenceId)
                ?: return@withTransaction LedgerResult.ValidationError("Scheduled occurrence not found")
            val bill = obligationDao.getRecurringBillById(occurrence.billId)
                ?: return@withTransaction LedgerResult.ValidationError("Recurring schedule not found")
            val account = coreDao.getAccountById(request.accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Selected account not found")
            if (account.isArchived) return@withTransaction LedgerResult.ValidationError("Selected account is archived")

            if (!bill.isExpectedIncome && account.accountType.isLiquidAsset && !request.allowNegativeBalance) {
                val bal = ledgerDao.getAccountBalanceMinor(account.id)
                if (bal < request.actualAmountMinor) {
                    return@withTransaction LedgerResult.ValidationError(
                        "Insufficient balance in ${account.nickname} (available: ${Money.format(bal, account.currency)})"
                    )
                }
            }

            val now = clockMillis()
            val txId = UUID.randomUUID().toString()

            val postings = if (bill.isExpectedIncome) {
                listOf(
                    posting(txId, account.id, request.actualAmountMinor, PostingRole.PRINCIPAL, now, categoryId = bill.categoryId, relatedType = "BILL_OCCURRENCE", relatedId = occurrence.id),
                    posting(txId, SystemAccountIds.INCOME, -request.actualAmountMinor, PostingRole.PRINCIPAL, now, categoryId = bill.categoryId, relatedType = "BILL_OCCURRENCE", relatedId = occurrence.id),
                )
            } else {
                listOf(
                    posting(txId, SystemAccountIds.EXPENSE, request.actualAmountMinor, PostingRole.PRINCIPAL, now, categoryId = bill.categoryId, relatedType = "BILL_OCCURRENCE", relatedId = occurrence.id),
                    posting(txId, account.id, -request.actualAmountMinor, PostingRole.PRINCIPAL, now, categoryId = bill.categoryId, relatedType = "BILL_OCCURRENCE", relatedId = occurrence.id),
                )
            }

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = if (bill.isExpectedIncome) TransactionType.INCOME else TransactionType.RECURRING_BILL_PAYMENT,
                    purpose = if (bill.isExpectedIncome) TransactionPurpose.EARNED_INCOME else TransactionPurpose.BILL_SETTLEMENT,
                    paymentMethod = request.paymentMethod,
                    status = TransactionStatus.POSTED,
                    currency = account.currency,
                    displayAmountMinor = request.actualAmountMinor,
                    occurredAtMillis = request.paidAtMillis,
                    merchantOrRecipient = bill.name,
                    referenceNumber = request.referenceNumber?.trim()?.ifBlank { null },
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = bill.categoryId,
                    relatedEntityType = "BILL_OCCURRENCE",
                    relatedEntityId = occurrence.id,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            val newActualPaid = occurrence.actualPaidAmountMinor + request.actualAmountMinor
            val newStatus = if (request.markFullySettled || newActualPaid >= occurrence.expectedAmountMinor) {
                BillOccurrenceStatus.PAID
            } else {
                BillOccurrenceStatus.PARTIALLY_PAID
            }
            obligationDao.upsertBillOccurrence(
                occurrence.copy(
                    actualPaidAmountMinor = newActualPaid,
                    status = newStatus,
                    linkedTransactionId = txId,
                    updatedAtMillis = now,
                )
            )

            if (newStatus == BillOccurrenceStatus.PAID && occurrence.dueDateMillis >= bill.nextDueDateMillis) {
                val nextDate = RecurrenceDateCalculator.nextOccurrenceDate(
                    currentDate = RecurrenceDateCalculator.millisToLocalDate(occurrence.dueDateMillis),
                    frequency = bill.frequency,
                    dayOfMonthAnchor = bill.dayOfMonthAnchor,
                    customIntervalDays = bill.customIntervalDays,
                )
                val updatedBill = bill.copy(
                    nextDueDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(nextDate),
                    updatedAtMillis = now,
                )
                obligationDao.upsertRecurringBill(updatedBill)
                generateOccurrencesForBillInternal(updatedBill, horizonDays = 90, nowMillis = now)
            }
            LedgerResult.Success(txId)
        }
    }

    suspend fun skipBillOccurrence(occurrenceId: String): LedgerResult<Unit> {
        return database.withTransaction {
            val occ = obligationDao.getBillOccurrenceById(occurrenceId)
                ?: return@withTransaction LedgerResult.ValidationError("Occurrence not found")
            if (occ.status == BillOccurrenceStatus.PAID) {
                return@withTransaction LedgerResult.ValidationError("Paid occurrences cannot be skipped")
            }
            val now = clockMillis()
            obligationDao.upsertBillOccurrence(occ.copy(status = BillOccurrenceStatus.SKIPPED, updatedAtMillis = now))
            val bill = obligationDao.getRecurringBillById(occ.billId)
            if (bill != null && occ.dueDateMillis >= bill.nextDueDateMillis) {
                val nextDate = RecurrenceDateCalculator.nextOccurrenceDate(
                    currentDate = RecurrenceDateCalculator.millisToLocalDate(occ.dueDateMillis),
                    frequency = bill.frequency,
                    dayOfMonthAnchor = bill.dayOfMonthAnchor,
                    customIntervalDays = bill.customIntervalDays,
                )
                val updatedBill = bill.copy(
                    nextDueDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(nextDate),
                    updatedAtMillis = now,
                )
                obligationDao.upsertRecurringBill(updatedBill)
                generateOccurrencesForBillInternal(updatedBill, horizonDays = 90, nowMillis = now)
            }
            LedgerResult.Success(Unit)
        }
    }

    private suspend fun ensureSavingsReserveSystemAccount(nowMillis: Long) {
        coreDao.insertAccountIgnore(
            AccountEntity(
                id = SystemAccountIds.SAVINGS_RESERVE,
                bankName = "System",
                nickname = "Separate Savings Reserve",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.ASSET,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            )
        )
    }

    /**
     * Creates a savings goal (defaulting to [SavingsGoalMode.SEPARATE_RESERVE], e.g. a piggy bank /
     * separate savings jar kept outside liquid account balances) and optionally records an initial
     * starting balance atomically.
     */
    suspend fun createSavingsGoal(request: CreateSavingsGoalRequest): LedgerResult<String> {
        val cleanName = request.name.trim()
        if (cleanName.isBlank()) return LedgerResult.ValidationError("Savings goal name is required")
        if (request.targetAmountMinor <= 0L) return LedgerResult.ValidationError("Target amount must be greater than zero")
        if (request.initialSavedMinor < 0L) return LedgerResult.ValidationError("Initial saved amount cannot be negative")
        if (request.mode == SavingsGoalMode.LINKED_ACCOUNT_TRANSFER && request.linkedAccountId == null) {
            return LedgerResult.ValidationError("Select a linked savings account")
        }
        if (request.initialSavedMinor > 0L) {
            checkNotFutureCompletedDate(request.occurredAtMillis, "Initial savings date")?.let {
                return LedgerResult.ValidationError(it)
            }
        }

        return database.withTransaction {
            val now = clockMillis()
            val goalId = UUID.randomUUID().toString()
            val goal = SavingsGoalEntity(
                id = goalId,
                name = cleanName,
                targetAmountMinor = request.targetAmountMinor,
                linkedAccountId = if (request.mode == SavingsGoalMode.LINKED_ACCOUNT_TRANSFER) request.linkedAccountId else null,
                isVirtualReservation = request.mode == SavingsGoalMode.VIRTUAL_RESERVATION,
                notes = request.notes?.trim()?.ifBlank { null },
                status = SavingsGoalStatus.ACTIVE,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            obligationDao.upsertSavingsGoal(goal)

            if (request.initialSavedMinor > 0L) {
                val allocRes = allocateSavingsGoalInternal(
                    goal = goal,
                    signedAmountMinor = request.initialSavedMinor,
                    sourceAccountIdForTransfer = request.initialSavedSourceAccountId,
                    notes = if (request.initialSavedSourceAccountId == null && request.mode == SavingsGoalMode.SEPARATE_RESERVE) {
                        "Initial balance already saved in $cleanName"
                    } else {
                        "Initial savings for $cleanName"
                    },
                    allowExceedEligibleFunds = false,
                    occurredAtMillis = request.occurredAtMillis,
                    isExternalMoney = request.mode == SavingsGoalMode.SEPARATE_RESERVE && request.initialSavedSourceAccountId == null,
                    allowNegativeBalance = request.allowNegativeBalance,
                    allowPredatingOpening = request.allowPredatingOpening,
                    idempotencyKey = request.idempotencyKey,
                    now = now,
                )
                if (allocRes is LedgerResult.ValidationError) {
                    throw InsufficientFundsRollbackException(allocRes.message)
                }
            }
            LedgerResult.Success(goalId)
        }
    }

    suspend fun allocateSavingsGoal(
        goalId: String,
        signedAmountMinor: Long,
        sourceAccountIdForTransfer: String? = null,
        notes: String? = null,
        allowExceedEligibleFunds: Boolean = false,
        idempotencyKey: String = UUID.randomUUID().toString(),
        occurredAtMillis: Long = clockMillis(),
        isExternalMoney: Boolean = false,
        allowNegativeBalance: Boolean = false,
        allowPredatingOpening: Boolean = false,
    ): LedgerResult<Unit> {
        if (signedAmountMinor == 0L) return LedgerResult.ValidationError("Enter a non-zero amount")
        checkNotFutureCompletedDate(
            occurredAtMillis,
            if (signedAmountMinor > 0L) "Savings deposit date" else "Savings withdrawal date",
        )?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val goal = obligationDao.getSavingsGoalById(goalId)
                ?: return@withTransaction LedgerResult.ValidationError("Savings goal not found")
            allocateSavingsGoalInternal(
                goal = goal,
                signedAmountMinor = signedAmountMinor,
                sourceAccountIdForTransfer = sourceAccountIdForTransfer,
                notes = notes,
                allowExceedEligibleFunds = allowExceedEligibleFunds,
                occurredAtMillis = occurredAtMillis,
                isExternalMoney = isExternalMoney,
                allowNegativeBalance = allowNegativeBalance,
                allowPredatingOpening = allowPredatingOpening,
                idempotencyKey = idempotencyKey,
                now = clockMillis(),
            )
        }
    }

    private suspend fun allocateSavingsGoalInternal(
        goal: SavingsGoalEntity,
        signedAmountMinor: Long,
        sourceAccountIdForTransfer: String?,
        notes: String?,
        allowExceedEligibleFunds: Boolean,
        occurredAtMillis: Long,
        isExternalMoney: Boolean,
        allowNegativeBalance: Boolean,
        allowPredatingOpening: Boolean,
        idempotencyKey: String,
        now: Long,
    ): LedgerResult<Unit> {
        val currentReserved = obligationDao.getReservedAmountForGoal(goal.id)
        val newReserved = Money.safeAdd(currentReserved, signedAmountMinor)
        if (newReserved < 0L) {
            return LedgerResult.ValidationError(
                "Withdrawal exceeds currently saved amount (${Money.format(currentReserved)})"
            )
        }

        var linkedTxId: String? = null
        val allocationType: SavingsAllocationType

        when (goal.savingsMode) {
            SavingsGoalMode.SEPARATE_RESERVE -> {
                allocationType = SavingsAllocationType.SEPARATE_RESERVE
                val existingTx = ledgerDao.getHeaderByIdempotencyKey(idempotencyKey)
                if (existingTx != null) return LedgerResult.Success(Unit, duplicateSkipped = true)

                ensureSavingsReserveSystemAccount(now)
                val absAmount = kotlin.math.abs(signedAmountMinor)
                val txId = UUID.randomUUID().toString()

                if (signedAmountMinor > 0L) {
                    // Putting money INTO Separate Savings (Piggy Bank / Jar)
                    if (isExternalMoney) {
                        val postings = listOf(
                            posting(txId, SystemAccountIds.SAVINGS_RESERVE, absAmount, PostingRole.PRINCIPAL, now, relatedType = "SAVINGS_GOAL", relatedId = goal.id),
                            posting(txId, SystemAccountIds.OPENING_EQUITY, -absAmount, PostingRole.EQUITY, now, relatedType = "SAVINGS_GOAL", relatedId = goal.id),
                        )
                        insertBalancedHeaderAndPostings(
                            header = TransactionHeaderEntity(
                                id = txId,
                                idempotencyKey = idempotencyKey,
                                transactionType = TransactionType.SAVINGS_DEPOSIT,
                                purpose = TransactionPurpose.OPENING_OR_RECONCILIATION,
                                paymentMethod = PaymentMethod.CASH,
                                status = TransactionStatus.POSTED,
                                currency = Money.DEFAULT_CURRENCY,
                                displayAmountMinor = absAmount,
                                occurredAtMillis = occurredAtMillis,
                                merchantOrRecipient = "Saved to ${goal.name}",
                                notes = notes?.trim()?.ifBlank { null },
                                relatedEntityType = "SAVINGS_GOAL",
                                relatedEntityId = goal.id,
                                createdAtMillis = now,
                                updatedAtMillis = now,
                            ),
                            postings = postings,
                        )
                    } else {
                        val sourceAccId = sourceAccountIdForTransfer
                            ?: return LedgerResult.ValidationError("Select the Cash Wallet or Bank account to save from")
                        val sourceAcc = coreDao.getAccountById(sourceAccId)
                            ?: return LedgerResult.ValidationError("Selected source account was not found")
                        if (sourceAcc.isSystem || sourceAcc.isArchived || !sourceAcc.accountType.isLiquidAsset) {
                            return LedgerResult.ValidationError("Select an active Cash Wallet or Bank account")
                        }
                        validateBackdatedAccountMovement(
                            account = sourceAcc,
                            occurredAtMillis = occurredAtMillis,
                            debitMinor = absAmount,
                            allowNegativeBalance = allowNegativeBalance,
                            allowPredatingOpening = allowPredatingOpening,
                        )?.let { err -> return LedgerResult.ValidationError(err) }

                        val postings = listOf(
                            posting(txId, SystemAccountIds.SAVINGS_RESERVE, absAmount, PostingRole.PRINCIPAL, now, relatedType = "SAVINGS_GOAL", relatedId = goal.id),
                            posting(txId, sourceAcc.id, -absAmount, PostingRole.PRINCIPAL, now, relatedType = "SAVINGS_GOAL", relatedId = goal.id),
                        )
                        insertBalancedHeaderAndPostings(
                            header = TransactionHeaderEntity(
                                id = txId,
                                idempotencyKey = idempotencyKey,
                                transactionType = TransactionType.SAVINGS_DEPOSIT,
                                purpose = TransactionPurpose.INTERNAL_MOVEMENT,
                                paymentMethod = if (sourceAcc.accountType == AccountType.CASH_WALLET) PaymentMethod.CASH else PaymentMethod.ONLINE_BANK_TRANSFER,
                                status = TransactionStatus.POSTED,
                                currency = sourceAcc.currency,
                                displayAmountMinor = absAmount,
                                occurredAtMillis = occurredAtMillis,
                                merchantOrRecipient = "Saved to ${goal.name}",
                                notes = notes?.trim()?.ifBlank { null },
                                relatedEntityType = "SAVINGS_GOAL",
                                relatedEntityId = goal.id,
                                createdAtMillis = now,
                                updatedAtMillis = now,
                            ),
                            postings = postings,
                        )
                    }
                } else {
                    // Taking money OUT of Separate Savings back into Cash Wallet or Bank Account
                    val destAccId = sourceAccountIdForTransfer
                        ?: return LedgerResult.ValidationError("Select the Cash Wallet or Bank account receiving this withdrawal")
                    val destAcc = coreDao.getAccountById(destAccId)
                        ?: return LedgerResult.ValidationError("Selected destination account was not found")
                    if (destAcc.isSystem || destAcc.isArchived || !destAcc.accountType.isLiquidAsset) {
                        return LedgerResult.ValidationError("Select an active Cash Wallet or Bank account")
                    }
                    checkPredatingOpeningBalance(destAcc, occurredAtMillis, allowPredatingOpening)?.let { err ->
                        return LedgerResult.ValidationError(err)
                    }

                    val postings = listOf(
                        posting(txId, destAcc.id, absAmount, PostingRole.PRINCIPAL, now, relatedType = "SAVINGS_GOAL", relatedId = goal.id),
                        posting(txId, SystemAccountIds.SAVINGS_RESERVE, -absAmount, PostingRole.PRINCIPAL, now, relatedType = "SAVINGS_GOAL", relatedId = goal.id),
                    )
                    insertBalancedHeaderAndPostings(
                        header = TransactionHeaderEntity(
                            id = txId,
                            idempotencyKey = idempotencyKey,
                            transactionType = TransactionType.SAVINGS_WITHDRAWAL,
                            purpose = TransactionPurpose.INTERNAL_MOVEMENT,
                            paymentMethod = if (destAcc.accountType == AccountType.CASH_WALLET) PaymentMethod.CASH else PaymentMethod.ONLINE_BANK_TRANSFER,
                            status = TransactionStatus.POSTED,
                            currency = destAcc.currency,
                            displayAmountMinor = absAmount,
                            occurredAtMillis = occurredAtMillis,
                            merchantOrRecipient = "Withdrawn from ${goal.name}",
                            notes = notes?.trim()?.ifBlank { null },
                            relatedEntityType = "SAVINGS_GOAL",
                            relatedEntityId = goal.id,
                            createdAtMillis = now,
                            updatedAtMillis = now,
                        ),
                        postings = postings,
                    )
                }
                linkedTxId = txId
            }

            SavingsGoalMode.VIRTUAL_RESERVATION -> {
                allocationType = SavingsAllocationType.VIRTUAL_RESERVATION
                // Ensure total virtual reservations do not silently exceed available eligible liquid funds
                if (signedAmountMinor > 0L && !allowExceedEligibleFunds) {
                    val eligibleAccounts = coreDao.getAllAccounts().filter {
                        !it.isSystem && !it.isArchived && it.accountType.isLiquidAsset &&
                            (goal.linkedAccountId == null || it.id == goal.linkedAccountId)
                    }
                    val eligibleFunds = eligibleAccounts.sumOf { ledgerDao.getAccountBalanceMinor(it.id) }
                    val allVirtualGoalIds = obligationDao.getAllSavingsGoals()
                        .filter { it.status == SavingsGoalStatus.ACTIVE && it.isVirtualReservation }
                        .filter { goal.linkedAccountId == null || it.linkedAccountId == goal.linkedAccountId }
                        .map { it.id }
                        .toSet()
                    val currentlyReservedAll = obligationDao.getAllSavingsAllocations()
                        .filter { it.goalId in allVirtualGoalIds }
                        .sumOf { it.amountMinor }
                        .coerceAtLeast(0L)
                    if (currentlyReservedAll + signedAmountMinor > eligibleFunds) {
                        return LedgerResult.ValidationError(
                            "Reservation exceeds available eligible funds (${Money.format((eligibleFunds - currentlyReservedAll).coerceAtLeast(0L))} unreserved)."
                        )
                    }
                }
            }

            SavingsGoalMode.LINKED_ACCOUNT_TRANSFER -> {
                allocationType = SavingsAllocationType.ACCOUNT_TRANSFER
                // Real transfer to/from linked savings account
                val targetSavingsAccId = goal.linkedAccountId
                    ?: return LedgerResult.ValidationError("Linked savings account is required for transfer-backed goals")
                val counterpartyAccId = sourceAccountIdForTransfer
                    ?: return LedgerResult.ValidationError("Select the source/destination account for this savings transfer")
                val fromId = if (signedAmountMinor > 0L) counterpartyAccId else targetSavingsAccId
                val toId = if (signedAmountMinor > 0L) targetSavingsAccId else counterpartyAccId
                val transferRes = recordInternalTransfer(
                    RecordTransferRequest(
                        transactionType = TransactionType.INTERNAL_TRANSFER,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        amountMinor = kotlin.math.abs(signedAmountMinor),
                        occurredAtMillis = occurredAtMillis,
                        notes = notes ?: "Savings Goal: ${goal.name}",
                        allowNegativeBalance = allowNegativeBalance,
                        allowPredatingOpening = allowPredatingOpening,
                        idempotencyKey = idempotencyKey,
                    )
                )
                when (transferRes) {
                    is LedgerResult.ValidationError -> return transferRes
                    is LedgerResult.Success -> linkedTxId = transferRes.data
                }
            }
        }

        obligationDao.upsertSavingsAllocation(
            SavingsAllocationEntity(
                id = UUID.randomUUID().toString(),
                goalId = goal.id,
                amountMinor = signedAmountMinor,
                allocationType = allocationType,
                linkedTransactionId = linkedTxId,
                occurredAtMillis = occurredAtMillis,
                notes = notes?.trim()?.ifBlank { null },
                createdAtMillis = now,
            )
        )
        val newStatus = when {
            goal.status == SavingsGoalStatus.ARCHIVED -> SavingsGoalStatus.ARCHIVED
            newReserved >= goal.targetAmountMinor -> SavingsGoalStatus.COMPLETED
            else -> SavingsGoalStatus.ACTIVE
        }
        obligationDao.upsertSavingsGoal(goal.copy(status = newStatus, updatedAtMillis = now))
        return LedgerResult.Success(Unit)
    }

    /**
     * Spends money directly out of a [SavingsGoalMode.SEPARATE_RESERVE] savings goal (e.g. piggy bank)
     * without altering Cash Wallet or Bank balances while recognizing the real expense under
     * [SpendFromSavingsRequest.categoryId] in Reports and Budgets.
     */
    suspend fun spendFromSavingsGoal(request: SpendFromSavingsRequest): LedgerResult<String> {
        if (request.amountMinor <= 0L) return LedgerResult.ValidationError("Expense amount must be greater than zero")
        checkNotFutureCompletedDate(request.occurredAtMillis, "Expense date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val existing = ledgerDao.getHeaderByIdempotencyKey(request.idempotencyKey)
            if (existing != null) return@withTransaction LedgerResult.Success(existing.id, duplicateSkipped = true)

            val goal = obligationDao.getSavingsGoalById(request.goalId)
                ?: return@withTransaction LedgerResult.ValidationError("Savings goal not found")
            if (goal.savingsMode != SavingsGoalMode.SEPARATE_RESERVE) {
                return@withTransaction LedgerResult.ValidationError(
                    "Direct spending from savings is only available for Separate Savings goals. For other goals, withdraw and record a normal expense."
                )
            }
            val currentSaved = obligationDao.getReservedAmountForGoal(goal.id)
            if (request.amountMinor > currentSaved) {
                return@withTransaction LedgerResult.ValidationError(
                    "Expense exceeds currently saved amount in '${goal.name}' (${Money.format(currentSaved)})."
                )
            }

            val now = clockMillis()
            ensureSavingsReserveSystemAccount(now)
            val txId = UUID.randomUUID().toString()
            val postings = listOf(
                posting(
                    txId = txId,
                    accountId = SystemAccountIds.EXPENSE,
                    amountMinor = request.amountMinor,
                    role = PostingRole.PRINCIPAL,
                    now = now,
                    categoryId = request.categoryId,
                    relatedType = "SAVINGS_GOAL",
                    relatedId = goal.id,
                ),
                posting(
                    txId = txId,
                    accountId = SystemAccountIds.SAVINGS_RESERVE,
                    amountMinor = -request.amountMinor,
                    role = PostingRole.PRINCIPAL,
                    now = now,
                    categoryId = request.categoryId,
                    relatedType = "SAVINGS_GOAL",
                    relatedId = goal.id,
                ),
            )
            val title = request.merchantOrRecipient?.trim()?.ifBlank { null }?.let {
                "$it (${goal.name})"
            } ?: "Spent from ${goal.name}"

            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = txId,
                    idempotencyKey = request.idempotencyKey,
                    transactionType = TransactionType.SAVINGS_EXPENSE,
                    purpose = TransactionPurpose.ORDINARY_EXPENSE,
                    paymentMethod = PaymentMethod.CASH,
                    status = TransactionStatus.POSTED,
                    currency = Money.DEFAULT_CURRENCY,
                    displayAmountMinor = request.amountMinor,
                    occurredAtMillis = request.occurredAtMillis,
                    merchantOrRecipient = title,
                    notes = request.notes?.trim()?.ifBlank { null },
                    categoryId = request.categoryId,
                    relatedEntityType = "SAVINGS_GOAL",
                    relatedEntityId = goal.id,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            obligationDao.upsertSavingsAllocation(
                SavingsAllocationEntity(
                    id = UUID.randomUUID().toString(),
                    goalId = goal.id,
                    amountMinor = -request.amountMinor,
                    allocationType = SavingsAllocationType.SEPARATE_RESERVE,
                    linkedTransactionId = txId,
                    occurredAtMillis = request.occurredAtMillis,
                    notes = request.notes?.trim()?.ifBlank { null } ?: "Spent: $title",
                    createdAtMillis = now,
                )
            )
            val newSaved = (currentSaved - request.amountMinor).coerceAtLeast(0L)
            val newStatus = when {
                goal.status == SavingsGoalStatus.ARCHIVED -> SavingsGoalStatus.ARCHIVED
                newSaved >= goal.targetAmountMinor -> SavingsGoalStatus.COMPLETED
                else -> SavingsGoalStatus.ACTIVE
            }
            obligationDao.upsertSavingsGoal(goal.copy(status = newStatus, updatedAtMillis = now))
            LedgerResult.Success(txId)
        }
    }

    /**
     * Safely voids/reverses a transaction by marking it VOIDED, posting an exact negated
     * REVERSAL_ENTRY journal, rolling back linked Loan/Installment/Bill records atomically,
     * and recording an immutable audit event.
     */
    suspend fun voidTransaction(
        transactionId: String,
        reason: String = "Voided by user",
    ): LedgerResult<String> {
        return database.withTransaction {
            val original = ledgerDao.getHeaderById(transactionId)
                ?: return@withTransaction LedgerResult.ValidationError("Transaction not found")
            if (original.status == TransactionStatus.VOIDED) {
                return@withTransaction LedgerResult.ValidationError("Transaction is already voided")
            }
            if (original.status == TransactionStatus.REVERSAL_ENTRY) {
                return@withTransaction LedgerResult.ValidationError("Cannot void a reversal entry")
            }
            val originalPostings = ledgerDao.getPostingsForTransaction(transactionId)
            val now = clockMillis()

            // Pre-check: if voiding a Friend-Paid Expense, ensure repayments don't exceed remaining principal
            val friendPaidLoan = if (
                original.paymentMethod == PaymentMethod.FRIEND_PAID &&
                original.relatedEntityType == "LOAN" &&
                original.relatedEntityId != null
            ) {
                val loan = obligationDao.getLoanById(original.relatedEntityId)
                if (loan != null) {
                    val paidSoFar = obligationDao.getActiveRepaymentsForLoan(loan.id).sumOf { it.principalPaidMinor }
                    val reducedPrincipal = loan.principalMinor - original.displayAmountMinor
                    if (reducedPrincipal < paidSoFar) {
                        return@withTransaction LedgerResult.ValidationError(
                            "Void repayments on '${loan.counterpartyName}' first before voiding this friend-paid expense."
                        )
                    }
                }
                loan
            } else {
                null
            }

            // 1. Mark original header VOIDED
            ledgerDao.updateHeaderStatus(transactionId, TransactionStatus.VOIDED, now)

            // 2. Insert balancing negated REVERSAL_ENTRY postings so total ledger postings sum cleanly
            val reversalId = UUID.randomUUID().toString()
            val negatedPostings = originalPostings.map { p ->
                LedgerPostingEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = reversalId,
                    accountId = p.accountId,
                    amountMinor = -p.amountMinor,
                    postingRole = p.postingRole,
                    categoryId = p.categoryId,
                    relatedEntityType = p.relatedEntityType,
                    relatedEntityId = p.relatedEntityId,
                    createdAtMillis = now,
                )
            }
            insertBalancedHeaderAndPostings(
                header = TransactionHeaderEntity(
                    id = reversalId,
                    idempotencyKey = "reversal_$transactionId",
                    transactionType = TransactionType.REVERSAL,
                    purpose = TransactionPurpose.CORRECTION_REVERSAL,
                    paymentMethod = original.paymentMethod,
                    status = TransactionStatus.REVERSAL_ENTRY,
                    currency = original.currency,
                    displayAmountMinor = original.displayAmountMinor,
                    occurredAtMillis = now,
                    merchantOrRecipient = "Reversal: ${original.merchantOrRecipient ?: original.transactionType.displayName}",
                    notes = reason,
                    categoryId = original.categoryId,
                    relatedEntityType = original.relatedEntityType,
                    relatedEntityId = original.relatedEntityId,
                    reversesTransactionId = transactionId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = negatedPostings,
            )

            // 3. Roll back linked obligation records atomically
            if (friendPaidLoan != null) {
                val newPrincipal = (friendPaidLoan.principalMinor - original.displayAmountMinor).coerceAtLeast(0L)
                obligationDao.upsertLoan(
                    friendPaidLoan.copy(
                        principalMinor = newPrincipal,
                        status = if (newPrincipal == 0L) LoanStatus.SETTLED else friendPaidLoan.status,
                        updatedAtMillis = now,
                    )
                )
                if (newPrincipal > 0L) {
                    recomputeLoanStatus(friendPaidLoan.id, now)
                }
            }

            val linkedSavingsAlloc = obligationDao.getSavingsAllocationByTransactionId(transactionId)
            if (linkedSavingsAlloc != null) {
                obligationDao.deleteSavingsAllocationByTransactionId(transactionId)
                obligationDao.getSavingsGoalById(linkedSavingsAlloc.goalId)?.let { goal ->
                    val recomputed = obligationDao.getReservedAmountForGoal(goal.id).coerceAtLeast(0L)
                    val newStatus = when {
                        goal.status == SavingsGoalStatus.ARCHIVED -> SavingsGoalStatus.ARCHIVED
                        recomputed >= goal.targetAmountMinor -> SavingsGoalStatus.COMPLETED
                        else -> SavingsGoalStatus.ACTIVE
                    }
                    obligationDao.upsertSavingsGoal(goal.copy(status = newStatus, updatedAtMillis = now))
                }
            }

            val loanRepayment = obligationDao.getLoanRepaymentByTransactionId(transactionId)
            if (loanRepayment != null && !loanRepayment.isReversed) {
                obligationDao.upsertLoanRepayment(loanRepayment.copy(isReversed = true))
                recomputeLoanStatus(loanRepayment.loanId, now)
            }

            val installmentPayments = obligationDao.getInstallmentPaymentsByTransactionId(transactionId)
            if (installmentPayments.isNotEmpty()) {
                val touchedPlanIds = mutableSetOf<String>()
                for (payment in installmentPayments) {
                    if (!payment.isReversed) {
                        obligationDao.upsertInstallmentPayment(payment.copy(isReversed = true))
                        val schedule = obligationDao.getInstallmentScheduleById(payment.scheduleId)
                        if (schedule != null) {
                            val restoredPaid = (schedule.paidAmountMinor - payment.principalPaidMinor).coerceAtLeast(0L)
                            val restoredFee = (schedule.feeAmountMinor - payment.feePaidMinor).coerceAtLeast(0L)
                            val restoredStatus = computeScheduleStatus(schedule.expectedAmountMinor, restoredPaid, schedule.dueDateMillis, now)
                            obligationDao.upsertInstallmentSchedule(
                                schedule.copy(
                                    paidAmountMinor = restoredPaid,
                                    feeAmountMinor = restoredFee,
                                    status = restoredStatus,
                                    updatedAtMillis = now,
                                )
                            )
                        }
                        touchedPlanIds.add(payment.planId)
                    }
                }
                touchedPlanIds.forEach { recomputeInstallmentPlanStatus(it, now) }
            }

            val billOccurrence = obligationDao.getBillOccurrenceByTransactionId(transactionId)
            if (billOccurrence != null) {
                val restoredPaid = (billOccurrence.actualPaidAmountMinor - original.displayAmountMinor).coerceAtLeast(0L)
                val todayStart = RecurrenceDateCalculator.localDateToStartOfDayMillis(
                    RecurrenceDateCalculator.millisToLocalDate(now)
                )
                val restoredStatus = when {
                    restoredPaid > 0L -> BillOccurrenceStatus.PARTIALLY_PAID
                    billOccurrence.dueDateMillis < todayStart -> BillOccurrenceStatus.OVERDUE
                    else -> BillOccurrenceStatus.PENDING
                }
                obligationDao.upsertBillOccurrence(
                    billOccurrence.copy(
                        actualPaidAmountMinor = restoredPaid,
                        status = restoredStatus,
                        linkedTransactionId = null,
                        updatedAtMillis = now,
                    )
                )
            }

            logAudit("TRANSACTION", transactionId, "TRANSACTION_VOIDED", "Voided ${original.transactionType.displayName} (${Money.format(original.displayAmountMinor, original.currency)}): $reason", now)
            LedgerResult.Success(reversalId)
        }
    }

    /**
     * Edits a posted transaction atomically:
     * - For linked obligation, repayment, credit card repayment, opening balance, and balance
     *   adjustment transactions: safely updates the authoritative effective date, merchant,
     *   reference, and notes in-place AND syncs linked repayment/loan/installment dates without
     *   altering scheduled due dates or deducting money twice.
     * - For standard expenses, income, refunds, transfers, and recurring bill payments: reverses
     *   the original and posts the corrected replacement linked via supersedesTransactionId,
     *   preserving bill occurrence linkage and full audit history without duplicating deductions.
     */
    suspend fun editTransaction(request: EditTransactionRequest): LedgerResult<String> {
        if (request.newAmountMinor <= 0L) return LedgerResult.ValidationError("Amount must be greater than zero")
        checkNotFutureCompletedDate(request.newOccurredAtMillis, "Transaction date")?.let {
            return LedgerResult.ValidationError(it)
        }

        return database.withTransaction {
            val original = ledgerDao.getHeaderById(request.originalTransactionId)
                ?: return@withTransaction LedgerResult.ValidationError("Original transaction not found")
            if (original.status != TransactionStatus.POSTED) {
                return@withTransaction LedgerResult.ValidationError("Only active posted transactions can be edited")
            }
            if (original.transactionType == TransactionType.REVERSAL) {
                return@withTransaction LedgerResult.ValidationError("Reversal entries cannot be edited")
            }

            val linkedDateOnlyTypes = setOf(
                TransactionType.LOAN_GIVEN,
                TransactionType.LOAN_RECEIVED,
                TransactionType.LOAN_REPAYMENT_PAID,
                TransactionType.LOAN_REPAYMENT_RECEIVED,
                TransactionType.INSTALLMENT_PURCHASE,
                TransactionType.INSTALLMENT_PAYMENT,
                TransactionType.CREDIT_CARD_REPAYMENT,
                TransactionType.EXISTING_DEBT_SETUP,
                TransactionType.EXISTING_INSTALLMENT_SETUP,
                TransactionType.OPENING_BALANCE,
                TransactionType.BALANCE_ADJUSTMENT,
                TransactionType.SAVINGS_DEPOSIT,
                TransactionType.SAVINGS_WITHDRAWAL,
                TransactionType.SAVINGS_EXPENSE,
            )

            val now = clockMillis()
            if (original.transactionType in linkedDateOnlyTypes || original.paymentMethod == PaymentMethod.FRIEND_PAID) {
                // Validate new date against opening balance dates of touched non-system accounts
                if (original.transactionType != TransactionType.OPENING_BALANCE) {
                    val postings = ledgerDao.getPostingsForTransaction(original.id)
                    for (p in postings) {
                        val acc = coreDao.getAccountById(p.accountId)
                        if (acc != null && !acc.isSystem) {
                            checkPredatingOpeningBalance(acc, request.newOccurredAtMillis, request.allowPredatingOpening)?.let { err ->
                                return@withTransaction LedgerResult.ValidationError(err)
                            }
                        }
                    }
                }

                val oldDate = RecurrenceDateCalculator.millisToLocalDate(original.occurredAtMillis)
                val newDate = RecurrenceDateCalculator.millisToLocalDate(request.newOccurredAtMillis)
                val effectiveMillis = if (original.transactionType == TransactionType.OPENING_BALANCE) {
                    RecurrenceDateCalculator.localDateToStartOfDayMillis(newDate)
                } else {
                    request.newOccurredAtMillis
                }

                val canEditCategory = original.paymentMethod == PaymentMethod.FRIEND_PAID ||
                    original.transactionType == TransactionType.SAVINGS_EXPENSE
                val updatedCategoryId = if (canEditCategory) request.newCategoryId else original.categoryId

                ledgerDao.upsertHeaders(
                    listOf(
                        original.copy(
                            occurredAtMillis = effectiveMillis,
                            categoryId = updatedCategoryId,
                            merchantOrRecipient = request.newMerchantOrRecipient?.trim()?.ifBlank { null } ?: original.merchantOrRecipient,
                            referenceNumber = request.newReferenceNumber?.trim()?.ifBlank { null },
                            notes = request.newNotes?.trim()?.ifBlank { null },
                            updatedAtMillis = now,
                        )
                    )
                )
                if (canEditCategory && updatedCategoryId != original.categoryId) {
                    val updatedPostings = ledgerDao.getPostingsForTransaction(original.id).map { p ->
                        p.copy(categoryId = updatedCategoryId)
                    }
                    ledgerDao.upsertPostings(updatedPostings)
                }

                // Sync linked payment/origin date without ever modifying scheduled due dates
                val loanRepayment = obligationDao.getLoanRepaymentByTransactionId(original.id)
                if (loanRepayment != null) {
                    obligationDao.upsertLoanRepayment(loanRepayment.copy(paidAtMillis = effectiveMillis))
                }
                if (original.relatedEntityType == "LOAN" && original.relatedEntityId != null) {
                    val loan = obligationDao.getLoanById(original.relatedEntityId)
                    if (loan != null && loan.initialTransactionId == original.id) {
                        obligationDao.upsertLoan(loan.copy(loanDateMillis = effectiveMillis, updatedAtMillis = now))
                    }
                }
                val linkedSavingsAlloc = obligationDao.getSavingsAllocationByTransactionId(original.id)
                if (linkedSavingsAlloc != null) {
                    obligationDao.upsertSavingsAllocation(linkedSavingsAlloc.copy(occurredAtMillis = effectiveMillis))
                }
                val instPayments = obligationDao.getInstallmentPaymentsByTransactionId(original.id)
                instPayments.forEach { pay ->
                    obligationDao.upsertInstallmentPayment(pay.copy(paidAtMillis = effectiveMillis))
                }
                if (original.relatedEntityType == "INSTALLMENT_PLAN" && original.relatedEntityId != null) {
                    val plan = obligationDao.getInstallmentPlanById(original.relatedEntityId)
                    if (plan != null && plan.initialTransactionId == original.id) {
                        obligationDao.upsertInstallmentPlan(plan.copy(purchaseDateMillis = effectiveMillis, updatedAtMillis = now))
                    }
                }
                if (original.transactionType == TransactionType.OPENING_BALANCE &&
                    original.relatedEntityType == "ACCOUNT" &&
                    original.relatedEntityId != null
                ) {
                    coreDao.getAccountById(original.relatedEntityId)?.let { acc ->
                        coreDao.updateAccount(acc.copy(openingBalanceDateMillis = effectiveMillis, updatedAtMillis = now))
                    }
                }

                logAudit(
                    entityType = "TRANSACTION",
                    entityId = original.id,
                    action = "TRANSACTION_DATE_UPDATED",
                    summary = "Updated effective date of ${original.transactionType.displayName} from $oldDate to $newDate",
                    nowMillis = now,
                )
                return@withTransaction LedgerResult.Success(original.id)
            }

            val srcAcc = coreDao.getAccountById(request.newSourceAccountId)
                ?: return@withTransaction LedgerResult.ValidationError("Selected account not found")
            if (srcAcc.isArchived) return@withTransaction LedgerResult.ValidationError("Selected account is archived")

            checkPredatingOpeningBalance(srcAcc, request.newOccurredAtMillis, request.allowPredatingOpening)?.let { err ->
                return@withTransaction LedgerResult.ValidationError(err)
            }
            if (request.newDestinationAccountId != null) {
                coreDao.getAccountById(request.newDestinationAccountId)?.let { dst ->
                    checkPredatingOpeningBalance(dst, request.newOccurredAtMillis, request.allowPredatingOpening)?.let { err ->
                        return@withTransaction LedgerResult.ValidationError(err)
                    }
                }
            }

            val linkedBillBeforeVoid = obligationDao.getBillOccurrenceByTransactionId(original.id)
            val voidResult = voidTransaction(original.id, reason = "Edited by user")
            if (voidResult is LedgerResult.ValidationError) return@withTransaction voidResult

            val newTxId = UUID.randomUUID().toString()

            val postings = when (original.transactionType) {
                TransactionType.EXPENSE, TransactionType.ONLINE_PAYMENT, TransactionType.RECURRING_BILL_PAYMENT -> {
                    if (srcAcc.accountType.isLiquidAsset && !request.allowNegativeBalance) {
                        val bal = ledgerDao.getAccountBalanceMinor(srcAcc.id)
                        if (bal < request.newAmountMinor) {
                            throw InsufficientFundsRollbackException(
                                "Insufficient balance in ${srcAcc.nickname} (available: ${Money.format(bal, srcAcc.currency)})"
                            )
                        }
                    }
                    listOf(
                        posting(newTxId, SystemAccountIds.EXPENSE, request.newAmountMinor, PostingRole.PRINCIPAL, now, categoryId = request.newCategoryId),
                        posting(newTxId, srcAcc.id, -request.newAmountMinor, PostingRole.PRINCIPAL, now, categoryId = request.newCategoryId),
                    )
                }
                TransactionType.INCOME -> listOf(
                    posting(newTxId, srcAcc.id, request.newAmountMinor, PostingRole.PRINCIPAL, now, categoryId = request.newCategoryId),
                    posting(newTxId, SystemAccountIds.INCOME, -request.newAmountMinor, PostingRole.PRINCIPAL, now, categoryId = request.newCategoryId),
                )
                TransactionType.REFUND -> listOf(
                    posting(newTxId, srcAcc.id, request.newAmountMinor, PostingRole.REFUND, now, categoryId = request.newCategoryId),
                    posting(newTxId, SystemAccountIds.REFUND, -request.newAmountMinor, PostingRole.REFUND, now, categoryId = request.newCategoryId),
                )
                TransactionType.INTERNAL_TRANSFER, TransactionType.ATM_WITHDRAWAL, TransactionType.CASH_DEPOSIT, TransactionType.WALLET_TRANSFER -> {
                    val destId = request.newDestinationAccountId
                        ?: throw InsufficientFundsRollbackException("Destination account is required for transfers")
                    if (destId == srcAcc.id) {
                        throw InsufficientFundsRollbackException("Source and destination accounts must be different")
                    }
                    if (!request.allowNegativeBalance && ledgerDao.getAccountBalanceMinor(srcAcc.id) < request.newAmountMinor) {
                        throw InsufficientFundsRollbackException("Insufficient balance in ${srcAcc.nickname}")
                    }
                    listOf(
                        posting(newTxId, destId, request.newAmountMinor, PostingRole.PRINCIPAL, now),
                        posting(newTxId, srcAcc.id, -request.newAmountMinor, PostingRole.PRINCIPAL, now),
                    )
                }
                else -> {
                    throw InsufficientFundsRollbackException("Editing is not supported for ${original.transactionType.displayName}; please void and re-record.")
                }
            }

            insertBalancedHeaderAndPostings(
                header = original.copy(
                    id = newTxId,
                    idempotencyKey = "edit_${original.id}_$now",
                    paymentMethod = request.newPaymentMethod,
                    status = TransactionStatus.POSTED,
                    displayAmountMinor = request.newAmountMinor,
                    occurredAtMillis = request.newOccurredAtMillis,
                    merchantOrRecipient = request.newMerchantOrRecipient?.trim()?.ifBlank { null },
                    referenceNumber = request.newReferenceNumber?.trim()?.ifBlank { null },
                    notes = request.newNotes?.trim()?.ifBlank { null },
                    categoryId = request.newCategoryId,
                    supersedesTransactionId = original.id,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                postings = postings,
            )

            // Restore recurring bill occurrence linkage onto the edited transaction cleanly
            if (linkedBillBeforeVoid != null) {
                val paidNow = request.newAmountMinor
                val newStatus = if (paidNow >= linkedBillBeforeVoid.expectedAmountMinor) {
                    BillOccurrenceStatus.PAID
                } else {
                    BillOccurrenceStatus.PARTIALLY_PAID
                }
                obligationDao.upsertBillOccurrence(
                    linkedBillBeforeVoid.copy(
                        actualPaidAmountMinor = paidNow,
                        status = newStatus,
                        linkedTransactionId = newTxId,
                        updatedAtMillis = now,
                    )
                )
            }

            val oldDate = RecurrenceDateCalculator.millisToLocalDate(original.occurredAtMillis)
            val newDate = RecurrenceDateCalculator.millisToLocalDate(request.newOccurredAtMillis)
            logAudit(
                "TRANSACTION",
                newTxId,
                "TRANSACTION_EDITED",
                "Edited transaction (replaced ${original.id}) to ${Money.format(request.newAmountMinor, original.currency)} effective $newDate (was $oldDate)",
                now,
            )
            LedgerResult.Success(newTxId)
        }
    }

    suspend fun archiveAccount(accountId: String, allowNonZeroArchive: Boolean = false): LedgerResult<Unit> {
        return database.withTransaction {
            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isSystem) return@withTransaction LedgerResult.ValidationError("System accounts cannot be archived")
            if (account.isDefaultCashWallet) return@withTransaction LedgerResult.ValidationError("Default Cash Wallet cannot be archived")

            val rawBalance = ledgerDao.getAccountBalanceMinor(accountId)
            val effectiveBalance = if (account.accountType == AccountType.CREDIT_CARD) -rawBalance else rawBalance
            if (effectiveBalance != 0L && !allowNonZeroArchive) {
                return@withTransaction LedgerResult.ValidationError(
                    "This account has a non-zero balance (${Money.format(effectiveBalance, account.currency)}). Transfer or reconcile the balance to zero before archiving."
                )
            }
            val now = clockMillis()
            coreDao.setAccountArchived(accountId, archived = true, updatedAt = now)
            logAudit("ACCOUNT", accountId, "ACCOUNT_ARCHIVED", "Archived account ${account.nickname} (balance: ${Money.format(effectiveBalance, account.currency)})", now)
            LedgerResult.Success(Unit)
        }
    }

    suspend fun restoreAccount(accountId: String): LedgerResult<Unit> {
        return database.withTransaction {
            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            val now = clockMillis()
            coreDao.setAccountArchived(accountId, archived = false, updatedAt = now)
            logAudit("ACCOUNT", accountId, "ACCOUNT_RESTORED", "Restored account ${account.nickname}", now)
            LedgerResult.Success(Unit)
        }
    }

    suspend fun deleteAccountIfUnused(accountId: String): LedgerResult<Unit> {
        return database.withTransaction {
            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isSystem || account.isDefaultCashWallet) {
                return@withTransaction LedgerResult.ValidationError("This account cannot be deleted")
            }
            val postingsCount = ledgerDao.getPostingCountForAccount(accountId)
            if (postingsCount > 0) {
                return@withTransaction LedgerResult.ValidationError(
                    "Accounts with transaction history cannot be deleted. Archive the account instead to preserve accounting history."
                )
            }
            val now = clockMillis()
            coreDao.deleteCardsForAccount(accountId)
            coreDao.clearTemplateSourceAccount(accountId, now)
            coreDao.clearTemplateDestinationAccount(accountId, now)
            coreDao.deleteAccountById(accountId)
            logAudit("ACCOUNT", accountId, "ACCOUNT_DELETED", "Deleted unused account ${account.nickname}", now)
            LedgerResult.Success(Unit)
        }
    }

    /**
     * Inspects EVERY financial dependency attached to [accountId] inside a consistent Room
     * transaction so the UI can show an exact impact preview and strictly block unsafe deletions
     * that would corrupt another account's balance or break loan/KOKO/bill schedules.
     */
    suspend fun inspectAccountDeletionImpact(accountId: String): LedgerResult<AccountDeletionImpact> {
        return database.withTransaction {
            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            LedgerResult.Success(computeAccountDeletionImpactInternal(account))
        }
    }

    /**
     * Permanently deletes an account atomically:
     * - Never deletes system accounts or the default Cash Wallet (use [clearAccountData] for the
     *   default Cash Wallet to wipe its history & reset its balance to 0.00).
     * - By default ([allowCascadeLinkedDependencies] = false), strictly blocks deletion whenever
     *   cross-account transfers, loans, KOKO/installment plans, recurring bills, or linked savings
     *   goals reference the account.
     * - When the user explicitly acknowledges all linked dependencies ([allowCascadeLinkedDependencies] = true)
     *   after typed confirmation and fresh fingerprint verification, atomically unlinks dependent
     *   module preferences, deletes BOTH sides of every affected balanced journal entry, recomputes
     *   affected loan/KOKO/bill/savings statuses cleanly, removes linked cards & attachments, and
     *   deletes the account inside one single Room transaction.
     */
    suspend fun deleteAccountSafely(
        accountId: String,
        allowCascadeOwnTransactions: Boolean = false,
        allowCascadeLinkedDependencies: Boolean = false,
    ): LedgerResult<AccountDeletionSummary> {
        return database.withTransaction {
            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isSystem) {
                return@withTransaction LedgerResult.ValidationError("System ledger accounts cannot be deleted.")
            }
            if (account.isDefaultCashWallet) {
                return@withTransaction LedgerResult.ValidationError(
                    "The default Cash Wallet cannot be deleted because Walletora requires an active cash wallet. Use Clear Account Data to reset its history and balance to 0.00."
                )
            }
            val impact = computeAccountDeletionImpactInternal(account)
            if (!impact.canSafelyDeletePermanently && !allowCascadeLinkedDependencies) {
                return@withTransaction LedgerResult.ValidationError(
                    impact.blockingReasons.firstOrNull()
                        ?: "This account cannot be permanently deleted because other financial records depend on it. Archive it instead."
                )
            }
            if (impact.requiresCascadeConfirmation && !allowCascadeOwnTransactions && !allowCascadeLinkedDependencies) {
                return@withTransaction LedgerResult.ValidationError(
                    "Confirm removal of ${impact.nonOpeningTransactionCount} standalone transaction(s) associated with ${account.nickname}, or archive the account instead."
                )
            }

            val now = clockMillis()
            val allAccountTxs = ledgerDao.getAllTransactionsForAccountRaw(accountId)
            val txIds = allAccountTxs.map { it.header.id }.toSet()

            // Atomically unlink & delete BOTH sides of every journal entry touching this account
            val attachmentsToDelete = detachAndDeleteTransactionsAtomic(txIds, now)

            // Unlink account references across obligations, savings, templates & cards
            obligationDao.clearLoanPreferredAccount(accountId, now)
            obligationDao.clearInstallmentPreferredAccount(accountId, now)
            obligationDao.clearBillPreferredAccount(accountId, now)
            obligationDao.clearSavingsGoalLinkedAccount(accountId, now)

            val cards = coreDao.getCardsForAccount(accountId)
            coreDao.deleteCardsForAccount(accountId)
            coreDao.clearTemplateSourceAccount(accountId, now)
            coreDao.clearTemplateDestinationAccount(accountId, now)
            coreDao.deleteAccountById(accountId)

            logAudit(
                entityType = "ACCOUNT",
                entityId = accountId,
                action = "ACCOUNT_DELETED",
                summary = "Permanently deleted ${account.nickname} (${txIds.size} journal entry/entries, ${cards.size} card(s), ${attachmentsToDelete.size} receipt(s) removed atomically).",
                nowMillis = now,
            )

            LedgerResult.Success(
                AccountDeletionSummary(
                    accountId = account.id,
                    accountNickname = account.nickname,
                    deletedTransactionCount = allAccountTxs.count { it.header.status == TransactionStatus.POSTED },
                    deletedCardCount = cards.size,
                    deletedAttachments = attachmentsToDelete,
                )
            )
        }
    }

    /**
     * Permanently clears all transaction history & data for ANY user account (including the
     * default Cash Wallet, Bank Accounts, Digital Wallets, and Credit Cards) while keeping
     * the account itself active at a 0.00 balance.
     * Both sides of every affected double-entry journal entry are deleted atomically and all
     * dependent loan/installment/bill/savings states are recalculated cleanly.
     */
    suspend fun clearAccountData(accountId: String): LedgerResult<AccountClearSummary> {
        return database.withTransaction {
            val account = coreDao.getAccountById(accountId)
                ?: return@withTransaction LedgerResult.ValidationError("Account not found")
            if (account.isSystem) {
                return@withTransaction LedgerResult.ValidationError("System ledger accounts cannot be cleared directly.")
            }

            val now = clockMillis()
            val impact = computeAccountDeletionImpactInternal(account)
            val allAccountTxs = ledgerDao.getAllTransactionsForAccountRaw(accountId)
            val txIds = allAccountTxs.map { it.header.id }.toSet()
            val postedCount = allAccountTxs.count { it.header.status == TransactionStatus.POSTED }

            val attachmentsToDelete = detachAndDeleteTransactionsAtomic(txIds, now)

            coreDao.updateAccount(
                account.copy(
                    openingBalanceDateMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(
                        RecurrenceDateCalculator.millisToLocalDate(now)
                    ),
                    updatedAtMillis = now,
                )
            )

            logAudit(
                entityType = "ACCOUNT",
                entityId = accountId,
                action = "ACCOUNT_DATA_CLEARED",
                summary = "Cleared all data & history for ${account.nickname} ($postedCount posted entry/entries, ${impact.linkedTransferCount} linked transfer(s), ${attachmentsToDelete.size} receipt(s) removed; balance reset to 0.00).",
                nowMillis = now,
            )

            LedgerResult.Success(
                AccountClearSummary(
                    accountId = account.id,
                    accountNickname = account.nickname,
                    clearedTransactionCount = postedCount,
                    clearedTransferCount = impact.linkedTransferCount,
                    deletedAttachments = attachmentsToDelete,
                )
            )
        }
    }

    /**
     * Permanently deletes a single transaction from history (including any paired reversal entry),
     * removing both sides of its double-entry postings and cleanly recalculating linked loan,
     * installment, recurring bill, or savings balances atomically.
     */
    suspend fun deleteTransactionPermanently(transactionId: String): LedgerResult<TransactionDeletionSummary> {
        return database.withTransaction {
            val header = ledgerDao.getHeaderById(transactionId)
                ?: return@withTransaction LedgerResult.ValidationError("Transaction not found")
            if (header.status == TransactionStatus.REVERSAL_ENTRY) {
                return@withTransaction LedgerResult.ValidationError(
                    "Reversal entries are removed automatically when deleting the original transaction."
                )
            }
            val now = clockMillis()
            val label = header.merchantOrRecipient?.takeIf { it.isNotBlank() }
                ?: header.transactionType.displayName

            val attachmentsToDelete = detachAndDeleteTransactionsAtomic(setOf(transactionId), now)

            logAudit(
                entityType = "TRANSACTION",
                entityId = transactionId,
                action = "TRANSACTION_DELETED_PERMANENTLY",
                summary = "Permanently deleted transaction '$label' (${Money.format(header.displayAmountMinor, header.currency)}).",
                nowMillis = now,
            )

            LedgerResult.Success(
                TransactionDeletionSummary(
                    transactionId = transactionId,
                    label = label,
                    deletedAttachments = attachmentsToDelete,
                )
            )
        }
    }

    /**
     * Permanently deletes ALL transaction history in the active workspace while preserving
     * every user account (reset to 0.00), cards, categories, recipients, templates, budgets,
     * savings goal definitions, recurring bill schedules, and app settings.
     */
    suspend fun clearAllTransactionHistory(): LedgerResult<HistoryClearSummary> {
        return database.withTransaction {
            val now = clockMillis()
            val allHeaders = ledgerDao.getAllHeadersRaw()
            val postedCount = allHeaders.count { it.status == TransactionStatus.POSTED }
            val allTxIds = allHeaders.map { it.id }

            val attachmentsToDelete = if (allTxIds.isNotEmpty()) {
                allTxIds.chunked(200).flatMap { chunk -> coreDao.getAttachmentsForTransactions(chunk) }
            } else {
                emptyList()
            }
            if (attachmentsToDelete.isNotEmpty()) {
                attachmentsToDelete.map { it.id }.chunked(200).forEach { chunk ->
                    coreDao.deleteAttachmentsByIds(chunk)
                }
            }

            // Reset obligation & savings payment links cleanly before wiping ledger rows
            obligationDao.deleteAllLoanRepayments()
            val allLoans = obligationDao.getAllLoans()
            allLoans.forEach { loan ->
                if (loan.initialTransactionId != null || loan.status != LoanStatus.ACTIVE) {
                    obligationDao.upsertLoan(
                        loan.copy(
                            initialTransactionId = null,
                            status = if (loan.principalMinor > 0L) LoanStatus.ACTIVE else LoanStatus.SETTLED,
                            updatedAtMillis = now,
                        )
                    )
                }
            }

            obligationDao.deleteAllInstallmentPayments()
            val todayStart = RecurrenceDateCalculator.localDateToStartOfDayMillis(
                RecurrenceDateCalculator.millisToLocalDate(now)
            )
            obligationDao.getAllInstallmentPlans().forEach { plan ->
                val schedules = obligationDao.getSchedulesForPlan(plan.id)
                schedules.forEach { sched ->
                    // Preserve pre-install paid slots on ongoing plans; reset Walletora-paid slots
                    val shouldReset = !plan.isExistingPreInstall || sched.paidAmountMinor > 0L
                    if (shouldReset && !plan.isExistingPreInstall) {
                        val nextStatus = if (sched.dueDateMillis < todayStart) {
                            InstallmentScheduleStatus.OVERDUE
                        } else {
                            InstallmentScheduleStatus.UPCOMING
                        }
                        obligationDao.upsertInstallmentSchedule(
                            sched.copy(paidAmountMinor = 0L, status = nextStatus, updatedAtMillis = now)
                        )
                    }
                }
                if (plan.initialTransactionId != null || plan.status == InstallmentPlanStatus.COMPLETED) {
                    obligationDao.upsertInstallmentPlan(
                        plan.copy(
                            initialTransactionId = null,
                            status = InstallmentPlanStatus.ACTIVE,
                            updatedAtMillis = now,
                        )
                    )
                }
            }

            obligationDao.getAllBillOccurrences().forEach { occ ->
                if (occ.linkedTransactionId != null || occ.actualPaidAmountMinor > 0L) {
                    val nextStatus = if (occ.dueDateMillis < todayStart) {
                        BillOccurrenceStatus.OVERDUE
                    } else {
                        BillOccurrenceStatus.PENDING
                    }
                    obligationDao.upsertBillOccurrence(
                        occ.copy(
                            linkedTransactionId = null,
                            actualPaidAmountMinor = 0L,
                            status = nextStatus,
                            updatedAtMillis = now,
                        )
                    )
                }
            }

            obligationDao.deleteAllSavingsAllocations()
            obligationDao.getAllSavingsGoals().forEach { g ->
                if (g.status == SavingsGoalStatus.COMPLETED) {
                    obligationDao.upsertSavingsGoal(g.copy(status = SavingsGoalStatus.ACTIVE, updatedAtMillis = now))
                }
            }

            // Delete all postings first (FK RESTRICT), then headers
            ledgerDao.deleteAllPostings()
            ledgerDao.deleteAllHeaders()

            logAudit(
                entityType = "WORKSPACE",
                entityId = "ALL_HISTORY",
                action = "ALL_HISTORY_CLEARED",
                summary = "Permanently cleared all transaction history ($postedCount posted entry/entries, ${attachmentsToDelete.size} receipt(s)). All accounts preserved at 0.00.",
                nowMillis = now,
            )

            LedgerResult.Success(
                HistoryClearSummary(
                    clearedTransactionCount = postedCount,
                    deletedAttachments = attachmentsToDelete,
                )
            )
        }
    }

    /**
     * Shared atomic helper that cleanly detaches/recalculates all dependent loans, installments,
     * recurring bills, savings allocations, and encrypted receipt rows for [initialTxIds] (plus
     * any paired reversal entries), then deletes BOTH sides of every balanced journal entry.
     */
    private suspend fun detachAndDeleteTransactionsAtomic(
        initialTxIds: Set<String>,
        now: Long,
    ): List<AttachmentEntity> {
        if (initialTxIds.isEmpty()) return emptyList()

        // Expand with any paired REVERSAL_ENTRY headers so double-entry remains zero-sum
        val expandedTxIds = initialTxIds.toMutableSet()
        initialTxIds.chunked(200).forEach { chunk ->
            ledgerDao.getReversalHeadersForTransactions(chunk).forEach { rev ->
                expandedTxIds.add(rev.id)
            }
        }
        val txIdList = expandedTxIds.toList()
        val todayStart = RecurrenceDateCalculator.localDateToStartOfDayMillis(
            RecurrenceDateCalculator.millisToLocalDate(now)
        )

        // 1. Collect & remove attachments tied to deleted transactions
        val attachmentsToDelete = txIdList.chunked(200).flatMap { chunk ->
            coreDao.getAttachmentsForTransactions(chunk)
        }
        if (attachmentsToDelete.isNotEmpty()) {
            attachmentsToDelete.map { it.id }.chunked(200).forEach { chunk ->
                coreDao.deleteAttachmentsByIds(chunk)
            }
        }

        // 2. Clean up Loan Repayments & Friend-Paid Expense loan principals
        val affectedLoanIds = mutableSetOf<String>()
        val allLoanRepayments = obligationDao.getAllLoanRepayments()
        allLoanRepayments.forEach { rep ->
            if (rep.transactionId in expandedTxIds) affectedLoanIds.add(rep.loanId)
        }
        txIdList.chunked(200).forEach { chunk ->
            obligationDao.deleteLoanRepaymentsByTransactionIds(chunk)
            obligationDao.clearLoanInitialTransactionIds(chunk, now)
        }

        // Check if any deleted POSTED headers are Friend-Paid expenses linked to a loan
        val headersToDelete = txIdList.mapNotNull { ledgerDao.getHeaderById(it) }
        val friendExpenseDeductionByLoan = mutableMapOf<String, Long>()
        headersToDelete.forEach { h ->
            if (h.status == TransactionStatus.POSTED &&
                h.paymentMethod == PaymentMethod.FRIEND_PAID &&
                h.relatedEntityType == "LOAN" &&
                h.relatedEntityId != null
            ) {
                friendExpenseDeductionByLoan[h.relatedEntityId] =
                    (friendExpenseDeductionByLoan[h.relatedEntityId] ?: 0L) + h.displayAmountMinor
                affectedLoanIds.add(h.relatedEntityId)
            }
        }
        affectedLoanIds.forEach { loanId ->
            val loan = obligationDao.getLoanById(loanId) ?: return@forEach
            val deducted = friendExpenseDeductionByLoan[loanId] ?: 0L
            val newPrincipal = (loan.principalMinor - deducted).coerceAtLeast(0L)
            val activeRepayments = obligationDao.getActiveRepaymentsForLoan(loanId)
            val totalRepaid = activeRepayments.sumOf { it.principalPaidMinor }
            if (newPrincipal == 0L && activeRepayments.isEmpty()) {
                obligationDao.deleteLoanRepaymentsForLoan(loanId)
                obligationDao.deleteLoanById(loanId)
            } else {
                val effectivePrincipal = maxOf(newPrincipal, totalRepaid)
                val newStatus = when {
                    totalRepaid >= effectivePrincipal -> LoanStatus.SETTLED
                    totalRepaid > 0L -> LoanStatus.PARTIALLY_PAID
                    loan.dueDateMillis != null && loan.dueDateMillis < todayStart -> LoanStatus.OVERDUE
                    else -> LoanStatus.ACTIVE
                }
                obligationDao.upsertLoan(
                    loan.copy(
                        principalMinor = effectivePrincipal,
                        status = newStatus,
                        updatedAtMillis = now,
                    )
                )
            }
        }

        // 3. Clean up Installment Payments & recompute schedule/plan statuses
        val affectedPlanIds = mutableSetOf<String>()
        val deletedPaymentSumBySchedule = mutableMapOf<String, Long>()
        obligationDao.getAllInstallmentPayments().forEach { pay ->
            if (pay.transactionId in expandedTxIds) {
                affectedPlanIds.add(pay.planId)
                if (!pay.isReversed) {
                    deletedPaymentSumBySchedule[pay.scheduleId] =
                        (deletedPaymentSumBySchedule[pay.scheduleId] ?: 0L) + pay.principalPaidMinor
                }
            }
        }
        txIdList.chunked(200).forEach { chunk ->
            obligationDao.deleteInstallmentPaymentsByTransactionIds(chunk)
            obligationDao.clearInstallmentInitialTransactionIds(chunk, now)
        }
        affectedPlanIds.forEach { planId ->
            val plan = obligationDao.getInstallmentPlanById(planId) ?: return@forEach
            val schedules = obligationDao.getSchedulesForPlan(planId)
            var allPaid = schedules.isNotEmpty()
            schedules.forEach { sched ->
                val removed = deletedPaymentSumBySchedule[sched.id] ?: 0L
                val newPaid = (sched.paidAmountMinor - removed).coerceAtLeast(0L)
                val newStatus = when {
                    newPaid >= sched.expectedAmountMinor -> InstallmentScheduleStatus.PAID
                    newPaid > 0L -> InstallmentScheduleStatus.PARTIALLY_PAID
                    sched.dueDateMillis < todayStart -> InstallmentScheduleStatus.OVERDUE
                    else -> InstallmentScheduleStatus.UPCOMING
                }
                if (newStatus != InstallmentScheduleStatus.PAID) allPaid = false
                if (removed > 0L || newStatus != sched.status) {
                    obligationDao.upsertInstallmentSchedule(
                        sched.copy(paidAmountMinor = newPaid, status = newStatus, updatedAtMillis = now)
                    )
                }
            }
            val newPlanStatus = if (allPaid) InstallmentPlanStatus.COMPLETED else InstallmentPlanStatus.ACTIVE
            if (newPlanStatus != plan.status) {
                obligationDao.upsertInstallmentPlan(plan.copy(status = newPlanStatus, updatedAtMillis = now))
            }
        }

        // 4. Reset Recurring Bill Occurrences linked to deleted transactions
        obligationDao.getAllBillOccurrences().forEach { occ ->
            if (occ.linkedTransactionId != null && occ.linkedTransactionId in expandedTxIds) {
                val nextStatus = if (occ.dueDateMillis < todayStart) {
                    BillOccurrenceStatus.OVERDUE
                } else {
                    BillOccurrenceStatus.PENDING
                }
                obligationDao.upsertBillOccurrence(
                    occ.copy(
                        linkedTransactionId = null,
                        actualPaidAmountMinor = 0L,
                        status = nextStatus,
                        updatedAtMillis = now,
                    )
                )
            }
        }

        // 5. Clean up Savings Allocations linked to deleted transactions & recompute goal statuses
        val affectedGoalIds = mutableSetOf<String>()
        obligationDao.getAllSavingsAllocations().forEach { alloc ->
            if (alloc.linkedTransactionId != null && alloc.linkedTransactionId in expandedTxIds) {
                affectedGoalIds.add(alloc.goalId)
            }
        }
        txIdList.chunked(200).forEach { chunk ->
            obligationDao.deleteSavingsAllocationsByTransactionIds(chunk)
        }
        affectedGoalIds.forEach { goalId ->
            val goal = obligationDao.getSavingsGoalById(goalId) ?: return@forEach
            val reserved = obligationDao.getReservedAmountForGoal(goalId)
            val newStatus = if (reserved >= goal.targetAmountMinor && goal.targetAmountMinor > 0L) {
                SavingsGoalStatus.COMPLETED
            } else {
                SavingsGoalStatus.ACTIVE
            }
            if (newStatus != goal.status && goal.status != SavingsGoalStatus.ARCHIVED) {
                obligationDao.upsertSavingsGoal(goal.copy(status = newStatus, updatedAtMillis = now))
            }
        }

        // 6. Delete BOTH sides of every balanced journal entry (postings first for FK RESTRICT)
        txIdList.chunked(200).forEach { chunk ->
            ledgerDao.deletePostingsForTransactions(chunk)
            ledgerDao.deleteHeadersByIds(chunk)
        }

        return attachmentsToDelete
    }

    private suspend fun computeAccountDeletionImpactInternal(account: AccountEntity): AccountDeletionImpact {
        val accountId = account.id
        val allAccountsById = coreDao.getAllAccounts().associateBy { it.id }
        val rawBal = ledgerDao.getAccountBalanceMinor(accountId)
        val displayBal = if (account.accountType == AccountType.CREDIT_CARD) -rawBal else rawBal

        val allTxs = ledgerDao.getAllTransactionsForAccountRaw(accountId)
        val txIds = allTxs.map { it.header.id }.toSet()
        val postedTxs = allTxs.filter { it.header.status == TransactionStatus.POSTED }
        val nonOpeningPosted = postedTxs.filter { it.header.transactionType != TransactionType.OPENING_BALANCE }
        val openingOnly = nonOpeningPosted.isEmpty()

        val linkedCards = coreDao.getCardsForAccount(accountId)
        val attachments = if (txIds.isNotEmpty()) {
            txIds.toList().chunked(200).flatMap { coreDao.getAttachmentsForTransactions(it) }
        } else {
            emptyList()
        }

        // Cross-account transfer detection: ANY transaction touching another non-system user account
        val crossAccountTxs = allTxs.filter { tx ->
            tx.postings.any { p ->
                p.accountId != accountId && (allAccountsById[p.accountId]?.isSystem == false)
            }
        }

        // Linked KOKO / Installment Plans & Payments
        val allPlans = obligationDao.getAllInstallmentPlans()
        val allInstPayments = obligationDao.getAllInstallmentPayments()
        val linkedPlanIds = mutableSetOf<String>()
        allPlans.forEach { plan ->
            if (plan.preferredAccountId == accountId || (plan.initialTransactionId != null && plan.initialTransactionId in txIds)) {
                linkedPlanIds.add(plan.id)
            }
        }
        allInstPayments.forEach { pay ->
            if (pay.accountId == accountId || pay.transactionId in txIds) {
                linkedPlanIds.add(pay.planId)
            }
        }

        // Linked Loans & Loan Repayments
        val allLoans = obligationDao.getAllLoans()
        val allLoanRepayments = obligationDao.getAllLoanRepayments()
        val linkedLoanIds = mutableSetOf<String>()
        allLoans.forEach { loan ->
            if (loan.preferredAccountId == accountId || (loan.initialTransactionId != null && loan.initialTransactionId in txIds)) {
                linkedLoanIds.add(loan.id)
            }
        }
        allLoanRepayments.forEach { rep ->
            if (rep.accountId == accountId || rep.transactionId in txIds) {
                linkedLoanIds.add(rep.loanId)
            }
        }

        // Linked Recurring Bills & Paid Occurrences
        val allBills = obligationDao.getAllRecurringBills()
        val allBillOccurrences = obligationDao.getAllBillOccurrences()
        val linkedBillIds = mutableSetOf<String>()
        allBills.forEach { bill ->
            if (bill.preferredAccountId == accountId) linkedBillIds.add(bill.id)
        }
        allBillOccurrences.forEach { occ ->
            if (occ.linkedTransactionId != null && occ.linkedTransactionId in txIds) {
                linkedBillIds.add(occ.billId)
            }
        }

        // Linked Savings Goals & Allocations
        val allGoals = obligationDao.getAllSavingsGoals()
        val allAllocations = obligationDao.getAllSavingsAllocations()
        val linkedGoalIds = mutableSetOf<String>()
        allGoals.forEach { g ->
            if (g.linkedAccountId == accountId) linkedGoalIds.add(g.id)
        }
        allAllocations.forEach { alloc ->
            if (alloc.linkedTransactionId != null && alloc.linkedTransactionId in txIds) {
                linkedGoalIds.add(alloc.goalId)
            }
        }

        val blockingReasons = mutableListOf<String>()
        if (account.isSystem) {
            blockingReasons.add("System ledger accounts cannot be deleted.")
        }
        if (account.isDefaultCashWallet) {
            blockingReasons.add("The default Cash Wallet cannot be deleted because Walletora requires an active cash wallet. Edit its details or adjust its balance instead.")
        }
        if (crossAccountTxs.isNotEmpty()) {
            blockingReasons.add(
                "${crossAccountTxs.size} linked transfer(s) connect ${account.nickname} with another account. Permanently deleting this account would affect those related balances. Archive this account instead, or void the linked transfers first."
            )
        }
        if (linkedPlanIds.isNotEmpty()) {
            blockingReasons.add(
                "${linkedPlanIds.size} linked KOKO / installment plan(s) or installment payment(s) reference this account. Archive this account instead to keep installment schedules intact."
            )
        }
        if (linkedLoanIds.isNotEmpty()) {
            blockingReasons.add(
                "${linkedLoanIds.size} personal loan record(s) or repayment(s) depend on this account. Archive this account instead so loan balances remain accurate."
            )
        }
        if (linkedBillIds.isNotEmpty()) {
            blockingReasons.add(
                "${linkedBillIds.size} recurring bill schedule(s) or paid bill record(s) reference this account. Reassign or archive those schedules first, or archive this account instead."
            )
        }
        if (linkedGoalIds.isNotEmpty()) {
            blockingReasons.add(
                "${linkedGoalIds.size} savings goal(s) are linked to this account. Update those savings goals first, or archive this account instead."
            )
        }
        if (account.accountType == AccountType.CREDIT_CARD && displayBal > 0L && nonOpeningPosted.isNotEmpty()) {
            blockingReasons.add(
                "This credit card still carries an unpaid recorded debt of ${Money.format(displayBal, account.currency)} with transaction history. Settle or reconcile the balance and archive the card instead."
            )
        }

        val cascadeItems = mutableListOf<String>()
        if (postedTxs.isNotEmpty()) {
            cascadeItems.add("${postedTxs.size} posted ledger transaction(s) recorded solely on this account")
        }
        if (linkedCards.isNotEmpty()) {
            cascadeItems.add("${linkedCards.size} linked card record(s)")
        }
        if (attachments.isNotEmpty()) {
            cascadeItems.add("${attachments.size} encrypted receipt attachment(s)")
        }

        val canDelete = blockingReasons.isEmpty()
        return AccountDeletionImpact(
            account = account,
            currentBalanceMinor = displayBal,
            totalTransactionCount = postedTxs.size,
            nonOpeningTransactionCount = nonOpeningPosted.size,
            openingBalanceOnly = openingOnly,
            linkedCardCount = linkedCards.size,
            linkedTransferCount = crossAccountTxs.size,
            linkedInstallmentPlanCount = linkedPlanIds.size,
            linkedLoanCount = linkedLoanIds.size,
            linkedRecurringBillCount = linkedBillIds.size,
            linkedSavingsGoalCount = linkedGoalIds.size,
            attachmentCount = attachments.size,
            canSafelyDeletePermanently = canDelete,
            requiresCascadeConfirmation = canDelete && nonOpeningPosted.isNotEmpty(),
            blockingReasons = blockingReasons,
            cascadeSummaryItems = cascadeItems,
        )
    }

    private suspend fun insertBalancedHeaderAndPostings(
        header: TransactionHeaderEntity,
        postings: List<LedgerPostingEntity>,
    ) {
        require(postings.size >= 2) { "Double-entry ledger transaction requires at least 2 postings" }
        val sum = postings.sumOf { it.amountMinor }
        require(sum == 0L) { "Unbalanced journal entry detected: sum=$sum for tx=${header.id}" }
        ledgerDao.insertHeader(header)
        ledgerDao.insertPostings(postings)
    }

    private fun posting(
        txId: String,
        accountId: String,
        amountMinor: Long,
        role: PostingRole,
        now: Long,
        categoryId: String? = null,
        relatedType: String? = null,
        relatedId: String? = null,
    ) = LedgerPostingEntity(
        id = UUID.randomUUID().toString(),
        transactionId = txId,
        accountId = accountId,
        amountMinor = amountMinor,
        postingRole = role,
        categoryId = categoryId,
        relatedEntityType = relatedType,
        relatedEntityId = relatedId,
        createdAtMillis = now,
    )

    private suspend fun recomputeLoanStatus(loanId: String, nowMillis: Long) {
        val loan = obligationDao.getLoanById(loanId) ?: return
        val paid = obligationDao.getActiveRepaymentsForLoan(loanId).sumOf { it.principalPaidMinor }
        val newStatus = when {
            paid >= loan.principalMinor -> LoanStatus.SETTLED
            loan.dueDateMillis != null && loan.dueDateMillis < nowMillis -> LoanStatus.OVERDUE
            paid > 0L -> LoanStatus.PARTIALLY_PAID
            else -> LoanStatus.ACTIVE
        }
        obligationDao.upsertLoan(loan.copy(status = newStatus, updatedAtMillis = nowMillis))
    }

    private fun computeScheduleStatus(
        expectedMinor: Long,
        paidMinor: Long,
        dueDateMillis: Long,
        nowMillis: Long,
    ): InstallmentScheduleStatus {
        val todayStart = RecurrenceDateCalculator.localDateToStartOfDayMillis(
            RecurrenceDateCalculator.millisToLocalDate(nowMillis)
        )
        return when {
            paidMinor >= expectedMinor -> InstallmentScheduleStatus.PAID
            dueDateMillis < todayStart -> InstallmentScheduleStatus.OVERDUE
            paidMinor > 0L -> InstallmentScheduleStatus.PARTIALLY_PAID
            else -> InstallmentScheduleStatus.UPCOMING
        }
    }

    private suspend fun recomputeInstallmentPlanStatus(planId: String, nowMillis: Long) {
        val plan = obligationDao.getInstallmentPlanById(planId) ?: return
        val schedules = obligationDao.getSchedulesForPlan(planId)
        val allPaid = schedules.isNotEmpty() && schedules.all { it.paidAmountMinor >= it.expectedAmountMinor }
        val newStatus = if (allPaid) InstallmentPlanStatus.COMPLETED else InstallmentPlanStatus.ACTIVE
        obligationDao.upsertInstallmentPlan(plan.copy(status = newStatus, updatedAtMillis = nowMillis))
    }

    private suspend fun logAudit(
        entityType: String,
        entityId: String,
        action: String,
        summary: String,
        nowMillis: Long,
    ) {
        coreDao.insertAuditEvent(
            AuditEventEntity(
                id = UUID.randomUUID().toString(),
                entityType = entityType,
                entityId = entityId,
                action = action,
                summary = summary,
                createdAtMillis = nowMillis,
            )
        )
    }

    private fun checkNotFutureCompletedDate(
        occurredAtMillis: Long,
        label: String = "Transaction date",
    ): String? {
        val today = RecurrenceDateCalculator.millisToLocalDate(clockMillis())
        val picked = RecurrenceDateCalculator.millisToLocalDate(occurredAtMillis)
        return if (picked.isAfter(today)) {
            "$label ($picked) cannot be in the future for a completed transaction. Record upcoming obligations under Recurring Bills or Installments instead."
        } else {
            null
        }
    }

    private suspend fun checkPredatingOpeningBalance(
        account: AccountEntity,
        occurredAtMillis: Long,
        allowPredatingOpening: Boolean,
    ): String? {
        if (allowPredatingOpening) return null
        val openingHeader = ledgerDao.getPostedOpeningBalanceHeaderForAccount(account.id) ?: return null
        val txLocalDate = RecurrenceDateCalculator.millisToLocalDate(occurredAtMillis)
        val openLocalDate = RecurrenceDateCalculator.millisToLocalDate(openingHeader.occurredAtMillis)
        return if (txLocalDate.isBefore(openLocalDate)) {
            "This date ($txLocalDate) is earlier than ${account.nickname}'s opening balance date ($openLocalDate). Adjust the account's opening balance date first or enable historical override."
        } else {
            null
        }
    }

    private suspend fun checkChronologicalLiquidBalance(
        account: AccountEntity,
        additionalDebits: List<Pair<Long, Long>>,
    ): String? {
        if (!account.accountType.isLiquidAsset || additionalDebits.isEmpty()) return null
        val existingTxs = ledgerDao.getPostedTransactionsForAccountChronological(account.id)
        val existingDailyDelta = mutableMapOf<LocalDate, Long>()
        existingTxs.forEach { tx ->
            val delta = tx.postings.filter { it.accountId == account.id }.sumOf { it.amountMinor }
            if (delta != 0L) {
                val day = RecurrenceDateCalculator.millisToLocalDate(tx.header.occurredAtMillis)
                existingDailyDelta[day] = (existingDailyDelta[day] ?: 0L) + delta
            }
        }
        val addedDailyDelta = mutableMapOf<LocalDate, Long>()
        additionalDebits.forEach { (ts, debitMinor) ->
            if (debitMinor > 0L) {
                val day = RecurrenceDateCalculator.millisToLocalDate(ts)
                addedDailyDelta[day] = (addedDailyDelta[day] ?: 0L) - debitMinor
            }
        }
        val earliestAffectedDate = addedDailyDelta.keys.minOrNull() ?: return null
        val allDays = (existingDailyDelta.keys + addedDailyDelta.keys).sorted()

        var runningExisting = 0L
        var runningWithNew = 0L
        for (day in allDays) {
            val existingDelta = existingDailyDelta[day] ?: 0L
            val newDelta = addedDailyDelta[day] ?: 0L
            runningExisting += existingDelta
            runningWithNew += existingDelta + newDelta
            // Only flag negative balances on or after the earliest newly added debit date,
            // and only when the new debit(s) actually push/worsen the end-of-day balance below zero.
            if (!day.isBefore(earliestAffectedDate) && runningWithNew < 0L && runningWithNew < runningExisting) {
                return "Historical balance on $day for ${account.nickname} would drop below zero (${Money.format(runningWithNew, account.currency)}). Record earlier opening balance/income first or allow negative balance."
            }
        }
        return null
    }

    private suspend fun validateBackdatedAccountMovement(
        account: AccountEntity,
        occurredAtMillis: Long,
        debitMinor: Long,
        allowNegativeBalance: Boolean,
        allowPredatingOpening: Boolean,
    ): String? {
        checkPredatingOpeningBalance(account, occurredAtMillis, allowPredatingOpening)?.let { return it }
        if (debitMinor > 0L && account.accountType.isLiquidAsset && !allowNegativeBalance) {
            val currentBalance = ledgerDao.getAccountBalanceMinor(account.id)
            if (currentBalance < debitMinor) {
                return "Insufficient balance in ${account.nickname} (available: ${Money.format(currentBalance, account.currency)})"
            }
            checkChronologicalLiquidBalance(
                account = account,
                additionalDebits = listOf(occurredAtMillis to debitMinor),
            )?.let { return it }
        }
        return null
    }

    private class InsufficientFundsRollbackException(message: String) : RuntimeException(message)

    /**
     * Wraps editTransaction so domain rollback errors surface cleanly as LedgerResult.ValidationError.
     */
    suspend fun editTransactionSafe(request: EditTransactionRequest): LedgerResult<String> {
        return try {
            editTransaction(request)
        } catch (e: InsufficientFundsRollbackException) {
            LedgerResult.ValidationError(e.message ?: "Unable to edit transaction")
        }
    }
}
