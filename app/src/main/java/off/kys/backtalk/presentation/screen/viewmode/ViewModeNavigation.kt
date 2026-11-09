package off.kys.backtalk.presentation.screen.viewmode

import cafe.adriel.voyager.navigator.Navigator

/**
 * How a view mode is placed on the back stack.
 *
 * Voyager identifies a screen by [cafe.adriel.voyager.core.screen.Screen.key], and one key owns exactly one
 * lifecycle owner, `ViewModelStore` and saved-state bundle. Two view modes sharing a key would share all of
 * that, so the feed and a conversation would get the same ViewModel and the conversation would never ask for
 * its focus. The key is therefore derived from what the screen shows.
 */

// The focus of a plugin's feed, which is also how an omitted `focus` reaches the screen.
const val NO_FOCUS = ""

/**
 * The identity of one document. The trailing separator is what keeps every key mutually non-prefixing:
 * `Navigator.dispose` drops saved state by `startsWith(screen.key)`, so a feed key must not also match the
 * keys of the conversations opened from it. Plugin ids and message ids never contain this character.
 */
fun viewModeKey(pluginId: String, focusId: String?): String =
    "viewmode/$pluginId/${focusId?.takeIf { it.isNotEmpty() } ?: NO_FOCUS}#"

internal sealed interface ViewModeNavigation {
    /** Already the screen the user is looking at. */
    data object Stay : ViewModeNavigation

    data class Push(val pluginId: String, val focusId: String?) : ViewModeNavigation

    /** Already on the stack below the top: go back to it instead of opening a second copy. */
    data class JumpTo(val key: String) : ViewModeNavigation
}

internal fun navigationFor(
    onStack: List<String>,
    pluginId: String,
    focusId: String?
): ViewModeNavigation {
    val key = viewModeKey(pluginId, focusId)
    return when {
        onStack.lastOrNull() == key -> ViewModeNavigation.Stay
        key in onStack -> ViewModeNavigation.JumpTo(key)
        else -> ViewModeNavigation.Push(pluginId, focusId)
    }
}

/**
 * Opens a view mode without ever putting the same document on the stack twice. The membership check comes
 * first on purpose: `popUntil` pops while its predicate is false, so asking it for a screen that is not
 * there would empty the stack down to its root.
 */
fun openViewMode(navigator: Navigator, pluginId: String, focusId: String?) {
    when (val decision = navigationFor(navigator.items.map { it.key }, pluginId, focusId)) {
        ViewModeNavigation.Stay -> Unit
        is ViewModeNavigation.Push ->
            navigator.push(ViewModeScreen(decision.pluginId, decision.focusId))

        is ViewModeNavigation.JumpTo ->
            navigator.popUntil { screen -> screen.key == decision.key }
    }
}
