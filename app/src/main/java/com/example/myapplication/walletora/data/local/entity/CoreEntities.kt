package com.example.myapplication.walletora.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.myapplication.walletora.domain.model.AccountGroup
import com.example.myapplication.walletora.domain.model.AccountType
import com.example.myapplication.walletora.domain.model.AutoLockDuration
import com.example.myapplication.walletora.domain.model.CardType
import com.example.myapplication.walletora.domain.model.CategoryType
import com.example.myapplication.walletora.domain.model.DateFormatOption
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.ThemeMode
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: String = "default_user",
    val displayName: String = "",
    val defaultCurrency: String = Money.DEFAULT_CURRENCY,
    val weekStartDayOfWeek: Int = 1, // ISO Monday = 1
    val onboardingCompleted: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: String = "default_settings",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dateFormat: DateFormatOption = DateFormatOption.DD_MMM_YYYY,
    val hideBalancesByDefault: Boolean = false,
    val safeToSpendHorizonDays: Int = 30,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val screenshotProtectionEnabled: Boolean = false,
    val autoLockDuration: AutoLockDuration = AutoLockDuration.IMMEDIATE,
    val lastBackupAtMillis: Long? = null,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["accountType"]),
        Index(value = ["accountGroup"]),
        Index(value = ["isSystem", "isArchived"]),
    ],
)
data class AccountEntity(
    @PrimaryKey val id: String,
    val bankName: String,
    val nickname: String,
    val accountType: AccountType,
    val accountGroup: AccountGroup,
    val currency: String = Money.DEFAULT_CURRENCY,
    val openingBalanceDateMillis: Long,
    val maskedAccountEnding: String? = null,
    val colorHex: Long = 0xFF3730A3,
    val notes: String? = null,
    // Credit card specific fields (nullable for non-credit accounts)
    val creditLimitMinor: Long? = null,
    val statementDayOfMonth: Int? = null,
    val paymentDueDayOfMonth: Int? = null,
    val manualStatementBalanceMinor: Long? = null,
    val manualMinimumPaymentMinor: Long? = null,
    val isDefaultCashWallet: Boolean = false,
    val isArchived: Boolean = false,
    val isSystem: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["linkedAccountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["linkedAccountId"]),
        Index(value = ["cardType"]),
    ],
)
data class CardEntity(
    @PrimaryKey val id: String,
    val cardNickname: String,
    val linkedAccountId: String,
    val cardType: CardType,
    val cardNetwork: String? = null,
    val lastFourDigits: String? = null, // Never store full card numbers, CVV, or PIN
    val colorHex: Long = 0xFF3730A3,
    val isArchived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["categoryType", "isArchived"]),
    ],
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryType: CategoryType,
    val iconKey: String,
    val colorHex: Long,
    val isDefault: Boolean = false,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)
