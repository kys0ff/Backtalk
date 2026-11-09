-- Backtalk view mode: Timeline (example)
--
-- The same journal laid out in blocks of a day, oldest first, each block headed by the date of its
-- first message. Ships disabled; switch it on in Settings to see a third way to read your notes.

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

local DAY = 24 * 60 * 60 * 1000

-- The sandbox reports no timezone, so days are measured from UTC midnight; a plugin that cares can
-- add its own offset here. What the user reads as the heading is formatted by the app, locally.
local function day_of(timestamp)
    return math.floor(timestamp / DAY)
end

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
        local day = day_of(message.timestamp)
        local group = by_day[day]
        if not group then
            group = { first_id = message.id, items = {} }
            by_day[day] = group
            order[#order + 1] = group
        end
        group.items[#group.items + 1] = {
            id = message.id,
            title = "@string/threads_you",
            text = { kind = "text", from = message.id, maxLines = 3 },
            media = { kind = "media", from = message.id },
            onClick = { plugin = "threads", focus = message.id },
            actions = { { act = "copy", from = message.id }, { act = "share", from = message.id } },
        }
    end

    local groups = {}
    for _, group in ipairs(order) do
        groups[#groups + 1] = {
            title = { text = "%1$s", args = { { ts = group.first_id, date = "full" } } },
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
            title = "@string/threads_you",
            text = { kind = "text", from = message.id, style = "headline" },
            media = { kind = "media", from = message.id },
            badge = { text = "%1$s", args = { { ts = message.id, date = "full" } } },
            actions = { { act = "copy", from = message.id }, { act = "share", from = message.id } },
        },
    }

    for index, reply in ipairs(replies) do
        items[#items + 1] = {
            id = reply.id,
            title = "@string/threads_you",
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
