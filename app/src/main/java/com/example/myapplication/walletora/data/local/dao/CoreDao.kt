package com.example.myapplication.walletora.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.example.myapplication.walletora.data.local.entity.AccountEntity
import com.example.myapplication.walletora.data.local.entity.AppSettingsEntity
import com.example.myapplication.walletora.data.local.entity.AttachmentEntity
import com.example.myapplication.walletora.data.local.entity.AuditEventEntity
import com.example.myapplication.walletora.data.local.entity.CardEntity
import com.example.myapplication.walletora.data.local.entity.CategoryEntity
import com.example.myapplication.walletora.data.local.entity.RecipientEntity
import com.example.myapplication.walletora.data.local.entity.ReminderPreferenceEntity
import com.example.myapplication.walletora.data.local.entity.TransactionTemplateEntity
import com.example.myapplication.walletora.data.local.entity.UserProfileEntity
import com.example.myapplication.walletora.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow

@Dao
interface CoreDao {
    // User Profile
    @Query("SELECT * FROM user_profile LIMIT 1")
    fun observeUserProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile LIMIT 1")
    suspend fun getUserProfile(): UserProfileEntity?

    @Upsert
    suspend fun upsertUserProfile(profile: UserProfileEntity)

    // App Settings
    @Query("SELECT * FROM app_settings LIMIT 1")
    fun observeAppSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings LIMIT 1")
    suspend fun getAppSettings(): AppSettingsEntity?

    @Upsert
    suspend fun upsertAppSettings(settings: AppSettingsEntity)

    // Accounts
    @Query("SELECT * FROM accounts WHERE isSystem = 0 ORDER BY isDefaultCashWallet DESC, isArchived ASC, createdAtMillis ASC")
    fun observeUserAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isSystem = 0 AND isArchived = 0 ORDER BY isDefaultCashWallet DESC, createdAtMillis ASC")
    fun observeActiveUserAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY createdAtMillis ASC")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getAccountById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE id = :id")
    fun observeAccountById(id: String): Flow<AccountEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccountIgnore(account: AccountEntity)

    @Upsert
    suspend fun upsertAccount(account: AccountEntity)

    @Upsert
    suspend fun upsertAccounts(accounts: List<AccountEntity>)

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Query("UPDATE accounts SET isArchived = :archived, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun setAccountArchived(id: String, archived: Boolean, updatedAt: Long)

    @Query("DELETE FROM accounts WHERE id = :id AND isSystem = 0")
    suspend fun deleteAccountById(id: String)

    // Cards
    @Query("SELECT * FROM cards WHERE isArchived = 0 ORDER BY createdAtMillis ASC")
    fun observeActiveCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards ORDER BY createdAtMillis ASC")
    fun observeAllCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards ORDER BY createdAtMillis ASC")
    suspend fun getAllCards(): List<CardEntity>

    @Query("SELECT * FROM cards WHERE linkedAccountId = :accountId AND isArchived = 0 ORDER BY createdAtMillis ASC")
    fun observeCardsForAccount(accountId: String): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE linkedAccountId = :accountId")
    suspend fun getCardsForAccount(accountId: String): List<CardEntity>

    @Query("DELETE FROM cards WHERE linkedAccountId = :accountId")
    suspend fun deleteCardsForAccount(accountId: String)

    @Upsert
    suspend fun upsertCard(card: CardEntity)

    @Upsert
    suspend fun upsertCards(cards: List<CardEntity>)

    @Query("UPDATE cards SET isArchived = :archived, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun setCardArchived(id: String, archived: Boolean, updatedAt: Long)

    // Categories
    @Query("SELECT * FROM categories ORDER BY isArchived ASC, sortOrder ASC, name ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE categoryType = :type AND isArchived = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeActiveCategoriesByType(type: CategoryType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getCategoryById(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<CategoryEntity>)

    @Upsert
    suspend fun upsertCategory(category: CategoryEntity)

    @Upsert
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Query("UPDATE categories SET isArchived = :archived, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun setCategoryArchived(id: String, archived: Boolean, updatedAt: Long)

    // Recipients
    @Query("SELECT * FROM recipients ORDER BY isArchived ASC, name ASC")
    fun observeAllRecipients(): Flow<List<RecipientEntity>>

    @Query("SELECT * FROM recipients WHERE isArchived = 0 ORDER BY name ASC")
    fun observeActiveRecipients(): Flow<List<RecipientEntity>>

    @Query("SELECT * FROM recipients ORDER BY name ASC")
    suspend fun getAllRecipients(): List<RecipientEntity>

    @Upsert
    suspend fun upsertRecipient(recipient: RecipientEntity)

    @Upsert
    suspend fun upsertRecipients(recipients: List<RecipientEntity>)

    @Query("UPDATE recipients SET isArchived = :archived, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun setRecipientArchived(id: String, archived: Boolean, updatedAt: Long)

    // Templates
    @Query("SELECT * FROM transaction_templates ORDER BY isFavourite DESC, usageCount DESC, name ASC")
    fun observeAllTemplates(): Flow<List<TransactionTemplateEntity>>

    @Query("SELECT * FROM transaction_templates ORDER BY usageCount DESC, name ASC")
    suspend fun getAllTemplates(): List<TransactionTemplateEntity>

    @Upsert
    suspend fun upsertTemplate(template: TransactionTemplateEntity)

    @Upsert
    suspend fun upsertTemplates(templates: List<TransactionTemplateEntity>)

    @Query("UPDATE transaction_templates SET usageCount = usageCount + 1, updatedAtMillis = :now WHERE id = :id")
    suspend fun incrementTemplateUsage(id: String, now: Long)

    @Query("DELETE FROM transaction_templates WHERE id = :id")
    suspend fun deleteTemplate(id: String)

    @Query("UPDATE transaction_templates SET accountId = NULL, updatedAtMillis = :now WHERE accountId = :accountId")
    suspend fun clearTemplateSourceAccount(accountId: String, now: Long)

    @Query("UPDATE transaction_templates SET destinationAccountId = NULL, updatedAtMillis = :now WHERE destinationAccountId = :accountId")
    suspend fun clearTemplateDestinationAccount(accountId: String, now: Long)

    // Attachments
    @Query("SELECT * FROM attachments ORDER BY createdAtMillis DESC")
    fun observeAllAttachments(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE transactionId = :txId OR entityId = :txId ORDER BY createdAtMillis DESC")
    fun observeAttachmentsForTransaction(txId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments ORDER BY createdAtMillis DESC")
    suspend fun getAllAttachments(): List<AttachmentEntity>

    @Upsert
    suspend fun upsertAttachment(attachment: AttachmentEntity)

    @Upsert
    suspend fun upsertAttachments(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun deleteAttachment(id: String)

    @Query("SELECT * FROM attachments WHERE transactionId IN (:txIds) OR entityId IN (:txIds)")
    suspend fun getAttachmentsForTransactions(txIds: List<String>): List<AttachmentEntity>

    @Query("DELETE FROM attachments WHERE id IN (:attachmentIds)")
    suspend fun deleteAttachmentsByIds(attachmentIds: List<String>)

    // Reminder Preferences
    @Query("SELECT * FROM reminder_preferences ORDER BY moduleType ASC")
    fun observeReminderPreferences(): Flow<List<ReminderPreferenceEntity>>

    @Query("SELECT * FROM reminder_preferences")
    suspend fun getAllReminderPreferences(): List<ReminderPreferenceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReminderPreferencesIgnore(prefs: List<ReminderPreferenceEntity>)

    @Upsert
    suspend fun upsertReminderPreference(pref: ReminderPreferenceEntity)

    @Upsert
    suspend fun upsertReminderPreferences(prefs: List<ReminderPreferenceEntity>)

    // Audit Events
    @Query("SELECT * FROM audit_events ORDER BY createdAtMillis DESC LIMIT :limit")
    fun observeRecentAuditEvents(limit: Int = 100): Flow<List<AuditEventEntity>>

    @Query("SELECT * FROM audit_events ORDER BY createdAtMillis ASC")
    suspend fun getAllAuditEvents(): List<AuditEventEntity>

    @Upsert
    suspend fun insertAuditEvent(event: AuditEventEntity)

    @Upsert
    suspend fun insertAuditEvents(events: List<AuditEventEntity>)
}
