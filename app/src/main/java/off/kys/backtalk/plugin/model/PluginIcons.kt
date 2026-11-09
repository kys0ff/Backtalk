package off.kys.backtalk.plugin.model

/**
 * Drawable names, as plugins spell them and as the renderer resolves them. A plugin asks for an icon
 * by name and the app looks it up in its own resources, so an unknown name can only fall back, never
 * crash.
 */
object PluginIcons {
    const val DEFAULT = "round_thread_24px"
    const val CHAT = "round_chat_bubble_outline_24"
    const val COPY = "round_content_copy_24"
    const val SHARE = "round_share_24"
    const val IMAGE = "round_image_24"
    const val VOICE = "round_keyboard_voice_24"
    const val PERSON = "round_person_24"
    const val SCROLL = "round_arrow_downward_24"
}
