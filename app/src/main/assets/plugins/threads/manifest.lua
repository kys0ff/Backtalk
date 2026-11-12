-- Backtalk view mode: Threads
--
-- The manifest is the only file the app reads before you open a view mode: it decides the menu entry,
-- the options you are asked about, and which module draws the feed and which draws one message. It
-- returns a table rather than setting a global, because nothing about a plugin should be a side effect
-- of running its code.

return {
    id = "threads",
    title = "@string/threads_title",
    description = "@string/onboarding_threads_desc",
    -- The package draws its own menu glyph: `asset:` names a vector inside `assets/`, so a view mode can
    -- look like itself instead of borrowing one of the app's icons.
    icon = "asset:thread.svg",
    order = 10,
    enabledByDefault = true,
    apiVersion = 1,
    entries = {
        feed = { module = "feed", handler = "build" },
        detail = { module = "detail", handler = "build" },
    },
    options = {
        {
            key = "feed_lines",
            kind = "number",
            label = "@string/threads_option_feed_lines",
            default = 5,
            min = 1,
            max = 40,
            integral = true,
        },
        {
            key = "feed_style",
            kind = "enum",
            label = "@string/threads_option_feed_style",
            default = "body",
            choices = {
                { value = "body", label = "@string/threads_option_feed_style_body" },
                { value = "lead", label = "@string/threads_option_feed_style_lead" },
                { value = "caption", label = "@string/threads_option_feed_style_caption" },
            },
        },
        {
            key = "show_media",
            kind = "boolean",
            label = "@string/threads_option_show_media",
            default = true,
        },
    },
}
