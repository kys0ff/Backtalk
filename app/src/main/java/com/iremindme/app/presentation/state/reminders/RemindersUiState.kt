package com.iremindme.app.presentation.state.reminders

import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import com.iremindme.app.data.local.entity.ScheduledMessageEntity

/**
 * UI state for the reminders management screen.
 */
data class RemindersUiState(
    val reminders: PersistentList<ScheduledMessageEntity> = persistentListOf(),
    val isLoading: Boolean = false
)
