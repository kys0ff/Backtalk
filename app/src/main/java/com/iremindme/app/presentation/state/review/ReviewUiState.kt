package com.iremindme.app.presentation.state.review

import androidx.annotation.StringRes
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.InformationItemModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class ReviewTab {
    DUE,
    OVERDUE,
    UPCOMING,
    DORMANT
}

data class ReviewCardModel(
    val item: InformationItemModel,
    val policy: ReminderPolicyEntity,
    val isOverdue: Boolean
)

data class ReviewStatusMessage(
    @param:StringRes val messageRes: Int,
    val formatArg: Int? = null,
    val canUndo: Boolean = false
)

data class ReviewUiState(
    val selectedTab: ReviewTab = ReviewTab.DUE,
    val cards: ImmutableList<ReviewCardModel> = persistentListOf(),
    val dueCount: Int = 0,
    val overdueCount: Int = 0,
    val upcomingCount: Int = 0,
    val dormantCount: Int = 0,
    val statusMessage: ReviewStatusMessage? = null,
    val isLoading: Boolean = true
)
