-- Backtalk view mode: Timeline (example)
--
-- The same journal laid out in blocks of a day, oldest first, each block headed by the date of its
-- first message. Ships disabled; switch it on in Settings to see a third way to read your notes.
--
-- Here the day comes from the host: `host.dayBounds` is the device's own calendar, so a block breaks
-- where the user's day breaks, and the headings stay pinned while their block scrolls under them.

meta = {
    id = "timeline",
    title = { i18n = { en = "Timeline", es = "Cronología", ar = "الخط الزمني", zh = "时间线" } },
    description = { i18n = { en = "Your journal grouped by day",
                            es = "Tu diario agrupado por días",
                            ar = "مذكراتك مجمّعة حسب اليوم",
                            zh = "按天分组的日记" } },
    icon = "round_thread_24px",
    order = 30,
    enabledByDefault = false,
    apiVersion = 2,
}

function build_feed()
    local all = journal.all()
    local ordered = {}
    for index = 1, #all do
        ordered[index] = all[index]
    end
    table.sort(ordered, function(a, b)
        if a.timestamp == b.timestamp then
            return a.seq < b.seq
        end
        return a.timestamp < b.timestamp
    end)

    local order = {}
    local by_day = {}
    for _, message in ipairs(ordered) do
        local day = host.dayBounds(message.timestamp).from
        local group = by_day[day]
        if not group then
            group = { first_id = message.id, items = {} }
            by_day[day] = group
            order[#order + 1] = group
        end
        group.items[#group.items + 1] = {
            id = message.id,
            title = "@string/chat_you",
            text = { kind = "text", from = message.id, maxLines = 3 },
            media = { kind = "media", from = message.id },
            markers = { "pinned", "edited" },
            onClick = { plugin = "timeline", focus = message.id },
            actions = {
                { act = "copy", from = message.id, label = "@string/common_copy" },
                { act = "share", from = message.id, label = "@string/common_share" },
            },
        }
    end

    local groups = {}
    for _, group in ipairs(order) do
        groups[#groups + 1] = {
            title = { text = "%1$s", args = { { ts = group.first_id, date = "full" } } },
            sticky = true,
            items = group.items,
        }
    end

    return {
        kind = "doc",
        title = { i18n = { en = "Timeline", es = "Cronología", ar = "الخط الزمني", zh = "时间线" } },
        empty = { i18n = { en = "Nothing written yet",
                          es = "Aún no has escrito nada",
                          ar = "لم تكتب شيئًا بعد",
                          zh = "还没有任何内容" } },
        body = { { kind = "timeline", groups = groups } },
    }
end

function build_detail(focus_id)
    local message = focus_id and journal.byId(focus_id)
    if not message then
        return { kind = "doc", body = {} }
    end

    local replies = journal.subthread(message.id)
    local items = {
        {
            id = message.id,
            variant = "head",
            title = "@string/chat_you",
            text = { kind = "text", from = message.id, style = "headline" },
            media = { kind = "media", from = message.id },
            markers = { "pinned", "reminder", "scheduled" },
            badge = { text = "%1$s", args = { { ts = message.id, date = "full" } } },
            actions = {
                { act = "copy", from = message.id, label = "@string/common_copy" },
                { act = "share", from = message.id, label = "@string/common_share" },
                { act = "open", plugin = "threads", focus = message.id,
                  label = { i18n = { en = "In Threads", es = "En hilos", ar = "في المحادثات", zh = "在会话中" } } },
            },
        },
    }

    for index, reply in ipairs(replies) do
        items[#items + 1] = {
            id = reply.id,
            title = "@string/chat_you",
            subtitle = { text = "%1$s", args = { { ts = reply.id, date = "time" } } },
            text = { kind = "text", from = reply.id },
            media = { kind = "media", from = reply.id },
            connector = index < #replies,
        }
    end

    return {
        kind = "doc",
        body = { { kind = "thread", items = items } },
    }
end
