-- Backtalk view mode: Gallery (example)
--
-- A second way to read the same journal: every message that carries an image or a voice note, in a
-- grid, newest first. Ships disabled so it only appears in the menu if you switch it on in Settings.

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
    apiVersion = 1,
}

local function has_media(message)
    return (message.mediaPath ~= nil)
        or (message.mediaPaths and #message.mediaPaths > 0)
        or (message.voicePath ~= nil)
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

    local cells = {}
    for _, message in ipairs(messages) do
        if has_media(message) then
            cells[#cells + 1] = {
                id = message.id,
                media = { kind = "media", from = message.id },
                text = { kind = "text", from = message.id, maxLines = 2 },
                onClick = { plugin = "threads", focus = message.id },
                actions = {
                    { act = "copy", from = message.id },
                    { act = "share", from = message.id },
                },
            }
        end
    end

    return {
        kind = "doc",
        title = { i18n = { en = "Gallery", es = "Galería", ar = "المعرض", zh = "媒体库" } },
        empty = { i18n = { en = "No images or voice notes yet",
                          es = "Aún no hay imágenes ni notas de voz",
                          ar = "لا توجد صور أو ملاحظات صوتية بعد",
                          zh = "还没有图片或语音" } },
        body = { { kind = "grid", columns = 2, items = cells } },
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
                        badge = { text = "%1$s", args = { { ts = message.id, date = "full" } } },
                        actions = { { act = "copy", from = message.id }, { act = "share", from = message.id } },
                    },
                },
            },
        },
    }
end
