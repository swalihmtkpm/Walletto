package com.walletto.mt.core.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.walletto.mt.core.database.UserScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.wallettoPrefsDataStore by preferencesDataStore(name = "walletto_preferences")

object AuthMode {
    const val UNDECIDED = "UNDECIDED"
    const val GUEST = "GUEST"
    const val GOOGLE = "GOOGLE"
}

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
    val profilePhotoUri: String = "",
    val notifyPendingEarnings: Boolean = true,
    val notifyOverduePayments: Boolean = true,
    val notifyDebtRepayments: Boolean = true,
    val notifySavingsGoals: Boolean = true,
    val notifyBudgetWarnings: Boolean = true,
    val notifyMonthlySummary: Boolean = true,
    val backupRemindersEnabled: Boolean = true,
    val lastBackupMillis: Long = 0L,
    // Offline-persisted Authentication & Cloud Sync state
    val authMode: String = AuthMode.UNDECIDED,
    val activeUserId: String = UserScope.GUEST,
    val userEmail: String = "",
    val accountCreatedAtMillis: Long = 0L,
    val lastSyncMillis: Long = 0L
) {
    val isGoogleSignedIn: Boolean get() = authMode == AuthMode.GOOGLE && activeUserId != UserScope.GUEST
}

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
        val PROFILE_PHOTO_URI = stringPreferencesKey("profile_photo_uri")
        val NOTIFY_PENDING = booleanPreferencesKey("notify_pending")
        val NOTIFY_OVERDUE = booleanPreferencesKey("notify_overdue")
        val NOTIFY_DEBTS = booleanPreferencesKey("notify_debts")
        val NOTIFY_SAVINGS = booleanPreferencesKey("notify_savings")
        val NOTIFY_BUDGETS = booleanPreferencesKey("notify_budgets")
        val NOTIFY_MONTHLY = booleanPreferencesKey("notify_monthly")
        val BACKUP_REMINDERS = booleanPreferencesKey("backup_reminders")
        val LAST_BACKUP = longPreferencesKey("last_backup")
        val AUTH_MODE = stringPreferencesKey("auth_mode")
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val ACCOUNT_CREATED_AT = longPreferencesKey("account_created_at")
        val LAST_SYNC = longPreferencesKey("last_sync")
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
            profilePhotoUri = prefs[Keys.PROFILE_PHOTO_URI] ?: "",
            notifyPendingEarnings = prefs[Keys.NOTIFY_PENDING] ?: true,
            notifyOverduePayments = prefs[Keys.NOTIFY_OVERDUE] ?: true,
            notifyDebtRepayments = prefs[Keys.NOTIFY_DEBTS] ?: true,
            notifySavingsGoals = prefs[Keys.NOTIFY_SAVINGS] ?: true,
            notifyBudgetWarnings = prefs[Keys.NOTIFY_BUDGETS] ?: true,
            notifyMonthlySummary = prefs[Keys.NOTIFY_MONTHLY] ?: true,
            backupRemindersEnabled = prefs[Keys.BACKUP_REMINDERS] ?: true,
            lastBackupMillis = prefs[Keys.LAST_BACKUP] ?: 0L,
            authMode = prefs[Keys.AUTH_MODE] ?: AuthMode.UNDECIDED,
            activeUserId = prefs[Keys.ACTIVE_USER_ID] ?: UserScope.GUEST,
            userEmail = prefs[Keys.USER_EMAIL] ?: "",
            accountCreatedAtMillis = prefs[Keys.ACCOUNT_CREATED_AT] ?: 0L,
            lastSyncMillis = prefs[Keys.LAST_SYNC] ?: 0L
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

    suspend fun setProfilePhotoUri(uri: String) {
        context.wallettoPrefsDataStore.edit { it[Keys.PROFILE_PHOTO_URI] = uri.trim() }
    }

    suspend fun setBackupRemindersEnabled(enabled: Boolean) {
        context.wallettoPrefsDataStore.edit { it[Keys.BACKUP_REMINDERS] = enabled }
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

    suspend fun persistGoogleSession(
        uid: String,
        displayName: String,
        email: String,
        photoUrl: String,
        createdAtMillis: Long
    ) {
        context.wallettoPrefsDataStore.edit {
            it[Keys.AUTH_MODE] = AuthMode.GOOGLE
            it[Keys.ACTIVE_USER_ID] = uid
            if (displayName.isNotBlank()) it[Keys.PROFILE_NAME] = displayName
            it[Keys.USER_EMAIL] = email
            if (photoUrl.isNotBlank()) it[Keys.PROFILE_PHOTO_URI] = photoUrl
            if (createdAtMillis > 0L) it[Keys.ACCOUNT_CREATED_AT] = createdAtMillis
        }
    }

    suspend fun persistGuestSession() {
        context.wallettoPrefsDataStore.edit {
            it[Keys.AUTH_MODE] = AuthMode.GUEST
            it[Keys.ACTIVE_USER_ID] = UserScope.GUEST
            it[Keys.USER_EMAIL] = ""
            if ((it[Keys.PROFILE_NAME] ?: "").isBlank()) {
                it[Keys.PROFILE_NAME] = "Guest Account"
            }
        }
    }

    suspend fun clearSessionToWelcome() {
        context.wallettoPrefsDataStore.edit {
            it[Keys.AUTH_MODE] = AuthMode.UNDECIDED
            it[Keys.ACTIVE_USER_ID] = UserScope.GUEST
            it[Keys.USER_EMAIL] = ""
            it[Keys.PROFILE_PHOTO_URI] = ""
        }
    }

    suspend fun setLastSyncMillis(millis: Long) {
        context.wallettoPrefsDataStore.edit { it[Keys.LAST_SYNC] = millis }
    }
}
