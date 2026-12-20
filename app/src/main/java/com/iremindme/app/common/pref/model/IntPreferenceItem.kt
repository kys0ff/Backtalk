package com.iremindme.app.common.pref.model

import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.edit

/**
 * Preference item for Integer values.
 */
class IntPreferenceItem(
    prefs: SharedPreferences,
    key: String,
    defaultValue: Int
) : BasePreferenceItem<Int>(prefs, key, defaultValue) {
    override val internalState: MutableState<Int> = mutableIntStateOf(readFromPrefs())

    override fun readFromPrefs(): Int = prefs.getInt(key, defaultValue)
    override fun writeToPrefs(value: Int) = prefs.edit { putInt(key, value) }
    override fun serialize(): String = value.toString()
    override fun deserialize(value: String) { this.value = value.toIntOrNull() ?: defaultValue }
}
