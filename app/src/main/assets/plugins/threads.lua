-- Backtalk view mode: Threads
--
-- The alternative reading of your journal that the app used to hardcode, reimplemented as a plugin.
-- It is also the reference example of the plugin API: read-only access to the messages, and a view
-- document the app draws with its own widgets, in your language, with your date formats.
--
-- Grouping rules, kept exactly as the app shipped them for years:
--   * messages are read oldest first;
--   * a reply joins the group whose *first* message it replies to;
--   * otherwise it joins the newest group while it stays inside host.timeGap() of that group's last
--     message (only the last group is ever considered);
--   * anything else opens a new group, and the feed shows the newest group first.
--
-- Tapping a card opens that whole group as a post; tapping a reply or a quote inside one opens the
-- subtree below it, which is what those rows did before the app read its threads from a script.
--
-- Nothing in the API knows what a thread is. The host hands out the journal and an index of it by field,
-- and every relation drawn here - replies, subtrees, the grouping itself - is this script composing those
-- tools into the shape it wants.
--
-- What the user may change about the feed is declared in `meta.options` and read back through `config`,
-- which answers one key at a time. A plugin only ever reads: the app asks, the user answers, and the
-- answers arrive with every build, so a value cannot change underneath a document half built.

meta = {
    id = "threads",
    title = "@string/threads_title",
    description = "@string/onboarding_threads_desc",
    icon = "round_thread_24px",
    order = 10,
    enabledByDefault = true,
    apiVersion = 2,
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

local PLUGIN = "threads"
local EMPTY = {}

-- Sorting has to be stable and table.sort is not, so the journal's incoming order (seq) breaks ties
-- exactly like the stable sort the app used before.
local function by_time(messages)
    local sorted = {}
    for index = 1, #messages do
        sorted[index] = messages[index]
    end
    table.sort(sorted, function(a, b)
        if a.timestamp == b.timestamp then
            return a.seq < b.seq
        end
        return a.timestamp < b.timestamp
    end)
    return sorted
end

local function index_by_id(messages)
    local by_id = {}
    for _, message in ipairs(messages) do
        by_id[message.id] = message
    end
    return by_id
end

--- Every message hanging below this one, transitively, walked without recursion. The API has no notion
--- of a thread: journal.groupedBy("repliedToId") hands out the journal indexed by a field and keyed by
--- the parent's id, and the tree a thread is gets built here.
local function subtree_of(root_id, children)
    local stack = { root_id }
    local seen = { [root_id] = true }
    local below = {}

    while #stack > 0 do
        local current = table.remove(stack)
        for _, child in ipairs(children[current] or EMPTY) do
            if not seen[child.id] then
                seen[child.id] = true
                below[#below + 1] = child
                stack[#stack + 1] = child.id
            end
        end
    end

    return below
end

local function group_messages(messages)
    local groups = {}

    for _, message in ipairs(messages) do
        local placed = false

        if message.repliedToId then
            for _, group in ipairs(groups) do
                if group[1].id == message.repliedToId then
                    group[#group + 1] = message
                    placed = true
                    break
                end
            end
        end

        if not placed then
            local last = groups[#groups]
            if last and message.timestamp - last[#last].timestamp < host.timeGap() then
                last[#last + 1] = message
                placed = true
            end
        end

        if not placed then
            groups[#groups + 1] = { message }
        end
    end

    return groups
end

--- The messages hanging below a thread head. A thread is wider than its reply tree: the grouping also
--- joins messages that simply follow one another inside the gap, so the conversation a feed card stands
--- for is the whole group, not only the messages that quote it. A message that heads no group - a reply
--- or a quoted note - opens its own subtree, exactly as it did when it was tapped from inside one.
local function thread_replies(root_id, messages, children)
    for _, group in ipairs(group_messages(messages)) do
        if group[1].id == root_id then
            local below = {}
            for index = 2, #group do
                below[#below + 1] = group[index]
            end
            return below
        end
    end
    return by_time(subtree_of(root_id, children))
end

local function replies_label(count)
    return {
        act = "label",
        label = { text = "@string/threads_replies_count", args = { count } },
    }
end

--- The row of icons under a message: how many replies it has, then copy and share.
local function feed_actions(group)
    return {
        replies_label(#group - 1),
        { act = "copy", from = group[1].id, label = "@string/common_copy" },
        { act = "share", from = group[1].id, label = "@string/common_share" },
    }
end

local function reply_actions(message, children)
    local count = #subtree_of(message.id, children)
    local opening = count > 0 and {
        act = "open",
        plugin = PLUGIN,
        focus = message.id,
        label = { text = "@string/threads_replies_count", args = { count } },
    } or replies_label(count)

    return {
        opening,
        { act = "copy", from = message.id },
        { act = "share", from = message.id },
    }
end

local function text_block(message_id, max_lines, style)
    return { kind = "text", from = message_id, maxLines = max_lines, style = style }
end

local function media_block(message_id)
    return { kind = "media", from = message_id }
end

local function quoted_block(message, children)
    return {
        kind = "quoted",
        from = message.id,
        replyCount = #subtree_of(message.id, children),
        onClick = { plugin = PLUGIN, focus = message.id },
    }
end

local function thread_date(message_id)
    return { text = "@string/threads_at_you_timestamp", args = { { ts = message_id, date = "date" } } }
end

local function message_time(message_id)
    return { text = "@string/threads_at_you_timestamp", args = { { ts = message_id, date = "time" } } }
end

local function full_date(message_id)
    return { text = "%1$s", args = { { ts = message_id, date = "full" } } }
end

local function document(body)
    return {
        kind = "doc",
        title = "@string/threads_title",
        empty = "@string/threads_empty",
        body = body,
    }
end

-- Feed: one card per group, newest group first.
function build_feed()
    local lines = config.number("feed_lines")
    local style = config.text("feed_style")
    local with_media = config.boolean("show_media")
    local messages = by_time(journal.all())
    local by_id = index_by_id(messages)
    local children = journal.groupedBy("repliedToId")
    local groups = group_messages(messages)
    local cards = {}

    for index = #groups, 1, -1 do
        local group = groups[index]
        local root = group[1]
        local quoted = root.repliedToId and by_id[root.repliedToId]

        cards[#cards + 1] = {
            id = root.id,
            title = "@string/threads_you",
            subtitle = thread_date(root.id),
            text = text_block(root.id, lines, style),
            media = with_media and media_block(root.id) or nil,
            quoted = quoted and quoted_block(quoted, children),
            onClick = { plugin = PLUGIN, focus = root.id },
            actions = feed_actions(group),
        }
    end

    return document({ { kind = "list", items = cards } })
end

-- Detail: the conversation a card promised, its head first and the rest of its group hanging below it.
function build_detail(focus_id)
    local root = focus_id and journal.byId(focus_id)

    if not root then
        return document({})
    end

    local messages = by_time(journal.all())
    local children = journal.groupedBy("repliedToId")
    local replies = thread_replies(root.id, messages, children)
    local quoted = root.repliedToId and journal.byId(root.repliedToId)
    local items = {}

    items[#items + 1] = {
        id = root.id,
        variant = "head",
        title = "@string/threads_you",
        subtitle = "@string/threads_at_you",
        text = text_block(root.id, nil, "headline"),
        media = media_block(root.id),
        quoted = quoted and quoted_block(quoted, children),
        badge = full_date(root.id),
        actions = {
            replies_label(#replies),
            { act = "copy", from = root.id, label = "@string/common_copy" },
            { act = "share", from = root.id, label = "@string/common_share" },
        },
    }

    for index, reply in ipairs(replies) do
        items[#items + 1] = {
            id = reply.id,
            title = "@string/threads_you",
            subtitle = message_time(reply.id),
            text = text_block(reply.id),
            media = media_block(reply.id),
            connector = index < #replies,
            actions = reply_actions(reply, children),
        }
    end

    return document({ { kind = "thread", items = items } })
end
