package com.iremindme.app.common.pref

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AppPreferencesMigrationTest {

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
        context.getSharedPreferences(AppPreferences.LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
    }

    @Test
    fun `migrates legacy preferences once into iremindme_settings`() {
        context.getSharedPreferences(AppPreferences.LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) {
                putBoolean(AppPreferences.KEY_AMOLED_MODE, true)
                putString(AppPreferences.KEY_CUSTOM_DATE_FORMAT, "dd/MM/yyyy")
                putBoolean(AppPreferences.KEY_FIRST_LAUNCH, false)
            }

        val prefs = AppPreferences(context)
        assertTrue(prefs.amoledMode)
        assertEquals("dd/MM/yyyy", prefs.customDateFormat)
        assertFalse(prefs.firstLaunch)

        val newStore = context.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        assertTrue(newStore.getBoolean(AppPreferences.KEY_AMOLED_MODE, false))
        assertEquals("dd/MM/yyyy", newStore.getString(AppPreferences.KEY_CUSTOM_DATE_FORMAT, null))
    }
}
