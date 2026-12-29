package com.example.myapplication.walletora.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.myapplication.BuildConfig
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.data.local.entity.AuditEventEntity
import com.example.myapplication.walletora.data.local.preferences.AppPreferencesStore
import com.example.myapplication.walletora.domain.model.TransactionStatus
import com.example.myapplication.walletora.domain.model.WorkspaceMode
import com.example.myapplication.walletora.reminders.WalletoraReminderScheduler
import com.example.myapplication.walletora.security.EncryptedAttachmentStore
import com.example.myapplication.walletora.security.KeystoreCryptoManager
import java.io.File
import java.util.UUID

sealed class BackupOperationResult {
    data class Success(val message: String, val timestampMillis: Long = System.currentTimeMillis()) : BackupOperationResult()
    data class Error(val message: String) : BackupOperationResult()
}

data class DataResetSummary(
    val workspaceMode: WorkspaceMode = WorkspaceMode.PERSONAL,
    val userAccountCount: Int = 0,
    val postedTransactionCount: Int = 0,
    val cardCount: Int = 0,
    val loanCount: Int = 0,
    val installmentPlanCount: Int = 0,
    val recurringBillCount: Int = 0,
    val budgetCount: Int = 0,
    val savingsGoalCount: Int = 0,
    val recipientCount: Int = 0,
    val attachmentCount: Int = 0,
) {
    val totalFinancialRecords: Int
        get() = userAccountCount + postedTransactionCount + cardCount + loanCount +
            installmentPlanCount + recurringBillCount + budgetCount + savingsGoalCount +
            recipientCount + attachmentCount
}

/**
 * Coordinates logically consistent snapshots inside Room transactions (safe with SQLite WAL),
 * portable encrypted `.walletora` backups strictly scoped to the Personal Workspace by default,
 * pre-restore validation & recovery snapshots, atomic restore (blocking Practice backups from
 * overwriting Personal records), selective Financial Data Reset (preserving settings/profile/theme/
 * custom categories/security policy), Practice Workspace clearing, and Factory Reset.
 */
class BackupRestoreManager(
    private val context: Context?,
    private val database: WalletoraDatabase,
    private val seeder: WalletoraDatabaseSeeder,
    private val preferencesStore: AppPreferencesStore?,
    private val attachmentStore: EncryptedAttachmentStore?,
    private val cryptoManager: KeystoreCryptoManager,
    val storageProvider: BackupStorageProvider = LocalSafBackupProvider(),
    private val practiceDatabase: WalletoraDatabase? = null,
    private val practiceSeeder: WalletoraDatabaseSeeder? = null,
    private val practiceAttachmentStore: EncryptedAttachmentStore? = null,
) {
    private val codec = PortableBackupCodec(cryptoManager)

    suspend fun inspectResetSummary(mode: WorkspaceMode = WorkspaceMode.PERSONAL): DataResetSummary {
        val targetDb = if (mode == WorkspaceMode.PRACTICE) {
            practiceDatabase ?: return DataResetSummary(workspaceMode = mode)
        } else {
            database
        }
        return targetDb.withTransaction {
            val core = targetDb.coreDao()
            val ledger = targetDb.ledgerDao()
            val obl = targetDb.obligationAndPlanningDao()
            DataResetSummary(
                workspaceMode = mode,
                userAccountCount = core.getAllAccounts().count { !it.isSystem },
                postedTransactionCount = ledger.getAllHeadersRaw().count { it.status == TransactionStatus.POSTED },
                cardCount = core.getAllCards().size,
                loanCount = obl.getAllLoans().size,
                installmentPlanCount = obl.getAllInstallmentPlans().size,
                recurringBillCount = obl.getAllRecurringBills().size,
                budgetCount = obl.getAllBudgets().size,
                savingsGoalCount = obl.getAllSavingsGoals().size,
                recipientCount = core.getAllRecipients().size,
                attachmentCount = core.getAllAttachments().size,
            )
        }
    }

    /**
     * Captures a logically consistent snapshot.
     * Defaults strictly to the Personal Workspace (never mixing Practice Mode records).
     */
    suspend fun createConsistentSnapshot(
        targetMode: WorkspaceMode = WorkspaceMode.PERSONAL,
    ): WalletoraDatabaseSnapshot {
        val targetDb = if (targetMode == WorkspaceMode.PRACTICE) {
            requireNotNull(practiceDatabase) { "Practice database unavailable" }
        } else {
            database
        }
        return targetDb.withTransaction {
            val core = targetDb.coreDao()
            val ledger = targetDb.ledgerDao()
            val obl = targetDb.obligationAndPlanningDao()
            WalletoraDatabaseSnapshot(
                schemaVersion = WalletoraDatabase.CURRENT_VERSION,
                exportedAtMillis = System.currentTimeMillis(),
                isPracticeWorkspace = targetMode == WorkspaceMode.PRACTICE,
                userProfile = core.getUserProfile(),
                appSettings = core.getAppSettings(),
                accounts = core.getAllAccounts(),
                cards = core.getAllCards(),
                categories = core.getAllCategories(),
                transactionHeaders = ledger.getAllHeadersRaw(),
                ledgerPostings = ledger.getAllPostingsRaw(),
                recipients = core.getAllRecipients(),
                transactionTemplates = core.getAllTemplates(),
                attachments = core.getAllAttachments(),
                loans = obl.getAllLoans(),
                loanRepayments = obl.getAllLoanRepayments(),
                installmentPlans = obl.getAllInstallmentPlans(),
                installmentSchedules = obl.getAllInstallmentSchedules(),
                installmentPayments = obl.getAllInstallmentPayments(),
                recurringBills = obl.getAllRecurringBills(),
                billOccurrences = obl.getAllBillOccurrences(),
                budgets = obl.getAllBudgets(),
                savingsGoals = obl.getAllSavingsGoals(),
                savingsAllocations = obl.getAllSavingsAllocations(),
                reminderPreferences = core.getAllReminderPreferences(),
                auditEvents = core.getAllAuditEvents(),
            )
        }
    }

    /**
     * Builds portable encrypted backup bytes. Defaults strictly to the Personal Workspace
     * so Personal backups NEVER include Practice Mode data.
     */
    suspend fun buildEncryptedBackupBytes(
        password: CharArray,
        iterations: Int = KeystoreCryptoManager.PBKDF2_BACKUP_ITERATIONS,
        targetMode: WorkspaceMode = WorkspaceMode.PERSONAL,
    ): ByteArray {
        val snapshot = createConsistentSnapshot(targetMode)
        val sourceStore = if (targetMode == WorkspaceMode.PRACTICE) practiceAttachmentStore else attachmentStore
        val attachmentsMap = mutableMapOf<String, ByteArray>()
        if (sourceStore != null) {
            for (att in snapshot.attachments) {
                val decrypted = sourceStore.readDecryptedBytes(att)
                if (decrypted != null) {
                    attachmentsMap[att.id] = decrypted
                }
            }
        }
        return codec.encode(
            snapshot = snapshot,
            attachmentPayloads = attachmentsMap,
            password = password,
            appVersionName = BuildConfig.VERSION_NAME,
            iterations = iterations,
        )
    }

    suspend fun exportEncryptedBackupToUri(
        uri: Uri,
        password: CharArray,
        targetMode: WorkspaceMode = WorkspaceMode.PERSONAL,
    ): BackupOperationResult {
        val ctx = context ?: return BackupOperationResult.Error("Context unavailable")
        if (password.size < 6) {
            return BackupOperationResult.Error("Use a backup password of at least 6 characters.")
        }
        return try {
            val bytes = buildEncryptedBackupBytes(password, targetMode = targetMode)
            ctx.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return BackupOperationResult.Error("Unable to write to the selected destination.")
            val now = System.currentTimeMillis()
            if (targetMode == WorkspaceMode.PERSONAL) {
                preferencesStore?.setLastBackupAtMillis(now)
                database.coreDao().getAppSettings()?.let { current ->
                    database.coreDao().upsertAppSettings(current.copy(lastBackupAtMillis = now, updatedAtMillis = now))
                }
            }
            val label = if (targetMode == WorkspaceMode.PRACTICE) {
                "Practice Mode encrypted backup saved successfully."
            } else {
                "Personal encrypted backup saved successfully."
            }
            BackupOperationResult.Success(label, now)
        } catch (e: Exception) {
            BackupOperationResult.Error("Backup failed: ${e.message ?: "Unexpected error"}")
        } finally {
            password.fill('\u0000')
        }
    }

    fun inspectAndDecodeBackupBytes(encryptedBytes: ByteArray, password: CharArray): BackupDecodeResult {
        val result = codec.decode(encryptedBytes, password)
        password.fill('\u0000')
        return result
    }

    fun readBytesFromUri(uri: Uri): ByteArray? {
        val ctx = context ?: return null
        return runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
    }

    /**
     * Atomically replaces all local Personal Workspace tables and re-encrypts bundled attachments
     * under this device's Android Keystore master key. Strictly blocks Practice Mode backups from
     * being restored into the Personal Workspace.
     */
    suspend fun restoreFromDecodedBundle(bundle: DecodedBackupBundle): BackupOperationResult {
        if (bundle.manifest.isPracticeWorkspace || bundle.snapshot.isPracticeWorkspace) {
            return BackupOperationResult.Error(
                "This backup was created from Practice Mode and cannot be restored into your Personal Workspace."
            )
        }
        return try {
            // 1. Create automatic recovery snapshot in app-private storage before replacing
            context?.let { ctx ->
                runCatching {
                    val recoveryDir = File(ctx.filesDir, "recovery").apply { mkdirs() }
                    val currentSnapshot = createConsistentSnapshot(WorkspaceMode.PERSONAL)
                    val jsonBytes = kotlinx.serialization.json.Json.encodeToString(
                        WalletoraDatabaseSnapshot.serializer(),
                        currentSnapshot,
                    ).toByteArray(Charsets.UTF_8)
                    val encryptedRecovery = cryptoManager.encryptWithKeystore(jsonBytes)
                    File(recoveryDir, "pre_restore_recovery.enc").writeBytes(encryptedRecovery)
                }
            }

            val snapshot = bundle.snapshot
            val now = System.currentTimeMillis()

            // 2. Restore all tables atomically inside a single database transaction
            database.withTransaction {
                database.clearAllTables()

                val core = database.coreDao()
                val ledger = database.ledgerDao()
                val obl = database.obligationAndPlanningDao()

                // Parent tables first to satisfy every foreign key constraint
                snapshot.userProfile?.let { core.upsertUserProfile(it) }
                snapshot.appSettings?.let { core.upsertAppSettings(it) }
                if (snapshot.accounts.isNotEmpty()) core.upsertAccounts(snapshot.accounts)
                if (snapshot.cards.isNotEmpty()) core.upsertCards(snapshot.cards)
                if (snapshot.categories.isNotEmpty()) core.upsertCategories(snapshot.categories)
                if (snapshot.recipients.isNotEmpty()) core.upsertRecipients(snapshot.recipients)
                if (snapshot.transactionTemplates.isNotEmpty()) core.upsertTemplates(snapshot.transactionTemplates)
                if (snapshot.transactionHeaders.isNotEmpty()) ledger.upsertHeaders(snapshot.transactionHeaders)
                if (snapshot.ledgerPostings.isNotEmpty()) ledger.upsertPostings(snapshot.ledgerPostings)
                if (snapshot.attachments.isNotEmpty()) core.upsertAttachments(snapshot.attachments)
                if (snapshot.loans.isNotEmpty()) obl.upsertLoans(snapshot.loans)
                if (snapshot.loanRepayments.isNotEmpty()) obl.upsertLoanRepayments(snapshot.loanRepayments)
                if (snapshot.installmentPlans.isNotEmpty()) obl.upsertInstallmentPlans(snapshot.installmentPlans)
                if (snapshot.installmentSchedules.isNotEmpty()) obl.upsertInstallmentSchedules(snapshot.installmentSchedules)
                if (snapshot.installmentPayments.isNotEmpty()) obl.upsertInstallmentPayments(snapshot.installmentPayments)
                if (snapshot.recurringBills.isNotEmpty()) obl.upsertRecurringBills(snapshot.recurringBills)
                if (snapshot.billOccurrences.isNotEmpty()) obl.upsertBillOccurrences(snapshot.billOccurrences)
                if (snapshot.budgets.isNotEmpty()) obl.upsertBudgets(snapshot.budgets)
                if (snapshot.savingsGoals.isNotEmpty()) obl.upsertSavingsGoals(snapshot.savingsGoals)
                if (snapshot.savingsAllocations.isNotEmpty()) obl.upsertSavingsAllocations(snapshot.savingsAllocations)
                if (snapshot.reminderPreferences.isNotEmpty()) core.upsertReminderPreferences(snapshot.reminderPreferences)
                if (snapshot.auditEvents.isNotEmpty()) core.insertAuditEvents(snapshot.auditEvents)

                // Ensure any required system accounts / categories exist
                seeder.ensureSeeded(now)

                core.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        entityType = "BACKUP",
                        entityId = "restore",
                        action = "BACKUP_RESTORED",
                        summary = "Restored ${bundle.manifest.transactionCount} transactions and ${bundle.manifest.accountCount} accounts from encrypted backup.",
                        createdAtMillis = now,
                    )
                )
            }

            // 3. Re-encrypt bundled receipt attachments under current device's Keystore
            if (attachmentStore != null) {
                attachmentStore.clearAllAttachments()
                for (att in snapshot.attachments) {
                    val raw = bundle.attachmentPayloads[att.id]
                    if (raw != null) {
                        attachmentStore.saveRawBytes(
                            rawBytes = raw,
                            displayFileName = att.displayFileName,
                            mimeType = att.mimeType,
                            transactionId = att.transactionId,
                            entityType = att.entityType,
                            entityId = att.entityId,
                            forcedId = att.id,
                        )
                    }
                }
            }

            // 4. Sync DataStore preferences from restored profile & settings
            snapshot.userProfile?.let { profile ->
                preferencesStore?.setDisplayName(profile.displayName)
                preferencesStore?.setCurrency(profile.defaultCurrency)
                preferencesStore?.setWeekStartDay(profile.weekStartDayOfWeek)
                preferencesStore?.setOnboardingCompleted(profile.onboardingCompleted)
            }
            snapshot.appSettings?.let { s ->
                preferencesStore?.setThemeMode(s.themeMode)
                preferencesStore?.setDateFormat(s.dateFormat)
                preferencesStore?.setHideBalances(s.hideBalancesByDefault)
                preferencesStore?.setSafeToSpendHorizonDays(s.safeToSpendHorizonDays)
                preferencesStore?.setScreenshotProtection(s.screenshotProtectionEnabled)
            }
            preferencesStore?.setActiveWorkspaceMode(WorkspaceMode.PERSONAL)

            BackupOperationResult.Success("Backup restored successfully.", now)
        } catch (e: Exception) {
            BackupOperationResult.Error("Restore failed (existing data was preserved): ${e.message ?: "Unexpected error"}")
        }
    }

    /**
     * Selective Financial Data Reset:
     * Atomically clears ALL financial records (accounts, cards, ledger entries, loans, KOKO plans,
     * recurring bills, budgets, savings goals, recipients, attachments) and reinitializes the
     * default Cash Wallet at LKR 0.00, while PRESERVING:
     * - User profile, theme preference, currency/date/app preferences, security & fingerprint policy
     * - Custom and default categories
     * - Independent expense templates/presets (clearing stale deleted-account references!)
     * - External backup files & Practice Mode database
     */
    suspend fun resetFinancialDataOnly(): BackupOperationResult {
        return try {
            val now = System.currentTimeMillis()
            database.withTransaction {
                val core = database.coreDao()
                val preservedProfile = core.getUserProfile()
                val preservedSettings = core.getAppSettings()
                val preservedCategories = core.getAllCategories()
                val preservedReminders = core.getAllReminderPreferences()
                val preservedTemplates = core.getAllTemplates().map { tpl ->
                    tpl.copy(
                        accountId = null,
                        destinationAccountId = null,
                        updatedAtMillis = now,
                    )
                }

                database.clearAllTables()
                seeder.ensureSeeded(now)

                preservedProfile?.let { core.upsertUserProfile(it.copy(updatedAtMillis = now)) }
                preservedSettings?.let { core.upsertAppSettings(it.copy(updatedAtMillis = now)) }
                if (preservedCategories.isNotEmpty()) core.upsertCategories(preservedCategories)
                if (preservedReminders.isNotEmpty()) core.upsertReminderPreferences(preservedReminders)
                if (preservedTemplates.isNotEmpty()) core.upsertTemplates(preservedTemplates)

                core.insertAuditEvent(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        entityType = "SYSTEM",
                        entityId = "financial_reset",
                        action = "FINANCIAL_DATA_RESET",
                        summary = "Cleared all financial records and reinitialized Cash Wallet at 0.00 while preserving preferences, security policy, and custom categories.",
                        createdAtMillis = now,
                    )
                )
            }

            // Safely remove obsolete private receipt files AFTER DB commit succeeds
            attachmentStore?.clearAllAttachments()

            // Cancel local reminders associated with deleted financial obligations
            context?.let { ctx ->
                runCatching { WalletoraReminderScheduler.cancelAllReminders(ctx) }
            }

            BackupOperationResult.Success(
                "Financial records cleared. Your Cash Wallet has been reset to zero and your preferences remain intact.",
                now,
            )
        } catch (e: Exception) {
            BackupOperationResult.Error("Financial reset failed (existing data preserved): ${e.message ?: "Unexpected error"}")
        }
    }

    /**
     * Clears ONLY the isolated Practice Workspace database and Practice encrypted attachments.
     * Guaranteed never to touch the Personal Workspace, preferences, or personal reminders.
     */
    suspend fun clearPracticeWorkspaceData(): BackupOperationResult {
        val pDb = practiceDatabase ?: return BackupOperationResult.Error("Practice Workspace is unavailable.")
        val pSeeder = practiceSeeder ?: return BackupOperationResult.Error("Practice seeder is unavailable.")
        return try {
            val now = System.currentTimeMillis()
            pDb.withTransaction {
                pDb.clearAllTables()
                pSeeder.ensureSeeded(now)
            }
            practiceAttachmentStore?.clearAllAttachments()
            BackupOperationResult.Success("Practice Mode data cleared. Your Personal Workspace was not affected.", now)
        } catch (e: Exception) {
            BackupOperationResult.Error("Failed to clear Practice data: ${e.message ?: "Unexpected error"}")
        }
    }

    /**
     * Factory Reset:
     * Resets Walletora to its initial installation-like state by wiping Personal Workspace,
     * Practice Workspace, both private attachment directories, custom categories/presets,
     * user profile, onboarding state, and local DataStore preferences while keeping the
     * app installation, SQLCipher Keystore database key usability, and external backups intact.
     */
    suspend fun factoryResetAllData(): BackupOperationResult {
        return try {
            val now = System.currentTimeMillis()
            database.withTransaction {
                database.clearAllTables()
                seeder.ensureSeeded(now)
            }
            attachmentStore?.clearAllAttachments()

            if (practiceDatabase != null && practiceSeeder != null) {
                practiceDatabase.withTransaction {
                    practiceDatabase.clearAllTables()
                    practiceSeeder.ensureSeeded(now)
                }
                practiceAttachmentStore?.clearAllAttachments()
            }

            context?.let { ctx ->
                runCatching { WalletoraReminderScheduler.cancelAllReminders(ctx) }
                // Clean temporary preview / export caches inside app-private storage (never touches SAF backups)
                runCatching { File(ctx.cacheDir, "receipt_previews").deleteRecursively() }
                runCatching { File(ctx.cacheDir, "exports").deleteRecursively() }
                runCatching { File(ctx.filesDir, "recovery").deleteRecursively() }
            }

            preferencesStore?.clearAllPreferencesForReset()

            BackupOperationResult.Success("Walletora has been reset to its initial state.", now)
        } catch (e: Exception) {
            BackupOperationResult.Error("Factory reset failed: ${e.message ?: "Unexpected error"}")
        }
    }

    /**
     * Legacy alias retained for existing automated test compatibility.
     */
    suspend fun resetAllFinancialData(): BackupOperationResult = factoryResetAllData()
}
