package com.iremindme.app.common.pref

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ItemReactionsStoreTest {

    private lateinit var preferences: AppPreferences

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        preferences = AppPreferences(context)
        preferences.clearAll()
    }

    @Test
    fun `toggleReaction adds and removes reaction keys cleanly`() {
        val added = ItemReactionsStore.toggleReaction(preferences, "item-1", "done")
        assertEquals(listOf("done"), added["item-1"])

        val addedSecond = ItemReactionsStore.toggleReaction(preferences, "item-1", "star")
        assertEquals(listOf("done", "star"), addedSecond["item-1"])

        val removedFirst = ItemReactionsStore.toggleReaction(preferences, "item-1", "done")
        assertEquals(listOf("star"), removedFirst["item-1"])

        val removedLast = ItemReactionsStore.toggleReaction(preferences, "item-1", "star")
        assertTrue(removedLast.isEmpty())
    }

    @Test
    fun `decode handles blank and malformed json safely`() {
        assertTrue(ItemReactionsStore.decode("").isEmpty())
        assertTrue(ItemReactionsStore.decode("{not-json").isEmpty())
        assertEquals(
            mapOf("a" to listOf("idea")),
            ItemReactionsStore.decode("""{"a":["idea"]}""")
        )
    }
}
