package com.example.myapplication.walletora.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.example.myapplication.walletora.data.local.dao.CoreDao
import com.example.myapplication.walletora.data.local.dao.LedgerDao
import com.example.myapplication.walletora.data.local.dao.ObligationAndPlanningDao
import com.example.myapplication.walletora.data.local.entity.AccountEntity
import com.example.myapplication.walletora.data.local.entity.AppSettingsEntity
import com.example.myapplication.walletora.data.local.entity.AttachmentEntity
import com.example.myapplication.walletora.data.local.entity.AuditEventEntity
import com.example.myapplication.walletora.data.local.entity.BillOccurrenceEntity
import com.example.myapplication.walletora.data.local.entity.BudgetEntity
import com.example.myapplication.walletora.data.local.entity.CardEntity
import com.example.myapplication.walletora.data.local.entity.CategoryEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentPaymentEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentPlanEntity
import com.example.myapplication.walletora.data.local.entity.InstallmentScheduleEntity
import com.example.myapplication.walletora.data.local.entity.LedgerPostingEntity
import com.example.myapplication.walletora.data.local.entity.LoanEntity
import com.example.myapplication.walletora.data.local.entity.LoanRepaymentEntity
import com.example.myapplication.walletora.data.local.entity.RecipientEntity
import com.example.myapplication.walletora.data.local.entity.RecurringBillEntity
import com.example.myapplication.walletora.data.local.entity.ReminderPreferenceEntity
import com.example.myapplication.walletora.data.local.entity.SavingsAllocationEntity
import com.example.myapplication.walletora.data.local.entity.SavingsGoalEntity
import com.example.myapplication.walletora.data.local.entity.TransactionHeaderEntity
import com.example.myapplication.walletora.data.local.entity.TransactionTemplateEntity
import com.example.myapplication.walletora.data.local.entity.UserProfileEntity
import com.example.myapplication.walletora.domain.model.AccountGroup
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.ReminderModuleType
import com.example.myapplication.walletora.domain.model.SystemAccountIds
import com.example.myapplication.walletora.domain.model.WalletoraPresets
import com.example.myapplication.walletora.security.KeystoreCryptoManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        UserProfileEntity::class,
        AppSettingsEntity::class,
        AccountEntity::class,
        CardEntity::class,
        CategoryEntity::class,
        TransactionHeaderEntity::class,
        LedgerPostingEntity::class,
        RecipientEntity::class,
        TransactionTemplateEntity::class,
        AttachmentEntity::class,
        LoanEntity::class,
        LoanRepaymentEntity::class,
        InstallmentPlanEntity::class,
        InstallmentScheduleEntity::class,
        InstallmentPaymentEntity::class,
        RecurringBillEntity::class,
        BillOccurrenceEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        SavingsAllocationEntity::class,
        ReminderPreferenceEntity::class,
        AuditEventEntity::class,
    ],
    version = WalletoraDatabase.CURRENT_VERSION,
    exportSchema = true,
)
@TypeConverters(WalletoraTypeConverters::class)
abstract class WalletoraDatabase : RoomDatabase() {
    abstract fun coreDao(): CoreDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun obligationAndPlanningDao(): ObligationAndPlanningDao

    companion object {
        const val DATABASE_NAME = "walletora_ledger.db"
        const val PRACTICE_DATABASE_NAME = "walletora_practice_ledger.db"
        const val CURRENT_VERSION = 2

        /**
         * Non-destructive migration from Room v1 to v2:
         * Adds nullable `batchId` column and index on `transaction_headers` to link independent
         * expenses recorded together in a Multiple Expenses session without touching existing rows.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transaction_headers ADD COLUMN batchId TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_headers_batchId ON transaction_headers(batchId)")
            }
        }

        /**
         * Explicit migration registry. Never use fallbackToDestructiveMigration() for real financial data.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        fun createEncrypted(
            context: Context,
            cryptoManager: KeystoreCryptoManager,
            databaseName: String = DATABASE_NAME,
        ): WalletoraDatabase {
            System.loadLibrary("sqlcipher")
            val passphrase = cryptoManager.getOrCreateDatabasePassphrase()
            val factory = SupportOpenHelperFactory(passphrase)
            val builder = Room.databaseBuilder(
                context.applicationContext,
                WalletoraDatabase::class.java,
                databaseName,
            )
                .openHelperFactory(factory)
            if (ALL_MIGRATIONS.isNotEmpty()) {
                builder.addMigrations(*ALL_MIGRATIONS)
            }
            return builder.build()
        }

        fun createInMemoryForTest(context: Context): WalletoraDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                WalletoraDatabase::class.java,
            )
                .allowMainThreadQueries()
                .build()
        }
    }
}

/**
 * Seeds ONLY mandatory structural records on fresh installation:
 * - 7 system double-entry control accounts
 * - 1 default Cash Wallet initialized at LKR 0.00 (ZERO fabricated transactions)
 * - 23 default expense/income categories
 * - Default profile, settings, and privacy-first reminder preferences
 */
class WalletoraDatabaseSeeder(
    private val database: WalletoraDatabase,
) {
    suspend fun ensureSeeded(nowMillis: Long = System.currentTimeMillis()) {
        val coreDao = database.coreDao()

        if (coreDao.getUserProfile() == null) {
            coreDao.upsertUserProfile(
                UserProfileEntity(
                    createdAtMillis = nowMillis,
                    updatedAtMillis = nowMillis,
                )
            )
        }

        if (coreDao.getAppSettings() == null) {
            coreDao.upsertAppSettings(
                AppSettingsEntity(
                    updatedAtMillis = nowMillis,
                )
            )
        }

        val systemAccounts = listOf(
            AccountEntity(
                id = SystemAccountIds.OPENING_EQUITY,
                bankName = "System",
                nickname = "Opening Balance & Reconciliation Equity",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.EQUITY,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
            AccountEntity(
                id = SystemAccountIds.INCOME,
                bankName = "System",
                nickname = "Earned Income Ledger",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.INCOME,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
            AccountEntity(
                id = SystemAccountIds.EXPENSE,
                bankName = "System",
                nickname = "Recognized Expense Ledger",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.EXPENSE,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
            AccountEntity(
                id = SystemAccountIds.REFUND,
                bankName = "System",
                nickname = "Expense Refund Contra-Ledger",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.EXPENSE,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
            AccountEntity(
                id = SystemAccountIds.LOANS_RECEIVABLE,
                bankName = "System",
                nickname = "Loans Receivable Control",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.RECEIVABLE,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
            AccountEntity(
                id = SystemAccountIds.LOANS_PAYABLE,
                bankName = "System",
                nickname = "Loans Payable Control",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.LIABILITY,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
            AccountEntity(
                id = SystemAccountIds.INSTALLMENTS_PAYABLE,
                bankName = "System",
                nickname = "Installments Payable Control",
                accountType = AccountType.SYSTEM_CONTROL,
                accountGroup = AccountGroup.LIABILITY,
                openingBalanceDateMillis = nowMillis,
                isSystem = true,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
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
            ),
            // Default physical Cash Wallet — initialized at zero (no fabricated transactions)
            AccountEntity(
                id = SystemAccountIds.DEFAULT_CASH_WALLET,
                bankName = "Physical Cash",
                nickname = "Cash Wallet",
                accountType = AccountType.CASH_WALLET,
                accountGroup = AccountGroup.ASSET,
                currency = Money.DEFAULT_CURRENCY,
                openingBalanceDateMillis = nowMillis,
                colorHex = 0xFF3730A3,
                notes = "Default physical cash wallet",
                isDefaultCashWallet = true,
                isSystem = false,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
        )
        systemAccounts.forEach { coreDao.insertAccountIgnore(it) }

        val categories = WalletoraPresets.defaultCategories.map { preset ->
            CategoryEntity(
                id = preset.id,
                name = preset.name,
                categoryType = preset.type,
                iconKey = preset.iconKey,
                colorHex = preset.colorHex,
                isDefault = true,
                isArchived = false,
                sortOrder = preset.sortOrder,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            )
        }
        coreDao.insertCategoriesIgnore(categories)

        val defaultReminders = ReminderModuleType.entries.map { module ->
            ReminderPreferenceEntity(
                moduleType = module,
                enabled = module != ReminderModuleType.DAILY_EXPENSE,
                leadDaysCsv = when (module) {
                    ReminderModuleType.KOKO_INSTALLMENTS -> "7,3,1,0"
                    ReminderModuleType.LOANS -> "3,1,0"
                    ReminderModuleType.RECURRING_BILLS -> "3,1,0"
                    ReminderModuleType.BUDGET_THRESHOLDS -> "50,80,100"
                    ReminderModuleType.DAILY_EXPENSE -> "0"
                    ReminderModuleType.BACKUP_REMINDER -> "14"
                },
                reminderHour = if (module == ReminderModuleType.DAILY_EXPENSE) 20 else 9,
                reminderMinute = 0,
                showAmountsOnLockScreen = false,
                updatedAtMillis = nowMillis,
            )
        }
        coreDao.insertReminderPreferencesIgnore(defaultReminders)
    }
}
