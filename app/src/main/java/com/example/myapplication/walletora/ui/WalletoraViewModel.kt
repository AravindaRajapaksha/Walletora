package com.example.myapplication.walletora.ui

import android.net.Uri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.myapplication.walletora.backup.BackupDecodeResult
import com.example.myapplication.walletora.backup.BackupOperationResult
import com.example.myapplication.walletora.backup.DataResetSummary
import com.example.myapplication.walletora.backup.DecodedBackupBundle
import com.example.myapplication.walletora.data.local.PracticeSampleDataSeeder
import com.example.myapplication.walletora.data.local.dao.TransactionWithPostings
import com.example.myapplication.walletora.data.local.entity.*
import com.example.myapplication.walletora.data.local.preferences.UserPreferencesSnapshot
import com.example.myapplication.walletora.data.repository.*
import com.example.myapplication.walletora.di.WalletoraAppContainer
import com.example.myapplication.walletora.di.WorkspaceEnvironment
import com.example.myapplication.walletora.domain.calculator.*
import com.example.myapplication.walletora.domain.ledger.*
import com.example.myapplication.walletora.domain.model.*
import com.example.myapplication.walletora.export.CsvReportExporter
import com.example.myapplication.walletora.export.ExportReportPayload
import com.example.myapplication.walletora.export.PdfReportExporter
import com.example.myapplication.walletora.export.XlsxReportExporter
import com.example.myapplication.walletora.security.AppLockState
import com.example.myapplication.walletora.security.AttachmentImportResult
import com.example.myapplication.walletora.security.EncryptedAttachmentStore
import com.example.myapplication.walletora.security.FingerprintCapabilityStatus
import com.example.myapplication.walletora.security.SensitiveAuthResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    PDF("pdf", "application/pdf", "PDF Report"),
    CSV("csv", "text/csv", "CSV Spreadsheet"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx)"),
}

data class SnackbarFeedback(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val undoTransactionId: String? = null,
    val undoBatchId: String? = null,
    val isError: Boolean = false,
)

data class WalletoraUiState(
    val isReady: Boolean = false,
    val prefsLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val workspaceMode: WorkspaceMode = WorkspaceMode.PERSONAL,
    val prefs: UserPreferencesSnapshot = UserPreferencesSnapshot(),
    val lockState: AppLockState = AppLockState(),
    val accounts: List<AccountWithBalance> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val visibleTransactions: List<TransactionWithPostings> = emptyList(),
    val postedTransactions: List<TransactionWithPostings> = emptyList(),
    val loans: List<LoanWithProgress> = emptyList(),
    val installmentPlans: List<InstallmentPlanWithDetails> = emptyList(),
    val recurringBills: List<RecurringBillWithOccurrences> = emptyList(),
    val budgets: List<BudgetWithProgress> = emptyList(),
    val savingsGoals: List<SavingsGoalWithProgress> = emptyList(),
    val recipients: List<RecipientEntity> = emptyList(),
    val templates: List<TransactionTemplateEntity> = emptyList(),
    val attachments: List<AttachmentEntity> = emptyList(),
    val reminderPreferences: List<ReminderPreferenceEntity> = emptyList(),
    val auditEvents: List<AuditEventEntity> = emptyList(),
    val upcomingPayments: List<UpcomingPaymentItem> = emptyList(),
    val todaySummary: FinancialSummaryMetrics? = null,
    val monthSummary: FinancialSummaryMetrics? = null,
    val safeToSpend: SafeToSpendBreakdown? = null,
    val localInsights: List<String> = emptyList(),
    val snackbar: SnackbarFeedback? = null,
) {
    val isLocked: Boolean
        get() = lockState.isLocked

    val isPracticeMode: Boolean
        get() = workspaceMode == WorkspaceMode.PRACTICE

    val activeAccounts: List<AccountWithBalance>
        get() = accounts.filter { !it.account.isArchived }

    val activeLiquidAccounts: List<AccountWithBalance>
        get() = accounts.filter { !it.account.isArchived && it.account.accountType.isLiquidAsset }

    val activeBankAccounts: List<AccountWithBalance>
        get() = activeLiquidAccounts.filter { it.account.accountType != AccountType.CASH_WALLET }

    val activeCashWallets: List<AccountWithBalance>
        get() = activeLiquidAccounts.filter { it.account.accountType == AccountType.CASH_WALLET }

    val activeCreditCards: List<AccountWithBalance>
        get() = accounts.filter { !it.account.isArchived && it.account.accountType == AccountType.CREDIT_CARD }

    val activeCards: List<CardEntity>
        get() = activeAccounts.flatMap { it.linkedCards }.filter { !it.isArchived }

    val archivedAccounts: List<AccountWithBalance>
        get() = accounts.filter { it.account.isArchived }

    val totalAvailableLiquidMinor: Long
        get() = activeLiquidAccounts.sumOf { it.displayBalanceMinor }

    val totalBankBalanceMinor: Long
        get() = activeBankAccounts.sumOf { it.displayBalanceMinor }

    val totalCashBalanceMinor: Long
        get() = activeCashWallets.sumOf { it.displayBalanceMinor }

    val totalCreditCardDebtMinor: Long
        get() = activeCreditCards.sumOf { it.displayBalanceMinor }

    val activeLoansIOwe: List<LoanWithProgress>
        get() = loans.filter { it.loan.direction == LoanDirection.I_OWE && it.loan.status != LoanStatus.SETTLED }

    /** Total money held in Separate Savings (Piggy Bank / Jar) goals — strictly excluded from liquid account balances. */
    val totalSeparateSavingsMinor: Long
        get() = savingsGoals
            .filter { it.goal.status != SavingsGoalStatus.ARCHIVED && it.goal.savingsMode == SavingsGoalMode.SEPARATE_RESERVE }
            .sumOf { it.currentReservedMinor }

    val totalVirtualSavingsMinor: Long
        get() = savingsGoals
            .filter { it.goal.status != SavingsGoalStatus.ARCHIVED && it.goal.savingsMode == SavingsGoalMode.VIRTUAL_RESERVATION }
            .sumOf { it.currentReservedMinor }

    val categoriesById: Map<String, CategoryEntity>
        get() = categories.associateBy { it.id }

    val accountsById: Map<String, AccountEntity>
        get() = accounts.associate { it.account.id to it.account }
}

class WalletoraViewModel(
    val container: WalletoraAppContainer,
) : ViewModel() {

    private val prefsStore = container.preferencesStore
    private val lockManager = container.appLockManager
    private val backupManager = container.backupRestoreManager

    private val _isSaving = MutableStateFlow(false)
    private val _snackbar = MutableStateFlow<SnackbarFeedback?>(null)

    private val activeWorkspaceModeFlow: Flow<WorkspaceMode> = prefsStore.preferencesFlow
        .map { it.activeWorkspaceMode }
        .distinctUntilChanged()

    /**
     * Always returns the active workspace's encrypted attachment store so receipt previews
     * and uploads remain strictly isolated between Personal and Practice workspaces.
     */
    fun activeAttachmentStore(): EncryptedAttachmentStore =
        container.workspaceFor(uiState.value.workspaceMode).attachmentStore

    private fun currentWorkspace(): WorkspaceEnvironment =
        container.workspaceFor(uiState.value.workspaceMode)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val workspaceDataFlow: Flow<WorkspaceUiData> = activeWorkspaceModeFlow.flatMapLatest { mode ->
        val ws = container.workspaceFor(mode)
        val wsRepo = ws.repository

        val accountsCatsTxs = combine(
            wsRepo.accountsWithBalancesFlow,
            wsRepo.observeCategories(),
            wsRepo.observeVisibleTransactions(),
        ) { accounts, categories, visibleTxs ->
            Triple(accounts, categories, visibleTxs)
        }

        val obligations = combine(
            wsRepo.loansFlow,
            wsRepo.installmentPlansFlow,
            wsRepo.recurringBillsFlow,
            wsRepo.savingsGoalsFlow,
            wsRepo.observeUpcomingPayments(45),
        ) { loans, plans, bills, goals, upcoming ->
            ObligationsBundle(loans, plans, bills, goals, upcoming)
        }

        val meta = combine(
            wsRepo.observeRecipients(),
            wsRepo.observeTemplates(),
            wsRepo.observeAttachments(),
            wsRepo.observeReminderPreferences(),
            wsRepo.observeAuditEvents(),
        ) { recipients, templates, attachments, reminders, audits ->
            MetaBundle(recipients, templates, attachments, reminders, audits)
        }

        val budgets = prefsStore.preferencesFlow
            .map { it.weekStartDayOfWeek }
            .distinctUntilChanged()
            .flatMapLatest { weekStart -> wsRepo.observeBudgetsWithProgress(weekStart) }

        combine(accountsCatsTxs, obligations, meta, budgets) { (accounts, categories, visibleTxs), obl, m, b ->
            WorkspaceUiData(
                mode = mode,
                accounts = accounts,
                categories = categories,
                visibleTxs = visibleTxs,
                obligations = obl,
                meta = m,
                budgets = b,
            )
        }
    }

    val uiState: StateFlow<WalletoraUiState> = combine(
        prefsStore.preferencesFlow,
        lockManager.lockState,
        workspaceDataFlow,
        combine(_isSaving, _snackbar) { saving, snack -> saving to snack },
    ) { prefs, lockState, wsData, (saving, snack) ->
        val postedTxs = wsData.visibleTxs.filter { it.header.status == TransactionStatus.POSTED }
        val rawAccounts = wsData.accounts.map { it.account }
        val today = LocalDate.now()
        val todayRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.TODAY, today, prefs.weekStartDayOfWeek)
        val monthRange = DateRangeCalculator.resolvePreset(ReportDateRangePreset.THIS_MONTH, today, prefs.weekStartDayOfWeek)

        val todaySummary = ReportingCalculator.computeSummary(postedTxs, rawAccounts, todayRange)
        val monthSummary = ReportingCalculator.computeSummary(postedTxs, rawAccounts, monthRange)

        val monthTxs = postedTxs.filter {
            it.header.occurredAtMillis >= monthRange.startInclusiveMillis &&
                it.header.occurredAtMillis < monthRange.endExclusiveMillis
        }
        val catsById = wsData.categories.associateBy { it.id }
        val catBreakdown = ReportingCalculator.expenseByCategory(monthTxs, catsById)
        val methodBreakdown = ReportingCalculator.expenseByPaymentMethod(monthTxs)
        val insights = ReportingCalculator.generateLocalInsights(
            monthSummary = monthSummary,
            categoryBreakdown = catBreakdown,
            paymentMethodBreakdown = methodBreakdown,
            currency = prefs.currency,
            hideBalances = prefs.hideBalances,
        )

        val activeLiquidTotal = wsData.accounts
            .filter { !it.account.isArchived && it.account.accountType.isLiquidAsset }
            .sumOf { it.displayBalanceMinor }

        val obl = wsData.obligations
        val allSchedules = obl.plans.flatMap { it.schedules }
        val allOccurrences = obl.bills.flatMap { it.occurrences }
        val billsById = obl.bills.associate { it.bill.id to it.bill }
        val allLoans = obl.loans.map { it.loan }
        val allRepayments = obl.loans.flatMap { it.repayments }
        val allGoals = obl.goals.map { it.goal }
        val allAllocations = obl.goals.flatMap { it.allocations }

        val safeToSpend = SafeToSpendCalculator.calculate(
            availableLiquidBalanceMinor = activeLiquidTotal,
            installmentSchedules = allSchedules,
            billOccurrences = allOccurrences,
            recurringBillsById = billsById,
            loans = allLoans,
            loanRepayments = allRepayments,
            savingsGoals = allGoals,
            savingsAllocations = allAllocations,
            nowMillis = System.currentTimeMillis(),
            horizonDays = prefs.safeToSpendHorizonDays,
        )

        WalletoraUiState(
            isReady = lockState.isEvaluated,
            prefsLoaded = true,
            isSaving = saving,
            workspaceMode = wsData.mode,
            prefs = prefs,
            lockState = lockState,
            accounts = wsData.accounts,
            categories = wsData.categories,
            visibleTransactions = wsData.visibleTxs,
            postedTransactions = postedTxs,
            loans = obl.loans,
            installmentPlans = obl.plans,
            recurringBills = obl.bills,
            budgets = wsData.budgets,
            savingsGoals = obl.goals,
            recipients = wsData.meta.recipients,
            templates = wsData.meta.templates,
            attachments = wsData.meta.attachments,
            reminderPreferences = wsData.meta.reminders,
            auditEvents = wsData.meta.audits,
            upcomingPayments = obl.upcoming,
            todaySummary = todaySummary,
            monthSummary = monthSummary,
            safeToSpend = safeToSpend,
            localInsights = insights,
            snackbar = snack,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WalletoraUiState(),
    )

    fun dismissSnackbar() {
        _snackbar.value = null
    }

    fun showMessage(
        message: String,
        isError: Boolean = false,
        undoTxId: String? = null,
        undoBatchId: String? = null,
    ) {
        _snackbar.value = SnackbarFeedback(
            message = message,
            undoTransactionId = undoTxId,
            undoBatchId = undoBatchId,
            isError = isError,
        )
    }

    // --- Sensitive Action Biometric Gate ---

    fun verifySensitiveAction(
        activity: FragmentActivity?,
        title: String,
        subtitle: String,
        onApproved: () -> Unit,
        onDenied: (String) -> Unit = { msg -> showMessage(msg, isError = true) },
    ) {
        lockManager.authenticateSensitiveAction(
            activity = activity,
            title = title,
            subtitle = subtitle,
        ) { result ->
            when (result) {
                is SensitiveAuthResult.Approved -> onApproved()
                is SensitiveAuthResult.Denied -> onDenied(result.message)
            }
        }
    }

    // --- Practice Mode Workspace Switching & Management ---

    fun enterPracticeMode(
        loadSampleIfEmpty: Boolean = false,
        onSwitched: () -> Unit = {},
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                withContext(Dispatchers.IO) {
                    val practice = container.practiceWorkspace
                    practice.seeder.ensureSeeded()
                    if (loadSampleIfEmpty) {
                        val existingNonDefault = practice.database.coreDao().getAllAccounts().count { !it.isSystem && !it.isDefaultCashWallet }
                        val existingTxs = practice.database.ledgerDao().getAllHeadersRaw().size
                        if (existingNonDefault == 0 && existingTxs == 0) {
                            PracticeSampleDataSeeder.loadSampleDataset(practice)
                        }
                    }
                    prefsStore.setActiveWorkspaceMode(WorkspaceMode.PRACTICE)
                }
                showMessage("Switched to Practice Mode. Your real financial records are not affected.")
                onSwitched()
            } catch (e: Exception) {
                showMessage("Unable to switch to Practice Mode: ${e.message}", isError = true)
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun exitPracticeMode(onSwitched: () -> Unit = {}) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                withContext(Dispatchers.IO) {
                    container.personalWorkspace.seeder.ensureSeeded()
                    prefsStore.setActiveWorkspaceMode(WorkspaceMode.PERSONAL)
                }
                showMessage("Returned to your Personal Workspace")
                onSwitched()
            } catch (e: Exception) {
                showMessage("Unable to exit Practice Mode: ${e.message}", isError = true)
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun loadPracticeSampleData(onDone: () -> Unit = {}) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                withContext(Dispatchers.IO) {
                    PracticeSampleDataSeeder.loadSampleDataset(container.practiceWorkspace)
                    prefsStore.setActiveWorkspaceMode(WorkspaceMode.PRACTICE)
                }
                showMessage("Sample data loaded in Practice Mode (Personal records unchanged)")
                onDone()
            } catch (e: Exception) {
                showMessage("Failed to load sample data: ${e.message}", isError = true)
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun clearPracticeData(onDone: () -> Unit = {}) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val outcome: BackupOperationResult = try {
                withContext(Dispatchers.IO) {
                    backupManager.clearPracticeWorkspaceData()
                }
            } finally {
                _isSaving.value = false
            }
            when (outcome) {
                is BackupOperationResult.Success -> {
                    showMessage(outcome.message)
                    onDone()
                }
                is BackupOperationResult.Error -> showMessage(outcome.message, isError = true)
            }
        }
    }

    // --- Onboarding & Preferences (always stored in Personal Workspace + DataStore) ---

    fun completeOnboarding(
        displayName: String,
        currency: String,
        themeMode: ThemeMode,
        initialCashBalanceMinor: Long,
        firstBankRequest: CreateAccountRequest?,
        initialCashOpeningDateMillis: Long = System.currentTimeMillis(),
        onComplete: () -> Unit,
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                withContext(Dispatchers.IO) {
                    val personal = container.personalWorkspace
                    personal.seeder.ensureSeeded()
                    prefsStore.setActiveWorkspaceMode(WorkspaceMode.PERSONAL)
                    prefsStore.setDisplayName(displayName)
                    prefsStore.setCurrency(currency)
                    prefsStore.setThemeMode(themeMode)
                    if (initialCashBalanceMinor > 0L) {
                        personal.ledgerEngine.updateAccountOpeningBalance(
                            UpdateOpeningBalanceRequest(
                                accountId = SystemAccountIds.DEFAULT_CASH_WALLET,
                                newOpeningBalanceMinor = initialCashBalanceMinor,
                                newOpeningBalanceDateMillis = initialCashOpeningDateMillis,
                                confirmHistoricalImpact = true,
                            )
                        )
                    }
                    if (firstBankRequest != null) {
                        personal.ledgerEngine.createAccountWithOpeningBalance(firstBankRequest)
                    }
                    personal.repository.syncUserProfile(displayName, currency, 1, onboardingCompleted = true)
                    prefsStore.setOnboardingCompleted(true)
                    syncSettingsToDb()
                }
                onComplete()
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun skipOnboarding(onComplete: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val personal = container.personalWorkspace
                personal.seeder.ensureSeeded()
                prefsStore.setActiveWorkspaceMode(WorkspaceMode.PERSONAL)
                personal.repository.syncUserProfile("", Money.DEFAULT_CURRENCY, 1, onboardingCompleted = true)
                prefsStore.setOnboardingCompleted(true)
            }
            onComplete()
        }
    }

    fun toggleHideBalances() {
        viewModelScope.launch {
            val next = !uiState.value.prefs.hideBalances
            prefsStore.setHideBalances(next)
            syncSettingsToDb()
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            prefsStore.setDisplayName(name)
            val p = prefsStore.getSnapshot()
            container.personalWorkspace.repository.syncUserProfile(p.displayName, p.currency, p.weekStartDayOfWeek, p.onboardingCompleted)
            showMessage("Profile updated")
        }
    }

    fun updateCurrency(currency: String) {
        viewModelScope.launch {
            prefsStore.setCurrency(currency)
            val p = prefsStore.getSnapshot()
            container.personalWorkspace.repository.syncUserProfile(p.displayName, p.currency, p.weekStartDayOfWeek, p.onboardingCompleted)
            showMessage("Default currency updated to $currency")
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefsStore.setThemeMode(mode)
            syncSettingsToDb()
        }
    }

    fun updateDateFormat(format: DateFormatOption) {
        viewModelScope.launch {
            prefsStore.setDateFormat(format)
            syncSettingsToDb()
        }
    }

    fun updateWeekStartDay(dayOfWeek: Int) {
        viewModelScope.launch {
            prefsStore.setWeekStartDay(dayOfWeek)
            val p = prefsStore.getSnapshot()
            container.personalWorkspace.repository.syncUserProfile(p.displayName, p.currency, p.weekStartDayOfWeek, p.onboardingCompleted)
        }
    }

    fun updateSafeToSpendHorizon(days: Int) {
        viewModelScope.launch {
            prefsStore.setSafeToSpendHorizonDays(days)
            syncSettingsToDb()
        }
    }

    fun lockNow() {
        viewModelScope.launch {
            lockManager.lockNow()
        }
    }

    fun recheckFingerprintStatus(): FingerprintCapabilityStatus {
        return lockManager.recheckCapabilityWhenLocked()
    }

    fun prepareForExternalSystemFlow() {
        lockManager.markExternalPickerLaunched()
    }

    fun onActivityResumed() {
        viewModelScope.launch {
            lockManager.onAppForegrounded()
        }
    }

    fun updateAutoLockDuration(duration: AutoLockDuration) {
        viewModelScope.launch {
            prefsStore.setAutoLockDuration(duration)
            syncSettingsToDb()
        }
    }

    fun updateScreenshotProtection(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setScreenshotProtection(enabled)
            syncSettingsToDb()
        }
    }

    private suspend fun syncSettingsToDb() {
        val p = prefsStore.getSnapshot()
        val protectionActive = lockManager.lockState.value.protectionActive
        container.personalWorkspace.repository.syncAppSettings(
            AppSettingsEntity(
                themeMode = p.themeMode,
                dateFormat = p.dateFormat,
                hideBalancesByDefault = p.hideBalances,
                safeToSpendHorizonDays = p.safeToSpendHorizonDays,
                appLockEnabled = protectionActive,
                biometricEnabled = protectionActive,
                screenshotProtectionEnabled = p.screenshotProtectionEnabled,
                autoLockDuration = p.autoLockDuration,
                lastBackupAtMillis = p.lastBackupAtMillis,
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    // --- Accounts & Cards ---

    fun createAccount(
        request: CreateAccountRequest,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.createAccountWithOpeningBalance(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Account '${request.nickname}' added")
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    suspend fun previewOpeningBalanceImpact(
        accountId: String,
        newOpeningMinor: Long,
        newOpeningDateMillis: Long,
    ): LedgerResult<OpeningBalanceImpactPreview> {
        val targetWs = currentWorkspace()
        return withContext(Dispatchers.IO) {
            targetWs.ledgerEngine.previewOpeningBalanceImpact(accountId, newOpeningMinor, newOpeningDateMillis)
        }
    }

    fun updateAccountOpeningBalance(
        request: UpdateOpeningBalanceRequest,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.updateAccountOpeningBalance(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Opening balance updated")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun updateAccountMetadata(
        account: AccountEntity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.updateAccountDetails(account) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Account updated")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun reconcileAccount(
        accountId: String,
        actualMinor: Long,
        reason: String,
        notes: String? = null,
        occurredAtMillis: Long = System.currentTimeMillis(),
        idempotencyKey: String = java.util.UUID.randomUUID().toString(),
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                ws.ledgerEngine.reconcileAccountBalance(
                    accountId = accountId,
                    actualBalanceOrDebtMinor = actualMinor,
                    reason = reason,
                    notes = notes,
                    occurredAtMillis = occurredAtMillis,
                    idempotencyKey = idempotencyKey,
                )
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Balance adjusted cleanly", undoTxId = res.data)
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun archiveAccount(
        accountId: String,
        forceNonZero: Boolean = false,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.archiveAccount(accountId, allowNonZeroArchive = forceNonZero) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Account archived")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun restoreAccount(accountId: String) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.restoreAccount(accountId) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> showMessage("Account restored")
                    is LedgerResult.ValidationError -> showMessage(res.message, isError = true)
                }
            },
        )
    }

    suspend fun inspectAccountDeletionImpact(accountId: String): LedgerResult<AccountDeletionImpact> {
        val targetWs = currentWorkspace()
        return withContext(Dispatchers.IO) {
            targetWs.ledgerEngine.inspectAccountDeletionImpact(accountId)
        }
    }

    fun deleteAccountPermanently(
        accountId: String,
        allowCascadeOwnTransactions: Boolean = false,
        allowCascadeLinkedDependencies: Boolean = false,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.deleteAccountSafely(
                    accountId = accountId,
                    allowCascadeOwnTransactions = allowCascadeOwnTransactions,
                    allowCascadeLinkedDependencies = allowCascadeLinkedDependencies,
                )
                if (res is LedgerResult.Success && res.data.deletedAttachments.isNotEmpty()) {
                    ws.attachmentStore.deleteFiles(res.data.deletedAttachments)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Account '${res.data.accountNickname}' deleted permanently")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun clearAccountData(
        accountId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.clearAccountData(accountId)
                if (res is LedgerResult.Success && res.data.deletedAttachments.isNotEmpty()) {
                    ws.attachmentStore.deleteFiles(res.data.deletedAttachments)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Cleared ${res.data.clearedTransactionCount} record(s) from '${res.data.accountNickname}'")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun deleteTransactionPermanently(
        transactionId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.deleteTransactionPermanently(transactionId)
                if (res is LedgerResult.Success && res.data.deletedAttachments.isNotEmpty()) {
                    ws.attachmentStore.deleteFiles(res.data.deletedAttachments)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Deleted '${res.data.label}' permanently")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun clearAllTransactionHistory(
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.clearAllTransactionHistory()
                if (res is LedgerResult.Success && res.data.deletedAttachments.isNotEmpty()) {
                    ws.attachmentStore.deleteFiles(res.data.deletedAttachments)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Cleared ${res.data.clearedTransactionCount} transaction(s) from history")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun deleteAccountIfUnused(
        accountId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.deleteAccountIfUnused(accountId) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Unused account deleted")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun saveCard(
        card: CardEntity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.saveCard(card) },
            onMainResult = {
                showMessage("Card '${card.cardNickname}' saved")
                onSuccess()
            },
            onMainError = onError,
        )
    }

    fun archiveCard(cardId: String) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.archiveCard(cardId, true) },
            onMainResult = { showMessage("Card removed from active list") },
        )
    }

    // --- Core Transactions ---

    fun recordExpense(
        request: RecordExpenseRequest,
        attachmentUris: List<Uri> = emptyList(),
        templateUsedId: String? = null,
        successMessage: String = "Expense recorded",
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.recordExpense(request)
                if (res is LedgerResult.Success && !res.duplicateSkipped) {
                    attachFilesToTransaction(ws, res.data, attachmentUris)
                    templateUsedId?.let { ws.repository.markTemplateUsed(it) }
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage(successMessage, undoTxId = res.data)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun recordExpenseBatch(
        request: RecordExpenseBatchRequest,
        rowAttachments: Map<Int, List<Uri>> = emptyMap(),
        onSuccess: (BatchExpenseResult) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.recordExpenseBatch(request)
                if (res is LedgerResult.Success && !res.duplicateSkipped && rowAttachments.isNotEmpty()) {
                    res.data.transactionIds.forEachIndexed { idx, txId ->
                        val uris = rowAttachments[idx].orEmpty()
                        if (uris.isNotEmpty()) {
                            attachFilesToTransaction(ws, txId, uris)
                        }
                    }
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        val count = res.data.transactionIds.size
                        val label = if (count == 1) "1 expense saved successfully" else "$count expenses saved successfully"
                        showMessage(label, undoBatchId = res.data.batchId)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun voidExpenseBatch(
        batchId: String,
        reason: String = "Batch undone by user",
        onSuccess: () -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.voidExpenseBatch(batchId, reason) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("${res.data} expense(s) reversed cleanly")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> showMessage(res.message, isError = true)
                }
            },
        )
    }

    fun recordOnlineBankTransaction(
        request: RecordOnlineTransactionRequest,
        attachmentUris: List<Uri> = emptyList(),
        saveNewRecipient: Boolean = false,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.recordOnlineBankTransaction(request)
                if (res is LedgerResult.Success && !res.duplicateSkipped) {
                    attachFilesToTransaction(ws, res.data, attachmentUris)
                    if (saveNewRecipient && request.receiverName.isNotBlank()) {
                        val now = System.currentTimeMillis()
                        ws.repository.saveRecipient(
                            RecipientEntity(
                                id = ws.repository.newId(),
                                name = request.receiverName.trim(),
                                bankName = request.receiverBankName?.trim().orEmpty().ifBlank { "Other Bank" },
                                maskedAccountEnding = request.receiverAccountEnding?.trim()?.takeLast(4)?.ifBlank { null },
                                defaultCategoryId = request.categoryId,
                                createdAtMillis = now,
                                updatedAtMillis = now,
                            )
                        )
                    }
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        val msg = when (request.mode) {
                            OnlineTransferMode.DEBT_REPAYMENT -> "Debt repayment transfer recorded"
                            OnlineTransferMode.LOAN_GIVEN -> "Loan transfer recorded"
                            OnlineTransferMode.INTERNAL_TRANSFER -> "Internal transfer recorded"
                            OnlineTransferMode.EXTERNAL_EXPENSE -> "Bank transfer recorded"
                        }
                        showMessage(msg, undoTxId = res.data)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun recordFriendPaidExpense(
        request: RecordFriendPaidExpenseRequest,
        attachmentUris: List<Uri> = emptyList(),
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.recordFriendPaidExpense(request)
                if (res is LedgerResult.Success && !res.duplicateSkipped) {
                    attachFilesToTransaction(ws, res.data, attachmentUris)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        val msg = if (res.duplicateSkipped) {
                            "Already recorded"
                        } else {
                            "Expense recorded & added to Money I Owe (${request.friendName.trim()})"
                        }
                        showMessage(msg, undoTxId = res.data)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun recordIncome(
        request: RecordIncomeRequest,
        attachmentUris: List<Uri> = emptyList(),
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.recordIncome(request)
                if (res is LedgerResult.Success && !res.duplicateSkipped) {
                    attachFilesToTransaction(ws, res.data, attachmentUris)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Income recorded", undoTxId = res.data)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun recordInternalTransfer(
        request: RecordTransferRequest,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.recordInternalTransfer(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("${request.transactionType.displayName} recorded", undoTxId = res.data)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun recordRefund(
        request: RecordRefundRequest,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.recordRefund(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Refund recorded", undoTxId = res.data)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun voidTransaction(
        txId: String,
        reason: String = "Voided by user",
        onSuccess: () -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.voidTransaction(txId, reason) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Transaction reversed cleanly")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> showMessage(res.message, isError = true)
                }
            },
        )
    }

    fun editTransaction(
        request: EditTransactionRequest,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.editTransactionSafe(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Transaction updated")
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    // --- Loans, Credit Cards, KOKO Installments, Recurring Bills ---

    fun createLoan(
        request: CreateLoanRequest,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.createLoan(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Loan record saved")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun recordLoanRepayment(
        request: RecordLoanRepaymentRequest,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.recordLoanRepayment(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Loan repayment recorded", undoTxId = res.data)
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun recordCreditCardRepayment(
        request: RecordCreditCardRepaymentRequest,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.recordCreditCardRepayment(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Credit card repayment recorded", undoTxId = res.data)
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun createInstallmentPlan(
        request: CreateInstallmentPlanRequest,
        attachmentUris: List<Uri> = emptyList(),
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.createInstallmentPlan(request)
                if (res is LedgerResult.Success && !res.duplicateSkipped && attachmentUris.isNotEmpty()) {
                    attachmentUris.forEach { uri ->
                        val imported = ws.attachmentStore.importFromUri(
                            uri,
                            transactionId = null,
                            entityType = "INSTALLMENT_PLAN",
                            entityId = res.data,
                        )
                        if (imported is AttachmentImportResult.Success) ws.repository.saveAttachment(imported.entity)
                    }
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("${request.providerName} installment plan created")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun updateInstallmentSchedules(
        planId: String,
        schedules: List<InstallmentScheduleEntity>,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.updateInstallmentScheduleSlots(planId, schedules) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Installment schedule updated")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun payInstallment(
        request: PayInstallmentRequest,
        attachmentUris: List<Uri> = emptyList(),
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.ledgerEngine.payInstallment(request)
                if (res is LedgerResult.Success && !res.duplicateSkipped && attachmentUris.isNotEmpty()) {
                    attachFilesToTransaction(ws, res.data, attachmentUris)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Installment payment recorded", undoTxId = res.data)
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun createRecurringBill(
        request: CreateRecurringBillRequest,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.createRecurringBill(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage(if (request.isExpectedIncome) "Expected income schedule created" else "Recurring bill created")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun confirmBillOccurrence(
        request: ConfirmBillOccurrenceRequest,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.confirmBillOccurrencePayment(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Payment confirmed", undoTxId = res.data)
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun skipBillOccurrence(occurrenceId: String) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.skipBillOccurrence(occurrenceId) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> showMessage("Scheduled occurrence skipped")
                    is LedgerResult.ValidationError -> showMessage(res.message, isError = true)
                }
            },
        )
    }

    fun archiveRecurringBill(bill: RecurringBillEntity, archived: Boolean) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.saveRecurringBill(bill.copy(isArchived = archived, updatedAtMillis = System.currentTimeMillis())) },
            onMainResult = { showMessage(if (archived) "Schedule archived" else "Schedule restored") },
        )
    }

    // --- Budgets, Savings, Categories, Recipients, Templates, Attachments, Reminders ---

    fun saveBudget(
        budget: BudgetEntity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.saveBudget(budget) },
            onMainResult = {
                showMessage("Budget '${budget.name}' saved")
                onSuccess()
            },
            onMainError = onError,
        )
    }

    fun saveSavingsGoal(
        goal: SavingsGoalEntity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.saveSavingsGoal(goal) },
            onMainResult = {
                showMessage("Savings goal '${goal.name}' saved")
                onSuccess()
            },
            onMainError = onError,
        )
    }

    fun createSavingsGoal(
        request: CreateSavingsGoalRequest,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.createSavingsGoal(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Savings goal '${request.name.trim()}' created")
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun allocateSavings(
        goalId: String,
        signedMinor: Long,
        sourceAccountIdForTransfer: String? = null,
        notes: String? = null,
        allowExceedEligibleFunds: Boolean = false,
        occurredAtMillis: Long = System.currentTimeMillis(),
        isExternalMoney: Boolean = false,
        allowNegativeBalance: Boolean = false,
        allowPredatingOpening: Boolean = false,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws ->
                ws.ledgerEngine.allocateSavingsGoal(
                    goalId = goalId,
                    signedAmountMinor = signedMinor,
                    sourceAccountIdForTransfer = sourceAccountIdForTransfer,
                    notes = notes,
                    allowExceedEligibleFunds = allowExceedEligibleFunds,
                    occurredAtMillis = occurredAtMillis,
                    isExternalMoney = isExternalMoney,
                    allowNegativeBalance = allowNegativeBalance,
                    allowPredatingOpening = allowPredatingOpening,
                )
            },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage(if (signedMinor > 0L) "Added to savings" else "Withdrawn from savings")
                        onSuccess()
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun spendFromSavings(
        request: SpendFromSavingsRequest,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.ledgerEngine.spendFromSavingsGoal(request) },
            onMainResult = { res ->
                when (res) {
                    is LedgerResult.Success -> {
                        showMessage("Spent from savings recorded", undoTxId = res.data)
                        onSuccess(res.data)
                    }
                    is LedgerResult.ValidationError -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun saveCategory(
        category: CategoryEntity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.saveCategory(category) },
            onMainResult = {
                showMessage("Category '${category.name}' saved")
                onSuccess()
            },
            onMainError = onError,
        )
    }

    fun archiveCategory(id: String, archived: Boolean) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.archiveCategory(id, archived) },
            onMainResult = { showMessage(if (archived) "Category archived" else "Category restored") },
        )
    }

    fun saveRecipient(
        recipient: RecipientEntity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.saveRecipient(recipient) },
            onMainResult = {
                showMessage("Recipient '${recipient.name}' saved")
                onSuccess()
            },
            onMainError = onError,
        )
    }

    fun archiveRecipient(id: String, archived: Boolean) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.archiveRecipient(id, archived) },
            onMainResult = { showMessage(if (archived) "Recipient archived" else "Recipient restored") },
        )
    }

    fun saveTemplate(
        template: TransactionTemplateEntity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.saveTemplate(template) },
            onMainResult = {
                showMessage("Template '${template.name}' saved")
                onSuccess()
            },
            onMainError = onError,
        )
    }

    fun deleteTemplate(id: String) {
        runWorkspaceWrite(
            work = { ws -> ws.repository.deleteTemplate(id) },
            onMainResult = { showMessage("Template removed") },
        )
    }

    fun attachFileToExistingTransaction(txId: String, uri: Uri) {
        runWorkspaceWrite(
            work = { ws ->
                val res = ws.attachmentStore.importFromUri(uri, transactionId = txId, entityType = "TRANSACTION", entityId = txId)
                if (res is AttachmentImportResult.Success) ws.repository.saveAttachment(res.entity)
                res
            },
            onMainResult = { res ->
                when (res) {
                    is AttachmentImportResult.Success -> showMessage("Receipt attached securely")
                    is AttachmentImportResult.Error -> showMessage(res.message, isError = true)
                }
            },
        )
    }

    fun deleteAttachment(entity: AttachmentEntity) {
        runWorkspaceWrite(
            work = { ws ->
                ws.attachmentStore.deleteFile(entity)
                ws.repository.deleteAttachmentRecord(entity.id)
            },
            onMainResult = { showMessage("Receipt removed") },
        )
    }

    fun saveReminderPreference(pref: ReminderPreferenceEntity) {
        // Reminder settings ALWAYS apply to Personal Workspace only (never scheduled from Practice Mode)
        runWorkspaceWrite(
            work = { container.personalWorkspace.repository.saveReminderPreference(pref.copy(updatedAtMillis = System.currentTimeMillis())) },
            onMainResult = { showMessage("${pref.moduleType.displayName} reminders updated") },
        )
    }

    // --- Report Exports, Encrypted Backups, Financial Reset & Factory Reset ---

    suspend fun generateReportBytes(
        format: ExportFormat,
        title: String,
        range: DateRangeMillis,
        filter: ReportFilter,
    ): ByteArray = withContext(Dispatchers.IO) {
        val state = uiState.value
        val rawAccounts = state.accounts.map { it.account }
        val summary = ReportingCalculator.computeSummary(state.postedTransactions, rawAccounts, range, filter)
        val periodTxs = ReportingCalculator.filterTransactions(
            state.postedTransactions.filter {
                it.header.occurredAtMillis >= range.startInclusiveMillis &&
                    it.header.occurredAtMillis < range.endExclusiveMillis
            },
            filter,
        )
        val labeledTitle = if (state.isPracticeMode && !title.startsWith("[PRACTICE MODE]")) {
            "[PRACTICE MODE] $title"
        } else {
            title
        }
        val payload = ExportReportPayload(
            reportTitle = labeledTitle,
            dateRange = range,
            currency = state.prefs.currency,
            summary = summary,
            transactions = periodTxs,
            accountsById = state.accountsById,
            categoriesById = state.categoriesById,
            isPracticeMode = state.isPracticeMode,
        )
        when (format) {
            ExportFormat.PDF -> PdfReportExporter.generate(payload)
            ExportFormat.CSV -> CsvReportExporter.generate(payload)
            ExportFormat.XLSX -> XlsxReportExporter.generate(payload)
        }
    }

    /**
     * Always exports strictly from the Personal Workspace by default so Practice Mode
     * data is never mixed into Personal encrypted backups.
     */
    fun exportEncryptedBackup(
        uri: Uri,
        password: String,
        targetMode: WorkspaceMode = WorkspaceMode.PERSONAL,
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { backupManager.exportEncryptedBackupToUri(uri, password.toCharArray(), targetMode = targetMode) },
            onMainResult = { res ->
                when (res) {
                    is BackupOperationResult.Success -> {
                        showMessage(res.message)
                        onDone()
                    }
                    is BackupOperationResult.Error -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    suspend fun decodeBackupFromUri(uri: Uri, password: String): BackupDecodeResult = withContext(Dispatchers.IO) {
        val bytes = backupManager.readBytesFromUri(uri)
            ?: return@withContext BackupDecodeResult.CorruptedOrInvalid("Unable to read the selected backup file.")
        backupManager.inspectAndDecodeBackupBytes(bytes, password.toCharArray())
    }

    fun confirmRestoreBackup(
        bundle: DecodedBackupBundle,
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = { backupManager.restoreFromDecodedBundle(bundle) },
            onMainResult = { res ->
                when (res) {
                    is BackupOperationResult.Success -> {
                        showMessage(res.message)
                        onDone()
                    }
                    is BackupOperationResult.Error -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    suspend fun inspectPersonalResetSummary(): DataResetSummary = withContext(Dispatchers.IO) {
        backupManager.inspectResetSummary(WorkspaceMode.PERSONAL)
    }

    suspend fun inspectPracticeResetSummary(): DataResetSummary = withContext(Dispatchers.IO) {
        backupManager.inspectResetSummary(WorkspaceMode.PRACTICE)
    }

    /**
     * Selective Reset Financial Data: removes all Personal financial records, reinitializes
     * default Cash Wallet to LKR 0.00, cancels financial reminders, removes private receipt files,
     * and PRESERVES user profile, theme, app preferences, security policy, custom categories,
     * and repaired independent templates.
     */
    fun resetFinancialDataOnly(
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = {
                val res = backupManager.resetFinancialDataOnly()
                if (res is BackupOperationResult.Success) {
                    prefsStore.setActiveWorkspaceMode(WorkspaceMode.PERSONAL)
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is BackupOperationResult.Success -> {
                        showMessage(res.message)
                        onDone()
                    }
                    is BackupOperationResult.Error -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    /**
     * Full Factory Reset: resets Walletora to initial installation-like state (wipes Personal +
     * Practice DBs, attachments, custom categories/presets, profile, onboarding, preferences),
     * re-evaluates conditional fingerprint authentication, and returns cleanly to Onboarding.
     */
    fun factoryResetWalletora(
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        runWorkspaceWrite(
            work = {
                val res = backupManager.factoryResetAllData()
                if (res is BackupOperationResult.Success) {
                    lockManager.reevaluateAfterFactoryReset()
                }
                res
            },
            onMainResult = { res ->
                when (res) {
                    is BackupOperationResult.Success -> {
                        showMessage(res.message)
                        onDone()
                    }
                    is BackupOperationResult.Error -> {
                        showMessage(res.message, isError = true)
                        onError(res.message)
                    }
                }
            },
            onMainError = onError,
        )
    }

    fun resetAllFinancialData(
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) = factoryResetWalletora(onDone = onDone, onError = onError)

    private suspend fun attachFilesToTransaction(
        workspace: WorkspaceEnvironment,
        txId: String,
        uris: List<Uri>,
    ) {
        uris.forEach { uri ->
            val res = workspace.attachmentStore.importFromUri(
                uri,
                transactionId = txId,
                entityType = "TRANSACTION",
                entityId = txId,
            )
            if (res is AttachmentImportResult.Success) {
                workspace.repository.saveAttachment(res.entity)
            }
        }
    }

    /**
     * Captures the active [WorkspaceEnvironment] synchronously on the Main thread BEFORE launching
     * on [Dispatchers.IO] so an asynchronous operation started in Practice Mode can NEVER write
     * into the Personal Workspace even if the user switches workspaces.
     * Delivers callbacks strictly on the Main thread after the database commit succeeds.
     */
    private fun <T> runWorkspaceWrite(
        work: suspend (WorkspaceEnvironment) -> T,
        onMainResult: (T) -> Unit,
        onMainError: (String) -> Unit = {},
    ) {
        if (_isSaving.value) return
        val capturedWorkspace = currentWorkspace()
        viewModelScope.launch {
            _isSaving.value = true
            var succeeded = false
            var resultValue: T? = null
            var failureMessage: String? = null
            try {
                resultValue = withContext(Dispatchers.IO) {
                    work(capturedWorkspace)
                }
                succeeded = true
            } catch (e: Exception) {
                failureMessage = e.message ?: "Operation failed"
            } finally {
                _isSaving.value = false
            }

            if (succeeded) {
                @Suppress("UNCHECKED_CAST")
                onMainResult(resultValue as T)
            } else {
                val msg = failureMessage ?: "Operation failed"
                showMessage(msg, isError = true)
                onMainError(msg)
            }
        }
    }

    private data class WorkspaceUiData(
        val mode: WorkspaceMode,
        val accounts: List<AccountWithBalance>,
        val categories: List<CategoryEntity>,
        val visibleTxs: List<TransactionWithPostings>,
        val obligations: ObligationsBundle,
        val meta: MetaBundle,
        val budgets: List<BudgetWithProgress>,
    )

    private data class ObligationsBundle(
        val loans: List<LoanWithProgress>,
        val plans: List<InstallmentPlanWithDetails>,
        val bills: List<RecurringBillWithOccurrences>,
        val goals: List<SavingsGoalWithProgress>,
        val upcoming: List<UpcomingPaymentItem>,
    )

    private data class MetaBundle(
        val recipients: List<RecipientEntity>,
        val templates: List<TransactionTemplateEntity>,
        val attachments: List<AttachmentEntity>,
        val reminders: List<ReminderPreferenceEntity>,
        val audits: List<AuditEventEntity>,
    )

    class Factory(private val container: WalletoraAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WalletoraViewModel(container) as T
        }
    }
}
