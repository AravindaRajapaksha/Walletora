package com.example.myapplication.walletora.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.myapplication.walletora.domain.model.AutoLockDuration
import com.example.myapplication.walletora.domain.model.DateFormatOption
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.ThemeMode
import com.example.myapplication.walletora.domain.model.WorkspaceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.walletoraPrefs: DataStore<Preferences> by preferencesDataStore(name = "walletora_preferences")

data class UserPreferencesSnapshot(
    val onboardingCompleted: Boolean = false,
    val displayName: String = "",
    val currency: String = Money.DEFAULT_CURRENCY,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dateFormat: DateFormatOption = DateFormatOption.DD_MMM_YYYY,
    val weekStartDayOfWeek: Int = 1,
    val hideBalances: Boolean = false,
    val safeToSpendHorizonDays: Int = 30,
    val fingerprintProtectionActivated: Boolean = false,
    val autoLockDuration: AutoLockDuration = AutoLockDuration.IMMEDIATE,
    val screenshotProtectionEnabled: Boolean = false,
    val lastBackupAtMillis: Long? = null,
    val activeWorkspaceMode: WorkspaceMode = WorkspaceMode.PERSONAL,
)

class AppPreferencesStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val CURRENCY = stringPreferencesKey("currency")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DATE_FORMAT = stringPreferencesKey("date_format")
        val WEEK_START_DAY = intPreferencesKey("week_start_day")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val SAFE_TO_SPEND_DAYS = intPreferencesKey("safe_to_spend_days")
        val FINGERPRINT_PROTECTION_ACTIVATED = booleanPreferencesKey("fingerprint_protection_activated")
        val AUTH_MIGRATED_FINGERPRINT_ONLY = booleanPreferencesKey("auth_migrated_fingerprint_only")
        val AUTO_LOCK_DURATION = stringPreferencesKey("auto_lock_duration")
        val SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val ACTIVE_WORKSPACE_MODE = stringPreferencesKey("active_workspace_mode")

        // Obsolete legacy authentication keys cleaned up safely during preference migration
        val LEGACY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val LEGACY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val LEGACY_PIN_SALT_B64 = stringPreferencesKey("pin_salt_b64")
        val LEGACY_PIN_HASH_B64 = stringPreferencesKey("pin_hash_b64")
        val LEGACY_FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val LEGACY_PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until")
    }

    val preferencesFlow: Flow<UserPreferencesSnapshot> = context.walletoraPrefs.data.map { prefs ->
        val rawAutoLock = prefs[Keys.AUTO_LOCK_DURATION]?.let {
            runCatching { AutoLockDuration.valueOf(it) }.getOrNull()
        }
        val normalizedAutoLock = when (rawAutoLock) {
            null -> AutoLockDuration.IMMEDIATE
            AutoLockDuration.FIFTEEN_MINUTES -> AutoLockDuration.FIVE_MINUTES
            else -> rawAutoLock
        }
        UserPreferencesSnapshot(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            currency = prefs[Keys.CURRENCY] ?: Money.DEFAULT_CURRENCY,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dateFormat = prefs[Keys.DATE_FORMAT]?.let { runCatching { DateFormatOption.valueOf(it) }.getOrNull() } ?: DateFormatOption.DD_MMM_YYYY,
            weekStartDayOfWeek = prefs[Keys.WEEK_START_DAY] ?: 1,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            safeToSpendHorizonDays = (prefs[Keys.SAFE_TO_SPEND_DAYS] ?: 30).coerceIn(1, 365),
            fingerprintProtectionActivated = prefs[Keys.FINGERPRINT_PROTECTION_ACTIVATED] ?: false,
            autoLockDuration = normalizedAutoLock,
            screenshotProtectionEnabled = prefs[Keys.SCREENSHOT_PROTECTION] ?: false,
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT],
            activeWorkspaceMode = prefs[Keys.ACTIVE_WORKSPACE_MODE]?.let {
                runCatching { WorkspaceMode.valueOf(it) }.getOrNull()
            } ?: WorkspaceMode.PERSONAL,
        )
    }

    suspend fun getSnapshot(): UserPreferencesSnapshot = preferencesFlow.first()

    /**
     * One-time safe migration from legacy PIN/device-credential authentication preferences
     * to the conditional fingerprint-only protection model. Never touches financial records.
     */
    suspend fun migrateLegacyAuthPreferencesIfNeeded() {
        context.walletoraPrefs.edit { prefs ->
            if (prefs[Keys.AUTH_MIGRATED_FINGERPRINT_ONLY] == true) return@edit
            val hadLegacyBiometricLock =
                prefs[Keys.LEGACY_APP_LOCK_ENABLED] == true && prefs[Keys.LEGACY_BIOMETRIC_ENABLED] == true

            if (hadLegacyBiometricLock && prefs[Keys.FINGERPRINT_PROTECTION_ACTIVATED] != true) {
                prefs[Keys.FINGERPRINT_PROTECTION_ACTIVATED] = true
            }

            // Normalize legacy 15-minute duration if present; preserve any other user choice
            if (prefs[Keys.AUTO_LOCK_DURATION] == AutoLockDuration.FIFTEEN_MINUTES.name) {
                prefs[Keys.AUTO_LOCK_DURATION] = AutoLockDuration.FIVE_MINUTES.name
            }

            // Cleanly remove obsolete PIN & generic lock keys
            prefs.remove(Keys.LEGACY_APP_LOCK_ENABLED)
            prefs.remove(Keys.LEGACY_BIOMETRIC_ENABLED)
            prefs.remove(Keys.LEGACY_PIN_SALT_B64)
            prefs.remove(Keys.LEGACY_PIN_HASH_B64)
            prefs.remove(Keys.LEGACY_FAILED_PIN_ATTEMPTS)
            prefs.remove(Keys.LEGACY_PIN_LOCKOUT_UNTIL)

            prefs[Keys.AUTH_MIGRATED_FINGERPRINT_ONLY] = true
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.walletoraPrefs.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setDisplayName(name: String) {
        context.walletoraPrefs.edit { it[Keys.DISPLAY_NAME] = name.trim() }
    }

    suspend fun setCurrency(currency: String) {
        context.walletoraPrefs.edit { it[Keys.CURRENCY] = currency.trim().ifBlank { Money.DEFAULT_CURRENCY } }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.walletoraPrefs.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDateFormat(format: DateFormatOption) {
        context.walletoraPrefs.edit { it[Keys.DATE_FORMAT] = format.name }
    }

    suspend fun setWeekStartDay(dayOfWeek: Int) {
        context.walletoraPrefs.edit { it[Keys.WEEK_START_DAY] = dayOfWeek.coerceIn(1, 7) }
    }

    suspend fun setHideBalances(hide: Boolean) {
        context.walletoraPrefs.edit { it[Keys.HIDE_BALANCES] = hide }
    }

    suspend fun setSafeToSpendHorizonDays(days: Int) {
        context.walletoraPrefs.edit { it[Keys.SAFE_TO_SPEND_DAYS] = days.coerceIn(1, 365) }
    }

    suspend fun setFingerprintProtectionActivated(activated: Boolean) {
        context.walletoraPrefs.edit { it[Keys.FINGERPRINT_PROTECTION_ACTIVATED] = activated }
    }

    suspend fun setAutoLockDuration(duration: AutoLockDuration) {
        val normalized = if (duration == AutoLockDuration.FIFTEEN_MINUTES) AutoLockDuration.FIVE_MINUTES else duration
        context.walletoraPrefs.edit { it[Keys.AUTO_LOCK_DURATION] = normalized.name }
    }

    suspend fun setScreenshotProtection(enabled: Boolean) {
        context.walletoraPrefs.edit { it[Keys.SCREENSHOT_PROTECTION] = enabled }
    }

    suspend fun setLastBackupAtMillis(timestamp: Long) {
        context.walletoraPrefs.edit { it[Keys.LAST_BACKUP_AT] = timestamp }
    }

    suspend fun setActiveWorkspaceMode(mode: WorkspaceMode) {
        context.walletoraPrefs.edit { it[Keys.ACTIVE_WORKSPACE_MODE] = mode.name }
    }

    suspend fun clearAllPreferencesForReset() {
        context.walletoraPrefs.edit { it.clear() }
    }
}
