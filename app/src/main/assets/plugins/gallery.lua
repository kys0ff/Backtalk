-- Backtalk view mode: Gallery (example)
--
-- A second way to read the same journal: every message that carries an image or a voice note, in a
-- grid, newest first. Ships disabled so it only appears in the menu if you switch it on in Settings.
--
-- This is the fuller example of the API: it asks the journal for the media facts instead of probing
-- paths, styles its own cells, marks the states it wants surfaced, heads its grid and pins that head,
-- and scrolls inside its own document.

meta = {
    id = "gallery",
    title = { i18n = { en = "Gallery", es = "Galería", ar = "المعرض", zh = "媒体库" } },
    description = { i18n = { en = "Every image and voice note, newest first",
                             es = "Todas las imágenes y notas de voz, más recientes primero",
                             ar = "كل الصور والملاحظات الصوتية، الأحدث أولاً",
                             zh = "所有图片与语音，按时间倒序" } },
    icon = "round_image_24",
    order = 20,
    enabledByDefault = false,
    apiVersion = 2,
}

local function media_cells(messages)
    local cells = {}
    for _, message in ipairs(messages) do
        if message.hasMedia or message.hasVoice then
            cells[#cells + 1] = {
                id = message.id,
                media = { kind = "media", from = message.id },
                text = { kind = "text", from = message.id, maxLines = 2 },
                -- A card may name the states it wants shown; the app only draws the ones the message
                -- is really in, so a plain photo here asks for two chips and gets none.
                markers = { "pinned", "edited" },
                appearance = { surface = "card", accent = "primary", density = "tight" },
                onClick = { plugin = "gallery", focus = message.id },
                actions = {
                    { act = "copy", from = message.id, label = "@string/common_copy" },
                    { act = "share", from = message.id, label = "@string/common_share" },
                },
            }
        end
    end
    return cells
end

function build_feed()
    local all = journal.all()
    local messages = {}
    for index = 1, #all do
        messages[index] = all[index]
    end
    table.sort(messages, function(a, b)
        if a.timestamp == b.timestamp then
            return a.seq > b.seq
        end
        return a.timestamp > b.timestamp
    end)

    local cells = media_cells(messages)
    if #cells > 0 then
        -- The newest cell carries the jump to the oldest one, inside this same document.
        local last = cells[#cells].id
        cells[1].actions[#cells[1].actions + 1] = {
            act = "scroll_to",
            target = last,
            label = { i18n = { en = "Oldest", es = "Más antiguo", ar = "الأقدم", zh = "最早" } },
        }
    end

    return {
        kind = "doc",
        title = { i18n = { en = "Gallery", es = "Galería", ar = "المعرض", zh = "媒体库" } },
        empty = { i18n = { en = "No images or voice notes yet",
                          es = "Aún no hay imágenes ni notas de voz",
                          ar = "لا توجد صور أو ملاحظات صوتية بعد",
                          zh = "还没有图片或语音" } },
        body = { {
            kind = "grid",
            columns = 2,
            title = { i18n = { en = "Newest first",
                               es = "Más recientes primero",
                               ar = "الأحدث أولاً",
                               zh = "最新优先" } },
            sticky = true,
            items = cells,
        } },
    }
end

function build_detail(focus_id)
    local message = focus_id and journal.byId(focus_id)
    if not message then
        return { kind = "doc", body = {} }
    end

    return {
        kind = "doc",
        title = { i18n = { en = "Gallery", es = "Galería", ar = "المعرض", zh = "媒体库" } },
        body = {
            {
                kind = "thread",
                items = {
                    {
                        id = message.id,
                        variant = "head",
                        text = { kind = "text", from = message.id, style = "headline" },
                        media = { kind = "media", from = message.id },
                        markers = { "pinned", "reminder", "scheduled" },
                        badge = { text = "%1$s", args = { { ts = message.id, date = "full" } } },
                        actions = {
                            { act = "copy", from = message.id, label = "@string/common_copy" },
                            { act = "share", from = message.id, label = "@string/common_share" },
                        },
                    },
                },
            },
        },
    }
end
