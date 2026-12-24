package com.iremindme.app.common.pref

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "iremindme_datastore",
    produceMigrations = { context ->
        listOf(SharedPreferencesMigration(context, AppPreferences.PREFS_NAME))
    }
)

/**
 * Reactive Jetpack [DataStore] layer providing async Flow observation and safe
 * migration from [AppPreferences] while keeping synchronous callers compatible.
 */
class VaultPreferencesDataStore(private val context: Context) {

    val spaceSettingsJsonFlow: Flow<String> = context.vaultDataStore.data.map { prefs ->
        prefs[KEY_SPACE_SETTINGS_JSON] ?: "{}"
    }

    val hapticFeedbackEnabledFlow: Flow<Boolean> = context.vaultDataStore.data.map { prefs ->
        prefs[KEY_HAPTIC_FEEDBACK] ?: true
    }

    val recoveryEnvelopeJsonFlow: Flow<String?> = context.vaultDataStore.data.map { prefs ->
        prefs[KEY_RECOVERY_ENVELOPE_JSON]
    }

    val driveAccountEmailFlow: Flow<String?> = context.vaultDataStore.data.map { prefs ->
        prefs[KEY_DRIVE_ACCOUNT_EMAIL]
    }

    suspend fun setSpaceSettingsJson(value: String) {
        context.vaultDataStore.edit { it[KEY_SPACE_SETTINGS_JSON] = value }
    }

    suspend fun setRecoveryEnvelopeJson(value: String?) {
        context.vaultDataStore.edit { prefs ->
            if (value == null) prefs.remove(KEY_RECOVERY_ENVELOPE_JSON)
            else prefs[KEY_RECOVERY_ENVELOPE_JSON] = value
        }
    }

    suspend fun setDriveAccountEmail(email: String?) {
        context.vaultDataStore.edit { prefs ->
            if (email.isNullOrBlank()) prefs.remove(KEY_DRIVE_ACCOUNT_EMAIL)
            else prefs[KEY_DRIVE_ACCOUNT_EMAIL] = email
        }
    }

    companion object {
        val KEY_SPACE_SETTINGS_JSON = stringPreferencesKey(AppPreferences.KEY_SPACE_SETTINGS_JSON)
        val KEY_HAPTIC_FEEDBACK = booleanPreferencesKey(AppPreferences.KEY_HAPTIC_FEEDBACK)
        val KEY_RECOVERY_ENVELOPE_JSON = stringPreferencesKey("recovery_envelope_json")
        val KEY_DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
    }
}
