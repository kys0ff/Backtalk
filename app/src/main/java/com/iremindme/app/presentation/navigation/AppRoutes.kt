package com.iremindme.app.presentation.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.iremindme.app.R
import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable
    data object Spaces : Route

    @Serializable
    data object Review : Route

    @Serializable
    data object Library : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data class SettingsCategory(val category: String) : Route

    @Serializable
    data object Onboarding : Route

    @Serializable
    data object CameraCapture : Route

    @Serializable
    data class ImagePreview(val imagePath: String) : Route

    @Serializable
    data object Changelog : Route

    @Serializable
    data object License : Route

    @Serializable
    data object PrivacyPolicy : Route

    @Serializable
    data object TermsOfUse : Route

    @Serializable
    data object SecurityRecovery : Route

    @Serializable
    data object MessagesHub : Route

    @Serializable
    data object CrashLogHistory : Route

    @Serializable
    data object Statistics : Route

    @Serializable
    data class SpaceTimeline(
        val spaceId: String,
        val highlightItemId: String? = null,
    ) : Route

    @Serializable
    data class NoteEditor(
        val spaceId: String,
        val itemId: String? = null,
        val initialTitle: String? = null,
        val initialBody: String? = null,
    ) : Route
}

enum class TopLevelDestination(
    val route: Route,
    @get:StringRes val labelRes: Int,
    @get:DrawableRes val iconRes: Int,
) {
    SPACES(
        route = Route.Spaces,
        labelRes = R.string.nav_spaces,
        iconRes = R.drawable.round_chat_bubble_outline_24,
    ),
    REVIEW(
        route = Route.Review,
        labelRes = R.string.nav_review,
        iconRes = R.drawable.round_access_alarm_24,
    ),
    LIBRARY(
        route = Route.Library,
        labelRes = R.string.nav_library,
        iconRes = R.drawable.round_docs_24,
    ),
    SETTINGS(
        route = Route.Settings,
        labelRes = R.string.nav_settings,
        iconRes = R.drawable.round_settings_24,
    ),
}
