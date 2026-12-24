package com.iremindme.app.common.pref

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class VaultPreferencesDataStoreTest {

    @Test
    fun `stores and clears recovery envelope and drive account reactively`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = VaultPreferencesDataStore(context)

        store.setRecoveryEnvelopeJson("""{"version":1}""")
        store.setDriveAccountEmail("user@example.com")

        assertEquals("""{"version":1}""", store.recoveryEnvelopeJsonFlow.first())
        assertEquals("user@example.com", store.driveAccountEmailFlow.first())

        store.setRecoveryEnvelopeJson(null)
        store.setDriveAccountEmail(null)

        assertNull(store.recoveryEnvelopeJsonFlow.first())
        assertNull(store.driveAccountEmailFlow.first())
    }
}
