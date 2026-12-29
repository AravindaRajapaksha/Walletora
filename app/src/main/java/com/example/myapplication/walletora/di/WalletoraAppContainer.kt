package com.example.myapplication.walletora.di

import android.content.Context
import com.example.myapplication.walletora.backup.BackupRestoreManager
import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.WalletoraDatabaseSeeder
import com.example.myapplication.walletora.data.local.preferences.AppPreferencesStore
import com.example.myapplication.walletora.data.repository.WalletoraRepository
import com.example.myapplication.walletora.domain.ledger.FinancialLedgerEngine
import com.example.myapplication.walletora.domain.model.WorkspaceMode
import com.example.myapplication.walletora.security.AndroidFingerprintCapabilityProvider
import com.example.myapplication.walletora.security.AppLockManager
import com.example.myapplication.walletora.security.EncryptedAttachmentStore
import com.example.myapplication.walletora.security.KeystoreCryptoManager

/**
 * Isolated storage + ledger execution boundary for a single Walletora workspace.
 * Personal and Practice workspaces each own a physically separate SQLCipher Room database
 * and a separate encrypted attachment directory so operations in Practice Mode can never
 * read or mutate Personal financial records.
 */
data class WorkspaceEnvironment(
    val mode: WorkspaceMode,
    val database: WalletoraDatabase,
    val seeder: WalletoraDatabaseSeeder,
    val ledgerEngine: FinancialLedgerEngine,
    val repository: WalletoraRepository,
    val attachmentStore: EncryptedAttachmentStore,
)

class WalletoraAppContainer(
    context: Context,
    inMemoryForTest: Boolean = false,
) {
    private val appContext = context.applicationContext

    val cryptoManager: KeystoreCryptoManager = KeystoreCryptoManager(if (inMemoryForTest) null else appContext)
    val preferencesStore: AppPreferencesStore = AppPreferencesStore(appContext)

    val personalWorkspace: WorkspaceEnvironment = createWorkspace(
        mode = WorkspaceMode.PERSONAL,
        databaseName = WalletoraDatabase.DATABASE_NAME,
        attachmentDirName = EncryptedAttachmentStore.DEFAULT_ATTACHMENTS_DIR,
        inMemoryForTest = inMemoryForTest,
    )

    val practiceWorkspace: WorkspaceEnvironment = createWorkspace(
        mode = WorkspaceMode.PRACTICE,
        databaseName = WalletoraDatabase.PRACTICE_DATABASE_NAME,
        attachmentDirName = EncryptedAttachmentStore.PRACTICE_ATTACHMENTS_DIR,
        inMemoryForTest = inMemoryForTest,
    )

    // Backwards-compatible aliases always referencing the authoritative Personal Workspace
    val database: WalletoraDatabase get() = personalWorkspace.database
    val seeder: WalletoraDatabaseSeeder get() = personalWorkspace.seeder
    val ledgerEngine: FinancialLedgerEngine get() = personalWorkspace.ledgerEngine
    val repository: WalletoraRepository get() = personalWorkspace.repository
    val attachmentStore: EncryptedAttachmentStore get() = personalWorkspace.attachmentStore

    val fingerprintCapabilityProvider: AndroidFingerprintCapabilityProvider = AndroidFingerprintCapabilityProvider(appContext)
    val appLockManager: AppLockManager = AppLockManager(preferencesStore, fingerprintCapabilityProvider)
    val backupRestoreManager: BackupRestoreManager = BackupRestoreManager(
        context = appContext,
        database = personalWorkspace.database,
        seeder = personalWorkspace.seeder,
        preferencesStore = preferencesStore,
        attachmentStore = personalWorkspace.attachmentStore,
        cryptoManager = cryptoManager,
        practiceDatabase = practiceWorkspace.database,
        practiceSeeder = practiceWorkspace.seeder,
        practiceAttachmentStore = practiceWorkspace.attachmentStore,
    )

    fun workspaceFor(mode: WorkspaceMode): WorkspaceEnvironment =
        if (mode == WorkspaceMode.PRACTICE) practiceWorkspace else personalWorkspace

    private fun createWorkspace(
        mode: WorkspaceMode,
        databaseName: String,
        attachmentDirName: String,
        inMemoryForTest: Boolean,
    ): WorkspaceEnvironment {
        val db = if (inMemoryForTest) {
            WalletoraDatabase.createInMemoryForTest(appContext)
        } else {
            WalletoraDatabase.createEncrypted(appContext, cryptoManager, databaseName = databaseName)
        }
        return WorkspaceEnvironment(
            mode = mode,
            database = db,
            seeder = WalletoraDatabaseSeeder(db),
            ledgerEngine = FinancialLedgerEngine(db),
            repository = WalletoraRepository(db),
            attachmentStore = EncryptedAttachmentStore(appContext, cryptoManager, directoryName = attachmentDirName),
        )
    }
}
