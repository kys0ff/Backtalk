package com.iremindme.app.domain.use_case

import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import off.kys.github_app_updater_lib.model.updater.UpdateResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckAppUpdateTest {

    @Test
    fun `checkAppUpdate invokes onUpdateAvailable when newer release exists`() = runTest {
        var capturedRepo: String? = null
        var capturedVersion: String? = null
        val fakeResult = mockk<UpdateResult>(relaxed = true)

        val useCase = CheckAppUpdate(
            currentVersion = "0.1.3",
            isFDroid = false,
            updateChecker = { repo, version, onAvailable, _ ->
                capturedRepo = repo
                capturedVersion = version
                onAvailable(fakeResult)
            }
        )
        var updateAvailable = false

        useCase(
            onUpdateAvailable = { updateAvailable = true },
            onUpToDate = { updateAvailable = false }
        )

        assertTrue(updateAvailable)
        assertEquals("dheeraz101/iRemindMe", capturedRepo)
        assertEquals("0.1.3", capturedVersion)
    }

    @Test
    fun `checkAppUpdate skips check and invokes onUpToDate for fdroid`() = runTest {
        var checkerCalled = false
        val useCase = CheckAppUpdate(
            currentVersion = "0.1.3",
            isFDroid = true,
            updateChecker = { _, _, _, _ -> checkerCalled = true }
        )
        var upToDateCalled = false

        useCase(
            onUpdateAvailable = { upToDateCalled = false },
            onUpToDate = { upToDateCalled = true }
        )

        assertFalse(checkerCalled)
        assertTrue(upToDateCalled)
    }

    @Test
    fun `checkAppUpdate falls back to onUpToDate on failure`() = runTest {
        val useCase = CheckAppUpdate(
            currentVersion = "0.1.3",
            isFDroid = false,
            updateChecker = { _, _, _, _ -> error("offline") }
        )
        var upToDateCalled = false

        useCase(
            onUpdateAvailable = { upToDateCalled = false },
            onUpToDate = { upToDateCalled = true }
        )

        assertTrue(upToDateCalled)
    }
}
