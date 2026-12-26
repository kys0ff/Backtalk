package com.iremindme.app.presentation.viewmodel

import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesHubFilterTest {

    private fun msg(
        body: String,
        isSaved: Boolean = false,
        reminderId: String? = null
    ) = CapturedMessageEntity(
        id = "id_${body.hashCode()}",
        source = CapturedMessageSource.SMS,
        sender = "Sender",
        conversationTitle = "Thread",
        body = body,
        receivedAt = 1_000L,
        isSavedToVault = isSaved,
        reminderItemId = reminderId
    )

    @Test
    fun `matches codes links unsaved reminded and all filters`() {
        val otpMsg = msg("Your verification code is 482913")
        val shortOtpMsg = msg("PIN: 4829 for login")
        val linkMsg = msg("Check https://example.com/docs for details")
        val savedRemindedMsg = msg("Pick up groceries", isSaved = true, reminderId = "item_1")

        assertTrue(MessagesHubViewModel.matchesFilter(otpMsg, MessagesHubFilter.ALL))
        assertTrue(MessagesHubViewModel.matchesFilter(otpMsg, MessagesHubFilter.CODES))
        assertTrue(MessagesHubViewModel.matchesFilter(shortOtpMsg, MessagesHubFilter.CODES))
        assertFalse(MessagesHubViewModel.matchesFilter(savedRemindedMsg, MessagesHubFilter.CODES))

        assertTrue(MessagesHubViewModel.matchesFilter(linkMsg, MessagesHubFilter.LINKS))
        assertFalse(MessagesHubViewModel.matchesFilter(otpMsg, MessagesHubFilter.LINKS))

        assertTrue(MessagesHubViewModel.matchesFilter(otpMsg, MessagesHubFilter.UNSAVED))
        assertFalse(MessagesHubViewModel.matchesFilter(savedRemindedMsg, MessagesHubFilter.UNSAVED))

        assertTrue(MessagesHubViewModel.matchesFilter(savedRemindedMsg, MessagesHubFilter.REMINDED))
        assertFalse(MessagesHubViewModel.matchesFilter(otpMsg, MessagesHubFilter.REMINDED))
    }

    @Test
    fun `filter counts describe the current message set`() {
        val messages = listOf(
            msg("Your verification code is 482913"),
            msg("Check https://example.com/docs for details", isSaved = true),
            msg("Pick up groceries", isSaved = true, reminderId = "item_1")
        )

        val counts = MessagesHubViewModel.filterCounts(messages)

        assertEquals(3, counts[MessagesHubFilter.ALL])
        assertEquals(1, counts[MessagesHubFilter.UNSAVED])
        assertEquals(1, counts[MessagesHubFilter.REMINDED])
        assertEquals(1, counts[MessagesHubFilter.CODES])
        assertEquals(1, counts[MessagesHubFilter.LINKS])
    }
}
