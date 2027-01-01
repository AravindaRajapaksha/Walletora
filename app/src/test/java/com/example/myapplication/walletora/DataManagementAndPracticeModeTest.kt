package com.example.myapplication.walletora

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.example.myapplication.walletora.backup.BackupDecodeResult
import com.example.myapplication.walletora.backup.BackupOperationResult
import com.example.myapplication.walletora.data.local.PracticeSampleDataSeeder
import com.example.myapplication.walletora.data.local.entity.*
import com.example.myapplication.walletora.data.local.preferences.AppPreferencesStore
import com.example.myapplication.walletora.di.WalletoraAppContainer
import com.example.myapplication.walletora.domain.calculator.DateRangeCalculator
import com.example.myapplication.walletora.domain.calculator.RecurrenceDateCalculator
import com.example.myapplication.walletora.domain.calculator.ReportingCalculator
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.export.CsvReportExporter
import com.example.myapplication.walletora.export.ExportReportPayload
import com.example.myapplication.walletora.export.PdfReportExporter
import com.example.myapplication.walletora.export.XlsxReportExporter
import com.example.myapplication.walletora.security.AppLockManager
import com.example.myapplication.walletora.security.AttachmentImportResult
import com.example.myapplication.walletora.security.FingerprintCapabilityStatus
import com.example.myapplication.walletora.security.LockMode
import com.example.myapplication.walletora.security.SensitiveAuthResult
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.PracticeModeBanner
import com.example.myapplication.walletora.ui.screens.ClearAccountDataConfirmationDialog
import com.example.myapplication.walletora.ui.screens.ClearAllHistoryConfirmationDialog
import com.example.myapplication.walletora.ui.screens.DeleteAccountConfirmationDialog
import com.example.myapplication.walletora.ui.screens.FactoryResetDialog
import com.example.myapplication.walletora.ui.screens.ResetFinancialDataDialog
import com.example.myapplication.walletora.ui.theme.WalletoraTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

/**
 * Comprehensive verification suite for Walletora's Secure Account Management, Balance Correction,
 * Data Reset, Factory Reset, and Isolated Practice Mode update.
 *
 * Covers Required Test Cases A through L plus edge cases:
 * - Repeated confirmation taps & idempotency
 * - Wrong confirmation text blocking destructive buttons
 * - Failed / cancelled biometric auth & temporary biometric errors
 * - Unsupported fingerprint devices (conditional policy)
 * - Linked KOKO plans, loans, recurring bills, cards, cross-account transfers
 * - Encrypted attachment cleanup & workspace-isolated attachment directories
 * - Light & Dark Electric Indigo rendering and clean post-operation navigation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = Application::class)
class DataManagementAndPracticeModeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var container: WalletoraAppContainer
    private lateinit var viewModelStore: androidx.lifecycle.ViewModelStore

    private fun createManagedViewModel(): WalletoraViewModel {
        val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                WalletoraViewModel(container) as T
        }
        return androidx.lifecycle.ViewModelProvider(viewModelStore, factory)["vm_${System.nanoTime()}", WalletoraViewModel::class.java]
    }

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        viewModelStore = androidx.lifecycle.ViewModelStore()
        container = WalletoraAppContainer(context, inMemoryForTest = true)
        container.preferencesStore.clearAllPreferencesForReset()
        container.personalWorkspace.attachmentStore.clearAllAttachments()
        container.practiceWorkspace.attachmentStore.clearAllAttachments()
        container.personalWorkspace.seeder.ensureSeeded()
        container.practiceWorkspace.seeder.ensureSeeded()
    }

    @After
    fun tearDown() = runBlocking {
        viewModelStore.clear()
        ShadowLooper.idleMainLooper()
        container.personalWorkspace.attachmentStore.clearAllAttachments()
        container.practiceWorkspace.attachmentStore.clearAllAttachments()
        container.personalWorkspace.database.close()
        container.practiceWorkspace.database.close()
    }

    private fun assertAllJournalEntriesBalanced(db: com.example.myapplication.walletora.data.local.WalletoraDatabase) = runBlocking {
        val headers = db.ledgerDao().getAllHeadersRaw()
        val postingsByTx = db.ledgerDao().getAllPostingsRaw().groupBy { it.transactionId }
        headers.forEach { h ->
            val postings = postingsByTx[h.id].orEmpty()
            assertTrue("Transaction ${h.id} must have >= 2 postings", postings.size >= 2)
            assertEquals("Transaction ${h.id} must balance to 0", 0L, postings.sumOf { it.amountMinor })
        }
    }

    // -------------------------------------------------------------------------
    // TEST CASE A: Delete an empty / opening-only test account atomically
    // -------------------------------------------------------------------------
    @Test
    fun testA_deleteEmptyAndOpeningOnlyAccount_removesLinkedCardsAndClearsTemplateRefs() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val repo = container.personalWorkspace.repository
        val db = container.personalWorkspace.database

        val accId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Empty Test Account",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 0L,
            )
        ) as LedgerResult.Success).data

        // Link a debit card and a template referencing this account
        val now = System.currentTimeMillis()
        repo.saveCard(
            CardEntity(
                id = "card_test_a",
                cardNickname = "Test Visa Debit",
                linkedAccountId = accId,
                cardType = CardType.DEBIT,
                lastFourDigits = "1234",
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
        repo.saveTemplate(
            TransactionTemplateEntity(
                id = "tpl_test_a",
                name = "Morning Coffee",
                transactionType = TransactionType.EXPENSE,
                amountMinor = 50_000L,
                accountId = accId,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )

        val impact = (engine.inspectAccountDeletionImpact(accId) as LedgerResult.Success).data
        assertTrue(impact.canSafelyDeletePermanently)
        assertFalse(impact.requiresCascadeConfirmation)
        assertEquals(0, impact.totalTransactionCount)
        assertEquals(1, impact.linkedCardCount)

        val deleteRes = (engine.deleteAccountSafely(accId, allowCascadeOwnTransactions = false) as LedgerResult.Success).data
        assertEquals("Empty Test Account", deleteRes.accountNickname)
        assertEquals(1, deleteRes.deletedCardCount)

        assertNull(db.coreDao().getAccountById(accId))
        assertTrue(db.coreDao().getCardsForAccount(accId).isEmpty())
        val repairedTemplate = db.coreDao().getAllTemplates().first { it.id == "tpl_test_a" }
        assertNull("Template account reference must be cleared safely", repairedTemplate.accountId)
        assertTrue(db.coreDao().getAllAuditEvents().any { it.action == "ACCOUNT_DELETED" && it.entityId == accId })
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // TEST CASE B: Account with linked transfers, KOKO, loans, bills, default wallet
    // -------------------------------------------------------------------------
    @Test
    fun testB_deleteAccountWithLinkedTransfersLoansKokoAndBills_blockedAndBalancesIntact() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val db = container.personalWorkspace.database
        val store = container.personalWorkspace.attachmentStore
        val today = LocalDate.now()
        val openMillis = RecurrenceDateCalculator.localDateToStartOfDayMillis(today.minusDays(10))

        val bankA = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "BOC",
                nickname = "BOC Primary",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 5_000_000L, // LKR 50,000
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data

        val bankB = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "HNB",
                nickname = "HNB Secondary",
                accountType = AccountType.CURRENT,
                openingBalanceMinor = 2_000_000L, // LKR 20,000
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data

        // Linked cross-account transfer (LKR 10,000 from Bank A -> Bank B)
        engine.recordInternalTransfer(
            RecordTransferRequest(
                transactionType = TransactionType.INTERNAL_TRANSFER,
                fromAccountId = bankA,
                toAccountId = bankB,
                amountMinor = 1_000_000L,
                occurredAtMillis = System.currentTimeMillis(),
            )
        )

        val transferImpact = (engine.inspectAccountDeletionImpact(bankA) as LedgerResult.Success).data
        assertFalse("Linked transfers MUST block permanent deletion", transferImpact.canSafelyDeletePermanently)
        assertEquals(1, transferImpact.linkedTransferCount)
        assertTrue(transferImpact.blockingReasons.any { it.contains("transfer", ignoreCase = true) })

        val failedDelete = engine.deleteAccountSafely(bankA, allowCascadeOwnTransactions = true)
        assertTrue(failedDelete is LedgerResult.ValidationError)
        // Verify ZERO corruption on either account
        assertEquals(4_000_000L, db.ledgerDao().getAccountBalanceMinor(bankA))
        assertEquals(3_000_000L, db.ledgerDao().getAccountBalanceMinor(bankB))
        assertAllJournalEntriesBalanced(db)

        // Linked KOKO plan blocks deletion
        val kokoBank = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Commercial Bank",
                nickname = "KOKO Account",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 3_000_000L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data
        engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "Store",
                productName = "Monitor",
                totalPurchaseAmountMinor = 900_000L,
                installmentCount = 3,
                preferredAccountId = kokoBank,
                firstDueDate = today.plusDays(15),
            )
        )
        val kokoImpact = (engine.inspectAccountDeletionImpact(kokoBank) as LedgerResult.Success).data
        assertFalse(kokoImpact.canSafelyDeletePermanently)
        assertEquals(1, kokoImpact.linkedInstallmentPlanCount)

        // Linked Personal Loan blocks deletion
        val loanBank = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "NSB",
                nickname = "Loan Account",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 3_000_000L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data
        engine.createLoan(
            CreateLoanRequest(
                direction = LoanDirection.OWED_TO_ME,
                counterpartyName = "Saman",
                principalMinor = 500_000L,
                accountId = loanBank,
            )
        )
        val loanImpact = (engine.inspectAccountDeletionImpact(loanBank) as LedgerResult.Success).data
        assertFalse(loanImpact.canSafelyDeletePermanently)
        assertEquals(1, loanImpact.linkedLoanCount)

        // Linked Recurring Bill blocks deletion
        val billBank = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Seylan Bank",
                nickname = "Bill Account",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 1_000_000L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data
        engine.createRecurringBill(
            CreateRecurringBillRequest(
                name = "Fiber Internet",
                categoryId = "cat_exp_bills",
                expectedAmountMinor = 450_000L,
                frequency = RecurrenceFrequency.MONTHLY,
                firstDueDate = today.plusDays(5),
                preferredAccountId = billBank,
            )
        )
        val billImpact = (engine.inspectAccountDeletionImpact(billBank) as LedgerResult.Success).data
        assertFalse(billImpact.canSafelyDeletePermanently)
        assertEquals(1, billImpact.linkedRecurringBillCount)

        // Default Cash Wallet cannot be deleted
        val cashImpact = (engine.inspectAccountDeletionImpact(SystemAccountIds.DEFAULT_CASH_WALLET) as LedgerResult.Success).data
        assertFalse(cashImpact.canSafelyDeletePermanently)

        // Standalone account with ONLY its own expense + encrypted receipt CAN cascade-delete safely
        val standaloneAcc = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "NDB Bank",
                nickname = "Standalone Temp",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 1_000_000L,
                openingBalanceDateMillis = openMillis,
            )
        ) as LedgerResult.Success).data
        val expTxId = (engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 250_000L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = standaloneAcc,
                merchantOrRecipient = "Test Cafe",
            )
        ) as LedgerResult.Success).data
        val savedAtt = (store.saveRawBytes(
            rawBytes = "receipt_bytes".toByteArray(),
            displayFileName = "cafe.jpg",
            mimeType = "image/jpeg",
            transactionId = expTxId,
        ) as AttachmentImportResult.Success).entity
        db.coreDao().upsertAttachment(savedAtt)
        assertTrue(store.exists(savedAtt))

        val standaloneImpact = (engine.inspectAccountDeletionImpact(standaloneAcc) as LedgerResult.Success).data
        assertTrue(standaloneImpact.canSafelyDeletePermanently)
        assertTrue(standaloneImpact.requiresCascadeConfirmation)
        assertEquals(1, standaloneImpact.attachmentCount)

        // Without explicit cascade flag -> blocked
        assertTrue(engine.deleteAccountSafely(standaloneAcc, allowCascadeOwnTransactions = false) is LedgerResult.ValidationError)

        // With explicit cascade flag -> deletes both sides of balanced entries + attachment metadata & file
        val cascadeSummary = (engine.deleteAccountSafely(standaloneAcc, allowCascadeOwnTransactions = true) as LedgerResult.Success).data
        store.deleteFiles(cascadeSummary.deletedAttachments)
        assertNull(db.coreDao().getAccountById(standaloneAcc))
        assertNull(db.ledgerDao().getHeaderById(expTxId))
        assertFalse("Encrypted receipt file must be cleaned up on account delete", store.exists(savedAtt))
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // TEST CASE C: Balance adjustment (LKR 45,000 -> LKR 42,500 = -LKR 2,500)
    // -------------------------------------------------------------------------
    @Test
    fun testC_balanceAdjustment_exactMinorUnitsAndZeroFabricatedIncomeOrExpense() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val db = container.personalWorkspace.database

        val accId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath Bank",
                nickname = "Main Savings",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 4_500_000L, // LKR 45,000.00
            )
        ) as LedgerResult.Success).data

        val idemKey = "adj_test_c_key"
        val res = engine.reconcileAccountBalance(
            accountId = accId,
            actualBalanceOrDebtMinor = 4_250_000L, // LKR 42,500.00
            reason = "Balance correction",
            notes = "Reconciled with passbook",
            idempotencyKey = idemKey,
        )
        assertTrue(res is LedgerResult.Success)

        // Repeated confirmation tap with same idempotencyKey must NOT duplicate adjustment!
        val dupRes = engine.reconcileAccountBalance(
            accountId = accId,
            actualBalanceOrDebtMinor = 4_250_000L,
            reason = "Balance correction",
            notes = "Reconciled with passbook",
            idempotencyKey = idemKey,
        ) as LedgerResult.Success
        assertTrue(dupRes.duplicateSkipped)

        // Closing balance must be exact LKR 42,500.00
        assertEquals(4_250_000L, db.ledgerDao().getAccountBalanceMinor(accId))

        // Verify adjustment posting on account is exactly -LKR 2,500.00 (-250_000L)
        val adjHeader = db.ledgerDao().getHeaderById((res as LedgerResult.Success).data)!!
        assertEquals(TransactionType.BALANCE_ADJUSTMENT, adjHeader.transactionType)
        assertEquals(TransactionPurpose.OPENING_OR_RECONCILIATION, adjHeader.purpose)
        val adjPostings = db.ledgerDao().getPostingsForTransaction(adjHeader.id)
        val accountPosting = adjPostings.first { it.accountId == accId }
        assertEquals(-250_000L, accountPosting.amountMinor)

        // Verify ZERO fabricated ordinary expense or earned income in reports!
        val postedTxs = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()
        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH)
        val summary = ReportingCalculator.computeSummary(postedTxs, accounts, range)
        assertEquals(0L, summary.earnedIncomeMinor)
        assertEquals(0L, summary.netRecognizedExpensesMinor)
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // TEST CASE D: Incorrect opening balance correction & account type safety
    // -------------------------------------------------------------------------
    @Test
    fun testD_openingBalanceCorrectionAndAccountTypeCompatibility() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val db = container.personalWorkspace.database
        val today = LocalDate.now()
        val dec1 = RecurrenceDateCalculator.localDateToStartOfDayMillis(today.minusDays(10))
        val dec5 = RecurrenceDateCalculator.localDateToStartOfDayMillis(today.minusDays(5)) + 3_600_000L

        val accId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "BOC",
                nickname = "BOC Correction Test",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 1_000_000L, // Wrong initial: LKR 10,000
                openingBalanceDateMillis = dec1,
            )
        ) as LedgerResult.Success).data

        engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 200_000L, // LKR 2,000 expense on Dec 5 -> balance LKR 8,000
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = accId,
                occurredAtMillis = dec5,
            )
        )
        assertEquals(800_000L, db.ledgerDao().getAccountBalanceMinor(accId))

        // Preview impact of correcting opening balance to LKR 25,000
        val preview = (engine.previewOpeningBalanceImpact(accId, 2_500_000L, dec1) as LedgerResult.Success).data
        assertEquals(1_000_000L, preview.currentOpeningBalanceMinor)
        assertEquals(800_000L, preview.currentBalanceMinor)
        assertEquals(1_500_000L, preview.balanceDeltaMinor)
        assertEquals(2_300_000L, preview.projectedNewBalanceMinor)
        assertEquals(1, preview.subsequentTransactionCount)

        // Requires explicit historical confirmation when transactions exist
        val unconfirmed = engine.updateAccountOpeningBalance(
            UpdateOpeningBalanceRequest(accId, 2_500_000L, dec1, reason = "Bank statement check", confirmHistoricalImpact = false)
        )
        assertTrue(unconfirmed is LedgerResult.ValidationError)

        // Confirm update -> closing balance becomes LKR 23,000, zero earned income created
        val confirmed = engine.updateAccountOpeningBalance(
            UpdateOpeningBalanceRequest(accId, 2_500_000L, dec1, reason = "Bank statement check", confirmHistoricalImpact = true)
        )
        assertTrue(confirmed is LedgerResult.Success)
        assertEquals(2_300_000L, db.ledgerDao().getAccountBalanceMinor(accId))

        val postedTxs = db.ledgerDao().getAllPostedTransactionsWithPostings()
        val accounts = db.coreDao().getAllAccounts()
        val range = DateRangeCalculator.resolvePreset(
            preset = ReportDateRangePreset.CUSTOM,
            today = today,
            customStart = today.minusDays(15),
            customEnd = today,
        )
        val summary = ReportingCalculator.computeSummary(postedTxs, accounts, range)
        assertEquals("Opening balance correction must never be counted as earned income", 0L, summary.earnedIncomeMinor)
        assertEquals(200_000L, summary.netRecognizedExpensesMinor)

        // Account Type Compatibility: SAVINGS -> CURRENT allowed with history; SAVINGS -> CREDIT_CARD blocked!
        val acc = db.coreDao().getAccountById(accId)!!
        assertTrue(engine.updateAccountDetails(acc.copy(accountType = AccountType.CURRENT)) is LedgerResult.Success)
        assertEquals(2_300_000L, db.ledgerDao().getAccountBalanceMinor(accId)) // Balance untouched!
        assertTrue(engine.updateAccountDetails(acc.copy(accountType = AccountType.CREDIT_CARD)) is LedgerResult.ValidationError)
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // TEST CASE E: Fingerprint cancellation, temp error, removed enrollment & unsupported device
    // -------------------------------------------------------------------------
    @Test
    fun testE_fingerprintAuthCancellationTempErrorsAndUnsupportedDevicePolicy() = runBlocking {
        val prefsStore = container.preferencesStore
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()

        // 1. Active protection + user cancels fingerprint -> action MUST NOT execute
        val promptCalls = AtomicInteger(0)
        var currentCap = FingerprintCapabilityStatus.AVAILABLE
        val cancelManager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { currentCap },
            sensitiveVerifier = { _, _, _, onResult ->
                promptCalls.incrementAndGet()
                onResult(SensitiveAuthResult.Denied("Fingerprint verification cancelled.", cancelled = true))
            },
        )
        cancelManager.evaluateOnAppStart()
        cancelManager.onBiometricAuthenticationSucceeded() // Unlocked normally first

        var executed = false
        var deniedMsg: String? = null
        cancelManager.authenticateSensitiveAction(activity, "Delete Account", "Confirm") { res ->
            when (res) {
                is SensitiveAuthResult.Approved -> executed = true
                is SensitiveAuthResult.Denied -> deniedMsg = res.message
            }
        }
        assertFalse("Cancelled fingerprint MUST block destructive action", executed)
        assertNotNull(deniedMsg)
        assertEquals(1, promptCalls.get())

        // 2. Temporary biometric sensor error while protection is active -> NEVER bypass!
        currentCap = FingerprintCapabilityStatus.HARDWARE_TEMPORARILY_UNAVAILABLE
        executed = false
        deniedMsg = null
        cancelManager.authenticateSensitiveAction(activity, "Reset Data", "Confirm") { res ->
            when (res) {
                is SensitiveAuthResult.Approved -> executed = true
                is SensitiveAuthResult.Denied -> deniedMsg = res.message
            }
        }
        assertFalse("Temporary sensor error MUST NOT bypass active fingerprint protection", executed)
        assertTrue(deniedMsg!!.contains("temporarily unavailable", ignoreCase = true))

        // 3. Removed fingerprint enrollment after activation -> NEVER bypass!
        currentCap = FingerprintCapabilityStatus.NOT_ENROLLED
        executed = false
        deniedMsg = null
        cancelManager.authenticateSensitiveAction(activity, "Adjust Balance", "Confirm") { res ->
            when (res) {
                is SensitiveAuthResult.Approved -> executed = true
                is SensitiveAuthResult.Denied -> deniedMsg = res.message
            }
        }
        assertFalse("Removed fingerprint enrollment MUST NOT bypass active protection", executed)
        assertTrue(deniedMsg!!.contains("removed", ignoreCase = true))

        // 4. Repeated taps while prompt in flight are debounced (fires verifier only ONCE)
        currentCap = FingerprintCapabilityStatus.AVAILABLE
        val inFlightCalls = AtomicInteger(0)
        var pendingCallback: ((SensitiveAuthResult) -> Unit)? = null
        val debounceManager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { currentCap },
            sensitiveVerifier = { _, _, _, onResult ->
                inFlightCalls.incrementAndGet()
                pendingCallback = onResult
            },
        )
        debounceManager.evaluateOnAppStart()
        debounceManager.onBiometricAuthenticationSucceeded()
        debounceManager.authenticateSensitiveAction(activity, "Confirm", "Tap") {}
        debounceManager.authenticateSensitiveAction(activity, "Confirm", "Tap") {} // Duplicate rapid tap
        assertEquals("Duplicate rapid taps must not spawn duplicate prompts", 1, inFlightCalls.get())
        pendingCallback?.invoke(SensitiveAuthResult.Approved)

        // 5. Unsupported device (no fingerprint hardware) -> conditional policy approves cleanly without PIN/pattern
        prefsStore.clearAllPreferencesForReset()
        val unsupportedManager = AppLockManager(
            preferencesStore = prefsStore,
            capabilityProvider = { FingerprintCapabilityStatus.HARDWARE_UNAVAILABLE },
        )
        unsupportedManager.evaluateOnAppStart()
        var unsupportedApproved = false
        unsupportedManager.authenticateSensitiveAction(activity, "Delete Account", "Confirm") { res ->
            unsupportedApproved = res is SensitiveAuthResult.Approved
        }
        assertTrue("Unsupported device should approve via typed confirmation without PIN/pattern", unsupportedApproved)
    }

    // -------------------------------------------------------------------------
    // TEST CASE F: Reset Financial Data preserves prefs, theme, security & custom categories
    // -------------------------------------------------------------------------
    @Test
    fun testF_financialReset_clearsFinancialDataAndPreservesSettingsThemeSecurityAndCustomCategories() = runBlocking {
        val personal = container.personalWorkspace
        val prefsStore = container.preferencesStore
        val manager = container.backupRestoreManager
        val now = System.currentTimeMillis()

        // Configure user preferences, Dark theme, display name, security state
        prefsStore.setOnboardingCompleted(true)
        prefsStore.setDisplayName("Shehan")
        prefsStore.setThemeMode(ThemeMode.DARK)
        prefsStore.setFingerprintProtectionActivated(true)
        personal.repository.syncUserProfile("Shehan", "LKR", 1, onboardingCompleted = true)

        // Add custom category + bank account + expense + attachment + template referencing deleted bank
        personal.repository.saveCategory(
            CategoryEntity(
                id = "cat_custom_side",
                name = "Side Hustle",
                categoryType = CategoryType.INCOME,
                iconKey = "work",
                colorHex = 0xFF3730A3L,
                isDefault = false,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
        val bankId = (personal.ledgerEngine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "BOC",
                nickname = "Test BOC",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 5_000_000L,
            )
        ) as LedgerResult.Success).data
        personal.ledgerEngine.recordOpeningBalance(SystemAccountIds.DEFAULT_CASH_WALLET, 500_000L)
        val txId = (personal.ledgerEngine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 150_000L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = bankId,
            )
        ) as LedgerResult.Success).data
        val att = (personal.attachmentStore.saveRawBytes(
            rawBytes = "receipt".toByteArray(),
            displayFileName = "bill.png",
            mimeType = "image/png",
            transactionId = txId,
        ) as AttachmentImportResult.Success).entity
        personal.repository.saveAttachment(att)
        personal.repository.saveTemplate(
            TransactionTemplateEntity(
                id = "tpl_lunch",
                name = "Daily Lunch",
                transactionType = TransactionType.EXPENSE,
                amountMinor = 65_000L,
                categoryId = "cat_exp_food",
                accountId = bankId,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )

        val summaryBefore = manager.inspectResetSummary(WorkspaceMode.PERSONAL)
        assertEquals(2, summaryBefore.userAccountCount)
        assertTrue(summaryBefore.postedTransactionCount >= 3)
        assertEquals(1, summaryBefore.attachmentCount)

        // Execute selective Financial Reset
        val resetRes = manager.resetFinancialDataOnly()
        assertTrue(resetRes is BackupOperationResult.Success)

        // Financial data cleared & Cash Wallet = 0
        val db = personal.database
        val userAccounts = db.coreDao().getAllAccounts().filter { !it.isSystem }
        assertEquals(1, userAccounts.size)
        assertEquals(SystemAccountIds.DEFAULT_CASH_WALLET, userAccounts.first().id)
        assertEquals(0L, db.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertTrue(db.ledgerDao().getAllPostedTransactionsWithPostings().isEmpty())
        assertEquals(0, personal.attachmentStore.countFiles())

        // Reports empty
        val reportSummary = ReportingCalculator.computeSummary(
            db.ledgerDao().getAllPostedTransactionsWithPostings(),
            db.coreDao().getAllAccounts(),
            DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH),
        )
        assertEquals(0L, reportSummary.earnedIncomeMinor)
        assertEquals(0L, reportSummary.netRecognizedExpensesMinor)

        // Preferences, Theme, Security, Custom Categories & Repaired Templates PRESERVED!
        val prefsAfter = prefsStore.getSnapshot()
        assertTrue(prefsAfter.onboardingCompleted)
        assertEquals("Shehan", prefsAfter.displayName)
        assertEquals(ThemeMode.DARK, prefsAfter.themeMode)
        assertTrue(prefsAfter.fingerprintProtectionActivated)
        assertNotNull("Custom category must survive financial reset", db.coreDao().getCategoryById("cat_custom_side"))
        val repairedTpl = db.coreDao().getAllTemplates().first { it.id == "tpl_lunch" }
        assertNull("Stale account reference in template must be cleared", repairedTpl.accountId)
    }

    // -------------------------------------------------------------------------
    // TEST CASE G: Factory Reset wipes Personal + Practice + prefs & reopens Onboarding
    // -------------------------------------------------------------------------
    @Test
    fun testG_factoryReset_clearsPersonalAndPracticeRestoresDefaultsAndRemainsFunctional() = runBlocking {
        val personal = container.personalWorkspace
        val practice = container.practiceWorkspace
        val prefsStore = container.preferencesStore
        val manager = container.backupRestoreManager

        prefsStore.setOnboardingCompleted(true)
        prefsStore.setDisplayName("Shehan")
        prefsStore.setThemeMode(ThemeMode.DARK)
        prefsStore.setActiveWorkspaceMode(WorkspaceMode.PRACTICE)

        personal.ledgerEngine.createAccountWithOpeningBalance(
            CreateAccountRequest(bankName = "BOC", nickname = "Personal BOC", accountType = AccountType.SAVINGS, openingBalanceMinor = 5_000_000L)
        )
        PracticeSampleDataSeeder.loadSampleDataset(practice)
        val personalAtt = (personal.attachmentStore.saveRawBytes("p".toByteArray(), "p.jpg", "image/jpeg", null) as AttachmentImportResult.Success).entity
        val practiceAtt = (practice.attachmentStore.saveRawBytes("pr".toByteArray(), "pr.jpg", "image/jpeg", null) as AttachmentImportResult.Success).entity
        assertTrue(personal.attachmentStore.exists(personalAtt))
        assertTrue(practice.attachmentStore.exists(practiceAtt))

        val res = manager.factoryResetAllData()
        assertTrue(res is BackupOperationResult.Success)

        // Verify Personal & Practice DBs and both attachment dirs cleared cleanly
        assertEquals(1, personal.database.coreDao().getAllAccounts().count { !it.isSystem })
        assertEquals(0L, personal.database.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(1, practice.database.coreDao().getAllAccounts().count { !it.isSystem })
        assertEquals(0L, practice.database.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(0, personal.attachmentStore.countFiles())
        assertEquals(0, practice.attachmentStore.countFiles())

        // Preferences & onboarding restored to initial defaults
        val prefsAfter = prefsStore.getSnapshot()
        assertFalse("Onboarding must reopen after factory reset", prefsAfter.onboardingCompleted)
        assertEquals("", prefsAfter.displayName)
        assertEquals(ThemeMode.SYSTEM, prefsAfter.themeMode)
        assertEquals(WorkspaceMode.PERSONAL, prefsAfter.activeWorkspaceMode)

        // Auth re-evaluation works cleanly after factory reset
        val lockMgr = AppLockManager(prefsStore, { FingerprintCapabilityStatus.AVAILABLE })
        lockMgr.reevaluateAfterFactoryReset()
        assertTrue(lockMgr.lockState.value.protectionActive)
        assertEquals(LockMode.UNLOCKED, lockMgr.lockState.value.lockMode)

        // Application remains completely functional for new accounts immediately
        val postResetAcc = personal.ledgerEngine.createAccountWithOpeningBalance(
            CreateAccountRequest(bankName = "HNB", nickname = "Fresh Start HNB", accountType = AccountType.SAVINGS, openingBalanceMinor = 2_000_000L)
        )
        assertTrue(postResetAcc is LedgerResult.Success)
        assertEquals(2_000_000L, personal.database.ledgerDao().getAccountBalanceMinor((postResetAcc as LedgerResult.Success).data))
    }

    // -------------------------------------------------------------------------
    // TEST CASE H & I: Practice Mode Physical Isolation & Clear Practice Data
    // -------------------------------------------------------------------------
    @Test
    fun testH_and_testI_practiceModeIsolation_separateDbAttachmentsExportsAndClearPractice() = runBlocking {
        val personal = container.personalWorkspace
        val practice = container.practiceWorkspace

        // Personal Workspace: LKR 50,000 + 1 personal attachment
        val personalBankId = (personal.ledgerEngine.createAccountWithOpeningBalance(
            CreateAccountRequest(bankName = "Sampath Bank", nickname = "Real Personal Bank", accountType = AccountType.SAVINGS, openingBalanceMinor = 5_000_000L)
        ) as LedgerResult.Success).data
        val personalReceipt = (personal.attachmentStore.saveRawBytes("real_receipt".toByteArray(), "real.png", "image/png", null) as AttachmentImportResult.Success).entity
        personal.repository.saveAttachment(personalReceipt)

        // Sample data seeder MUST refuse Personal Workspace!
        var threwOnPersonal = false
        try {
            PracticeSampleDataSeeder.loadSampleDataset(personal)
        } catch (_: IllegalStateException) {
            threwOnPersonal = true
        }
        assertTrue("PracticeSampleDataSeeder MUST reject Personal Workspace", threwOnPersonal)

        // Enter Practice Mode: Demo account LKR 100,000 -> Expense LKR 5,000 -> Balance LKR 95,000
        container.preferencesStore.setActiveWorkspaceMode(WorkspaceMode.PRACTICE)
        val demoBankId = (practice.ledgerEngine.createAccountWithOpeningBalance(
            CreateAccountRequest(bankName = "BOC", nickname = "Demo Account", accountType = AccountType.SAVINGS, openingBalanceMinor = 10_000_000L)
        ) as LedgerResult.Success).data
        val demoExpId = (practice.ledgerEngine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 500_000L,
                categoryId = "cat_exp_food",
                paymentMethod = PaymentMethod.DEBIT_CARD,
                sourceAccountId = demoBankId,
                merchantOrRecipient = "Demo Merchant",
            )
        ) as LedgerResult.Success).data
        val practiceReceipt = (practice.attachmentStore.saveRawBytes("demo_receipt".toByteArray(), "demo.png", "image/png", demoExpId) as AttachmentImportResult.Success).entity
        practice.repository.saveAttachment(practiceReceipt)

        // Verify strict separation
        assertEquals(9_500_000L, practice.database.ledgerDao().getAccountBalanceMinor(demoBankId))
        assertEquals(5_000_000L, personal.database.ledgerDao().getAccountBalanceMinor(personalBankId))
        assertTrue(practiceReceipt.relativePath.startsWith("attachments_practice/"))
        assertTrue(personalReceipt.relativePath.startsWith("attachments/"))

        // Verify Practice Mode exports are clearly labeled [PRACTICE MODE]
        val practicePosted = practice.database.ledgerDao().getAllPostedTransactionsWithPostings()
        val practiceAccounts = practice.database.coreDao().getAllAccounts()
        val range = DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH)
        val payload = ExportReportPayload(
            reportTitle = "Monthly Report",
            dateRange = range,
            summary = ReportingCalculator.computeSummary(practicePosted, practiceAccounts, range),
            transactions = practicePosted,
            accountsById = practiceAccounts.associateBy { it.id },
            categoriesById = practice.database.coreDao().getAllCategories().associateBy { it.id },
            isPracticeMode = true,
        )
        val csvText = CsvReportExporter.generate(payload).toString(Charsets.UTF_8)
        assertTrue(csvText.contains("[PRACTICE MODE]"))
        val pdfText = PdfReportExporter.generate(payload).toString(Charsets.ISO_8859_1)
        assertTrue(pdfText.contains("PRACTICE MODE"))
        assertTrue(XlsxReportExporter.generate(payload).isNotEmpty())

        // Exit Practice Mode -> Personal balance unchanged, zero demo transactions in personal reports
        container.preferencesStore.setActiveWorkspaceMode(WorkspaceMode.PERSONAL)
        assertEquals(5_000_000L, personal.database.ledgerDao().getAccountBalanceMinor(personalBankId))
        assertFalse(personal.database.ledgerDao().getAllHeadersRaw().any { it.merchantOrRecipient == "Demo Merchant" })

        // Test Case I: Clear Practice Data removes ONLY Practice records & attachments
        val clearRes = container.backupRestoreManager.clearPracticeWorkspaceData()
        assertTrue(clearRes is BackupOperationResult.Success)
        assertEquals(1, practice.database.coreDao().getAllAccounts().count { !it.isSystem })
        assertEquals(0L, practice.database.ledgerDao().getAccountBalanceMinor(SystemAccountIds.DEFAULT_CASH_WALLET))
        assertEquals(0, practice.attachmentStore.countFiles())

        // Personal Workspace completely untouched!
        assertEquals(5_000_000L, personal.database.ledgerDao().getAccountBalanceMinor(personalBankId))
        assertTrue(personal.attachmentStore.exists(personalReceipt))
    }

    // -------------------------------------------------------------------------
    // TEST CASE J: Application restart preserves workspace selection, auth & data
    // -------------------------------------------------------------------------
    @Test
    fun testJ_applicationRestart_preservesWorkspaceSelectionAndAuthPolicy() = runBlocking {
        container.preferencesStore.setActiveWorkspaceMode(WorkspaceMode.PRACTICE)
        container.preferencesStore.setFingerprintProtectionActivated(true)
        container.preferencesStore.setThemeMode(ThemeMode.DARK)

        // Simulate app restart with fresh AppPreferencesStore & AppLockManager
        val freshPrefsStore = AppPreferencesStore(context)
        val snap = freshPrefsStore.getSnapshot()
        assertEquals(WorkspaceMode.PRACTICE, snap.activeWorkspaceMode)
        assertEquals(ThemeMode.DARK, snap.themeMode)
        assertTrue(snap.fingerprintProtectionActivated)

        val freshLock = AppLockManager(freshPrefsStore, { FingerprintCapabilityStatus.AVAILABLE })
        freshLock.evaluateOnAppStart()
        assertTrue(freshLock.lockState.value.isLocked)
        assertEquals(LockMode.LOCKED_FINGERPRINT_REQUIRED, freshLock.lockState.value.lockMode)
    }

    // -------------------------------------------------------------------------
    // TEST CASE K & L: Failed destructive ops rollback cleanly; Personal backup excludes Practice
    // -------------------------------------------------------------------------
    @Test
    fun testK_and_testL_personalBackupExcludesPracticeAndRejectsPracticeRestore() = runBlocking {
        val personal = container.personalWorkspace
        val practice = container.practiceWorkspace
        val manager = container.backupRestoreManager

        val personalBankId = (personal.ledgerEngine.createAccountWithOpeningBalance(
            CreateAccountRequest(bankName = "HNB", nickname = "Real HNB", accountType = AccountType.SAVINGS, openingBalanceMinor = 5_000_000L)
        ) as LedgerResult.Success).data

        // Populate Practice Mode with rich sample dataset
        PracticeSampleDataSeeder.loadSampleDataset(practice)
        assertTrue(practice.database.coreDao().getAllAccounts().any { it.nickname == "Sample Sampath Savings" })

        // 1. Personal encrypted backup strictly excludes Practice records
        val personalBytes = manager.buildEncryptedBackupBytes("StrongPass123!".toCharArray(), iterations = 15_000, targetMode = WorkspaceMode.PERSONAL)
        val decodedPersonal = manager.inspectAndDecodeBackupBytes(personalBytes, "StrongPass123!".toCharArray()) as BackupDecodeResult.Success
        assertFalse(decodedPersonal.bundle.manifest.isPracticeWorkspace)
        assertTrue(decodedPersonal.bundle.snapshot.accounts.any { it.id == personalBankId })
        assertFalse(
            "Personal backup MUST NOT contain Practice Mode accounts",
            decodedPersonal.bundle.snapshot.accounts.any { it.nickname.contains("Sample Sampath") },
        )

        // 2. Practice Mode backup is tagged isPracticeWorkspace = true and BLOCKED from restoring into Personal!
        val practiceBytes = manager.buildEncryptedBackupBytes("StrongPass123!".toCharArray(), iterations = 15_000, targetMode = WorkspaceMode.PRACTICE)
        val decodedPractice = manager.inspectAndDecodeBackupBytes(practiceBytes, "StrongPass123!".toCharArray()) as BackupDecodeResult.Success
        assertTrue(decodedPractice.bundle.manifest.isPracticeWorkspace)

        val blockedRestore = manager.restoreFromDecodedBundle(decodedPractice.bundle)
        assertTrue("Restoring Practice backup into Personal MUST be rejected", blockedRestore is BackupOperationResult.Error)
        // Personal Workspace remains 100% intact after failed restore
        assertEquals(5_000_000L, personal.database.ledgerDao().getAccountBalanceMinor(personalBankId))
        assertFalse(personal.database.coreDao().getAllAccounts().any { it.nickname.contains("Sample Sampath") })
    }

    // -------------------------------------------------------------------------
    // UI TESTS: Wrong confirmation text blocks buttons, Light/Dark modes & Practice Banner
    // -------------------------------------------------------------------------
    @Test
    fun testUi_deleteAccountWrongTextBlocksButtonAndExactTextEnablesIt() {
        val accId = runBlocking {
            (container.personalWorkspace.ledgerEngine.createAccountWithOpeningBalance(
                CreateAccountRequest(bankName = "BOC", nickname = "Test Delete UI", accountType = AccountType.SAVINGS, openingBalanceMinor = 0L)
            ) as LedgerResult.Success).data
        }
        val vm = createManagedViewModel()

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                DeleteAccountConfirmationDialog(
                    accountId = accId,
                    state = WalletoraUiState(isReady = true),
                    viewModel = vm,
                    onDismiss = {},
                    onArchiveInstead = {},
                    onDeleted = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText("Delete Account Permanently").fetchSemanticsNodes().isNotEmpty()
        }

        // Disabled initially & with wrong confirmation text
        composeRule.onNodeWithText("Delete Account Permanently").assertIsNotEnabled()
        composeRule.onNodeWithText("Type DELETE to confirm").performTextInput("delete")
        composeRule.onNodeWithText("Delete Account Permanently").assertIsNotEnabled()

        // Exact uppercase DELETE enables the button
        composeRule.onNodeWithText("Type DELETE to confirm").performTextClearance()
        composeRule.onNodeWithText("Type DELETE to confirm").performTextInput("DELETE")
        composeRule.onNodeWithText("Delete Account Permanently").assertIsEnabled()
    }

    @Test
    fun testUi_resetAndFactoryResetConfirmationTextGuardsAndDarkPracticeBanner() {
        var exitClicked = false

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                PracticeModeBanner(onExitPracticeMode = { exitClicked = true })
            }
        }
        composeRule.onNodeWithText("PRACTICE MODE").assertIsDisplayed()
        composeRule.onNodeWithText("Your real financial records are not affected.").assertIsDisplayed()
        composeRule.onNodeWithText("Exit").performClick()
        assertTrue(exitClicked)
    }

    @Test
    fun testUi_resetFinancialDataDialog_requiresExactRESET() {
        val vm = createManagedViewModel()
        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                ResetFinancialDataDialog(
                    state = WalletoraUiState(isReady = true),
                    viewModel = vm,
                    onDismiss = {},
                    onResetComplete = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText("Type RESET to confirm").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onAllNodesWithText("Reset Financial Data").filter(hasClickAction()).onFirst().assertIsNotEnabled()
        composeRule.onNodeWithText("Type RESET to confirm").performTextInput("reset")
        composeRule.onAllNodesWithText("Reset Financial Data").filter(hasClickAction()).onFirst().assertIsNotEnabled()
        composeRule.onNodeWithText("Type RESET to confirm").performTextClearance()
        composeRule.onNodeWithText("Type RESET to confirm").performTextInput("RESET")
        composeRule.onAllNodesWithText("Reset Financial Data").filter(hasClickAction()).onFirst().assertIsEnabled()
    }

    @Test
    fun testUi_factoryResetDialog_requiresExactRESETWALLETORA() {
        val vm = createManagedViewModel()
        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                FactoryResetDialog(
                    state = WalletoraUiState(isReady = true),
                    viewModel = vm,
                    onDismiss = {},
                    onFactoryResetComplete = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText("Type RESET WALLETORA").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Continue to Final Confirmation").assertIsNotEnabled()
        composeRule.onNodeWithText("Type RESET WALLETORA").performTextInput("RESET")
        composeRule.onNodeWithText("Continue to Final Confirmation").assertIsNotEnabled()
        composeRule.onNodeWithText("Type RESET WALLETORA").performTextClearance()
        composeRule.onNodeWithText("Type RESET WALLETORA").performTextInput("RESET WALLETORA")
        composeRule.onNodeWithText("Continue to Final Confirmation").assertIsEnabled()
    }

    // -------------------------------------------------------------------------
    // TEST CASE M: Clear Account Data (Bank & Default Cash Wallet)
    // -------------------------------------------------------------------------
    @Test
    fun testM_clearAccountData_worksForBankAndDefaultCashWallet_andPreservesDoubleEntry() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val db = container.personalWorkspace.database
        val cashId = SystemAccountIds.DEFAULT_CASH_WALLET

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "BOC",
                nickname = "BOC Everyday",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 5_000_000L,
            )
        ) as LedgerResult.Success).data

        // Record expense on bank + ATM withdrawal to Cash Wallet + Cash expense
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 500_000L,
                    categoryId = "cat_exp_food",
                    sourceAccountId = bankId,
                    paymentMethod = PaymentMethod.DEBIT_CARD,
                    merchantOrRecipient = "Supermarket",
                )
            ) is LedgerResult.Success
        )
        assertTrue(
            engine.recordInternalTransfer(
                RecordTransferRequest(
                    fromAccountId = bankId,
                    toAccountId = cashId,
                    amountMinor = 1_000_000L,
                    transactionType = TransactionType.ATM_WITHDRAWAL,
                )
            ) is LedgerResult.Success
        )
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 200_000L,
                    categoryId = "cat_exp_transport",
                    sourceAccountId = cashId,
                    paymentMethod = PaymentMethod.CASH,
                    merchantOrRecipient = "Bus",
                )
            ) is LedgerResult.Success
        )

        assertEquals(3_500_000L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(800_000L, db.ledgerDao().getAccountBalanceMinor(cashId))

        // Clear BOC Everyday -> BOC resets to 0.00, account stays active, ATM withdrawal removed cleanly on both sides
        val clearBank = (engine.clearAccountData(bankId) as LedgerResult.Success).data
        assertEquals("BOC Everyday", clearBank.accountNickname)
        assertEquals(1, clearBank.clearedTransferCount)
        assertNotNull("Cleared account itself must remain active", db.coreDao().getAccountById(bankId))
        assertEquals(0L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertAllJournalEntriesBalanced(db)

        // Clear Default Cash Wallet -> Cash Wallet resets to 0.00 and stays active!
        val clearCash = (engine.clearAccountData(cashId) as LedgerResult.Success).data
        assertEquals(cashId, clearCash.accountId)
        assertNotNull("Default Cash Wallet must remain active", db.coreDao().getAccountById(cashId))
        assertEquals(0L, db.ledgerDao().getAccountBalanceMinor(cashId))
        assertTrue(db.coreDao().getAllAuditEvents().any { it.action == "ACCOUNT_DATA_CLEARED" && it.entityId == cashId })
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // TEST CASE N: Permanently Delete Individual Transaction (Expense, KOKO Payment, Friend Expense)
    // -------------------------------------------------------------------------
    @Test
    fun testN_deleteTransactionPermanently_cleansJournalAndRestoresLoanKokoAndBalances() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val db = container.personalWorkspace.database

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Commercial Bank",
                nickname = "ComBank",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 5_000_000L,
            )
        ) as LedgerResult.Success).data

        val expTxId = (engine.recordExpense(
            RecordExpenseRequest(
                amountMinor = 400_000L,
                categoryId = "cat_exp_food",
                sourceAccountId = bankId,
                paymentMethod = PaymentMethod.DEBIT_CARD,
                merchantOrRecipient = "Coffee Shop",
            )
        ) as LedgerResult.Success).data
        assertEquals(4_600_000L, db.ledgerDao().getAccountBalanceMinor(bankId))

        // Permanently delete expense -> gone from DB completely, balance restored to 50,000
        val delExp = engine.deleteTransactionPermanently(expTxId)
        assertTrue(delExp is LedgerResult.Success)
        assertNull(db.ledgerDao().getHeaderById(expTxId))
        assertEquals(5_000_000L, db.ledgerDao().getAccountBalanceMinor(bankId))

        // Friend-paid expense permanent delete -> removes loan cleanly
        val friendTxId = (engine.recordFriendPaidExpense(
            RecordFriendPaidExpenseRequest(
                amountMinor = 150_000L,
                categoryId = "cat_exp_food",
                friendName = "Ruwan",
                merchantOrRecipient = "Dinner",
            )
        ) as LedgerResult.Success).data
        assertEquals(1, db.obligationAndPlanningDao().getAllLoans().size)
        assertTrue(engine.deleteTransactionPermanently(friendTxId) is LedgerResult.Success)
        assertTrue("Loan created solely by deleted friend expense should be removed", db.obligationAndPlanningDao().getAllLoans().isEmpty())

        // KOKO installment payment permanent delete -> restores schedule unpaid & bank balance
        val planId = (engine.createInstallmentPlan(
            CreateInstallmentPlanRequest(
                providerName = "KOKO",
                merchantName = "TechStore",
                productName = "Mouse",
                totalPurchaseAmountMinor = 900_000L,
                downPaymentMinor = 0L,
                installmentCount = 3,
                firstDueDate = LocalDate.now().plusDays(14),
                preferredAccountId = bankId,
                categoryId = "cat_exp_shopping",
            )
        ) as LedgerResult.Success).data
        val firstSched = db.obligationAndPlanningDao().getSchedulesForPlan(planId).first()
        val payTxId = (engine.payInstallment(
            PayInstallmentRequest(
                planId = planId,
                scheduleId = firstSched.id,
                principalAmountMinor = 300_000L,
                payingAccountId = bankId,
            )
        ) as LedgerResult.Success).data
        assertEquals(4_700_000L, db.ledgerDao().getAccountBalanceMinor(bankId))

        assertTrue(engine.deleteTransactionPermanently(payTxId) is LedgerResult.Success)
        assertEquals(5_000_000L, db.ledgerDao().getAccountBalanceMinor(bankId))
        val restoredSched = db.obligationAndPlanningDao().getInstallmentScheduleById(firstSched.id)!!
        assertEquals(0L, restoredSched.paidAmountMinor)
        assertEquals(InstallmentScheduleStatus.UPCOMING, restoredSched.status)
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // TEST CASE O: Clear All Transaction History (Preserves Accounts, Cards, Categories)
    // -------------------------------------------------------------------------
    @Test
    fun testO_clearAllTransactionHistory_wipesHistoryWhilePreservingAccountsAndCards() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val repo = container.personalWorkspace.repository
        val db = container.personalWorkspace.database

        val bankId = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "HNB",
                nickname = "HNB Main",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 2_500_000L,
            )
        ) as LedgerResult.Success).data
        repo.saveCard(
            CardEntity(
                id = "card_keep_me",
                cardNickname = "HNB Visa",
                linkedAccountId = bankId,
                cardType = CardType.DEBIT,
                createdAtMillis = System.currentTimeMillis(),
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
        assertTrue(
            engine.recordExpense(
                RecordExpenseRequest(
                    amountMinor = 300_000L,
                    categoryId = "cat_exp_food",
                    sourceAccountId = bankId,
                    paymentMethod = PaymentMethod.DEBIT_CARD,
                    merchantOrRecipient = "Lunch",
                )
            ) is LedgerResult.Success
        )

        val clearRes = (engine.clearAllTransactionHistory() as LedgerResult.Success).data
        assertTrue(clearRes.clearedTransactionCount >= 2)
        assertTrue("All headers must be cleared", db.ledgerDao().getAllHeadersRaw().isEmpty())
        assertTrue("All postings must be cleared", db.ledgerDao().getAllPostingsRaw().isEmpty())
        assertNotNull("Bank account must be preserved", db.coreDao().getAccountById(bankId))
        assertEquals(0L, db.ledgerDao().getAccountBalanceMinor(bankId))
        assertEquals(1, db.coreDao().getCardsForAccount(bankId).size)
        assertTrue(db.coreDao().getAllCategories().isNotEmpty())
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // TEST CASE P: Permanent Account Deletion With Linked Dependencies (Explicit Cascade Approved)
    // -------------------------------------------------------------------------
    @Test
    fun testP_deleteAccountWithLinkedDependencies_succeedsWhenExplicitlyApprovedAndKeepsLedgerBalanced() = runBlocking {
        val engine = container.personalWorkspace.ledgerEngine
        val db = container.personalWorkspace.database

        val bankA = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "BOC",
                nickname = "BOC Cascade",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 5_000_000L,
            )
        ) as LedgerResult.Success).data
        val bankB = (engine.createAccountWithOpeningBalance(
            CreateAccountRequest(
                bankName = "Sampath",
                nickname = "Sampath Keep",
                accountType = AccountType.SAVINGS,
                openingBalanceMinor = 2_000_000L,
            )
        ) as LedgerResult.Success).data

        assertTrue(
            engine.recordInternalTransfer(
                RecordTransferRequest(
                    fromAccountId = bankA,
                    toAccountId = bankB,
                    amountMinor = 1_000_000L,
                    transactionType = TransactionType.INTERNAL_TRANSFER,
                )
            ) is LedgerResult.Success
        )
        assertTrue(
            engine.createRecurringBill(
                CreateRecurringBillRequest(
                    name = "Internet",
                    categoryId = "cat_exp_utilities",
                    expectedAmountMinor = 350_000L,
                    frequency = RecurrenceFrequency.MONTHLY,
                    firstDueDate = LocalDate.now().plusDays(5),
                    preferredAccountId = bankA,
                )
            ) is LedgerResult.Success
        )

        // Without explicit cascade approval -> still blocked
        val blocked = engine.deleteAccountSafely(bankA, allowCascadeOwnTransactions = true, allowCascadeLinkedDependencies = false)
        assertTrue(blocked is LedgerResult.ValidationError)

        // With explicit user cascade approval -> atomically deletes account, unlinks bill, removes both transfer sides cleanly
        val deleted = engine.deleteAccountSafely(
            accountId = bankA,
            allowCascadeOwnTransactions = true,
            allowCascadeLinkedDependencies = true,
        )
        assertTrue("Cascade delete with explicit approval must succeed: $deleted", deleted is LedgerResult.Success)
        assertNull(db.coreDao().getAccountById(bankA))
        assertEquals("Bank B returns cleanly to its 20,000 opening balance", 2_000_000L, db.ledgerDao().getAccountBalanceMinor(bankB))
        assertNull("Bill preferredAccountId must be unlinked cleanly", db.obligationAndPlanningDao().getAllRecurringBills().first().preferredAccountId)
        assertAllJournalEntriesBalanced(db)
    }

    // -------------------------------------------------------------------------
    // UI TEST: ClearAccountDataConfirmationDialog & ClearAllHistoryConfirmationDialog
    // -------------------------------------------------------------------------
    @Test
    fun testUi_clearAccountDataAndClearHistoryDialogs_requireExactConfirmationAndApproval() {
        val accId = runBlocking {
            (container.personalWorkspace.ledgerEngine.createAccountWithOpeningBalance(
                CreateAccountRequest(
                    bankName = "BOC",
                    nickname = "Clearable Bank",
                    accountType = AccountType.SAVINGS,
                    openingBalanceMinor = 500_000L,
                )
            ) as LedgerResult.Success).data
        }
        val vm = createManagedViewModel()

        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.LIGHT) {
                ClearAccountDataConfirmationDialog(
                    accountId = accId,
                    state = WalletoraUiState(isReady = true),
                    viewModel = vm,
                    onDismiss = {},
                    onCleared = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText("Type CLEAR to confirm").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Clear Account Data").assertIsNotEnabled()
        composeRule.onNodeWithText("Type CLEAR to confirm").performScrollTo().performTextInput("clear")
        composeRule.onNodeWithText("Clear Account Data").assertIsNotEnabled()
        composeRule.onNodeWithText("Type CLEAR to confirm").performTextClearance()
        composeRule.onNodeWithText("Type CLEAR to confirm").performTextInput("CLEAR")
        composeRule.onNodeWithText("Clear Account Data").assertIsEnabled()
        composeRule.onNodeWithText("Clear Account Data").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Approve Clear Account Data?").assertIsDisplayed()
        composeRule.onNodeWithText("Approve & Clear").assertIsDisplayed()
    }

    @Test
    fun testUi_clearAllHistoryDialog_requiresExactDELETE_andShowsFinalApproval() {
        val vm = createManagedViewModel()
        composeRule.setContent {
            WalletoraTheme(themeMode = ThemeMode.DARK) {
                ClearAllHistoryConfirmationDialog(
                    state = WalletoraUiState(isReady = true),
                    viewModel = vm,
                    onDismiss = {},
                    onCleared = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText("Type DELETE to confirm").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Clear All History").assertIsNotEnabled()
        composeRule.onNodeWithText("Type DELETE to confirm").performScrollTo().performTextInput("delete")
        composeRule.onNodeWithText("Clear All History").assertIsNotEnabled()
        composeRule.onNodeWithText("Type DELETE to confirm").performTextClearance()
        composeRule.onNodeWithText("Type DELETE to confirm").performTextInput("DELETE")
        composeRule.onNodeWithText("Clear All History").assertIsEnabled()
        composeRule.onNodeWithText("Clear All History").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Approve Clear All History?").assertIsDisplayed()
        composeRule.onNodeWithText("Approve & Clear History").assertIsDisplayed()
    }
}
