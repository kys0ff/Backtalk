package com.iremindme.app.common.pref.model

import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit

private const val TAG = "EnumPreferenceItem"

/**
 * Preference item for Enum values.
 */
class EnumPreferenceItem<E : Enum<E>>(
    prefs: SharedPreferences,
    key: String,
    defaultValue: E,
    private val enumClass: Class<E>
) : BasePreferenceItem<E>(prefs, key, defaultValue) {
    override val internalState: MutableState<E> = mutableStateOf(readFromPrefs())

    override fun readFromPrefs(): E {
        val name = prefs.getString(key, defaultValue.name) ?: defaultValue.name
        return try {
            java.lang.Enum.valueOf(enumClass, name)
        } catch (e: Exception) {
            // A preference written by a version that knew more enum constants must not crash startup
            Log.w(TAG, "Stored $key is not a ${enumClass.simpleName}, falling back to the default", e)
            defaultValue
        }
    }

    override fun writeToPrefs(value: E) = prefs.edit { putString(key, value.name) }
    override fun serialize(): String = value.name
    override fun deserialize(value: String) {
        this.value = try {
            java.lang.Enum.valueOf(enumClass, value)
        } catch (e: Exception) {
            Log.w(TAG, "Imported $value is not a ${enumClass.simpleName}, falling back to the default", e)
            defaultValue
        }
    }
}