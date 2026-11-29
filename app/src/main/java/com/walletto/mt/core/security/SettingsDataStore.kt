package com.walletto.mt.core.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.wallettoPrefsDataStore by preferencesDataStore(name = "walletto_preferences")

data class UserPreferences(
    val isDarkMode: Boolean = true,
    val hideBalances: Boolean = false,
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val biometricEnabled: Boolean = false,
    val autoLockEnabled: Boolean = true,
    val languageCode: String = "en",
    val profileName: String = "Personal Account",
    val notifyPendingEarnings: Boolean = true,
    val notifyOverduePayments: Boolean = true,
    val notifyDebtRepayments: Boolean = true,
    val notifySavingsGoals: Boolean = true,
    val notifyBudgetWarnings: Boolean = true,
    val notifyMonthlySummary: Boolean = true,
    val lastBackupMillis: Long = 0L
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_LOCK = booleanPreferencesKey("auto_lock")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val NOTIFY_PENDING = booleanPreferencesKey("notify_pending")
        val NOTIFY_OVERDUE = booleanPreferencesKey("notify_overdue")
        val NOTIFY_DEBTS = booleanPreferencesKey("notify_debts")
        val NOTIFY_SAVINGS = booleanPreferencesKey("notify_savings")
        val NOTIFY_BUDGETS = booleanPreferencesKey("notify_budgets")
        val NOTIFY_MONTHLY = booleanPreferencesKey("notify_monthly")
        val LAST_BACKUP = longPreferencesKey("last_backup")
    }

    val preferencesFlow: Flow<UserPreferences> = context.wallettoPrefsDataStore.data.map { prefs ->
        UserPreferences(
            isDarkMode = prefs[Keys.DARK_MODE] ?: true,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            autoLockEnabled = prefs[Keys.AUTO_LOCK] ?: true,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            profileName = prefs[Keys.PROFILE_NAME] ?: "Personal Account",
            notifyPendingEarnings = prefs[Keys.NOTIFY_PENDING] ?: true,
            notifyOverduePayments = prefs[Keys.NOTIFY_OVERDUE] ?: true,
            notifyDebtRepayments = prefs[Keys.NOTIFY_DEBTS] ?: true,
            notifySavingsGoals = prefs[Keys.NOTIFY_SAVINGS] ?: true,
            notifyBudgetWarnings = prefs[Keys.NOTIFY_BUDGETS] ?: true,
            notifyMonthlySummary = prefs[Keys.NOTIFY_MONTHLY] ?: true,
            lastBackupMillis = prefs[Keys.LAST_BACKUP] ?: 0L
        )
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.wallettoPrefsDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setHideBalances(hidden: Boolean) {
        context.wallettoPrefsDataStore.edit { it[Keys.HIDE_BALANCES] = hidden }
    }

    suspend fun setPin(pin: String) {
        val result = SecurityManager.hashPin(pin)
        context.wallettoPrefsDataStore.edit {
            it[Keys.PIN_ENABLED] = true
            it[Keys.PIN_HASH] = result.hashBase64
            it[Keys.PIN_SALT] = result.saltBase64
        }
    }

    suspend fun disablePin() {
        context.wallettoPrefsDataStore.edit {
            it[Keys.PIN_ENABLED] = false
            it[Keys.PIN_HASH] = ""
            it[Keys.PIN_SALT] = ""
            it[Keys.BIOMETRIC_ENABLED] = false
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.wallettoPrefsDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAutoLockEnabled(enabled: Boolean) {
        context.wallettoPrefsDataStore.edit { it[Keys.AUTO_LOCK] = enabled }
    }

    suspend fun setLanguageCode(code: String) {
        context.wallettoPrefsDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setProfileName(name: String) {
        context.wallettoPrefsDataStore.edit { it[Keys.PROFILE_NAME] = name.trim().ifEmpty { "Personal Account" } }
    }

    suspend fun updateNotificationSetting(category: String, enabled: Boolean) {
        context.wallettoPrefsDataStore.edit {
            when (category) {
                "pending" -> it[Keys.NOTIFY_PENDING] = enabled
                "overdue" -> it[Keys.NOTIFY_OVERDUE] = enabled
                "debts" -> it[Keys.NOTIFY_DEBTS] = enabled
                "savings" -> it[Keys.NOTIFY_SAVINGS] = enabled
                "budgets" -> it[Keys.NOTIFY_BUDGETS] = enabled
                "monthly" -> it[Keys.NOTIFY_MONTHLY] = enabled
            }
        }
    }

    suspend fun setLastBackupMillis(millis: Long) {
        context.wallettoPrefsDataStore.edit { it[Keys.LAST_BACKUP] = millis }
    }
}
