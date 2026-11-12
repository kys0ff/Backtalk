-- Building blocks: the words this view mode speaks, and no shape of its own.
--
-- These are ordinary tables, so nothing here is trusted any more than a hand-written node would be: every
-- block goes through the host's coercion again. What lives in this module is the small vocabulary - an
-- avatar, an author line, a body, a bar of verbs - that card.lua and quote.lua arrange into boxes. A box is
-- a shape, and a shape belongs with the shapes rather than with the words.

local grouping = require("grouping")
local labels = require("labels")

local view = {}

--- The four readings of an author line, each at the rung the app printed it on. A feed row and a thread
--- head name themselves loudly with the moment beside them one step smaller; a reply stays compact all the
--- way down and keeps its time on one line; a quote reads both in the small voice of somebody else's words.
--- A voice is { tier, size }, and a third number on a `when` is how many lines it may take.
view.voices = {
    feed = { name = { "body", "normal" }, when = { "body", "compact" } },
    head = { name = { "lead", "normal" }, when = { "body", "compact" } },
    reply = { name = { "body", "compact" }, when = { "caption", "normal", 1 } },
    quote = { name = { "caption", "normal" }, when = { "caption", "normal" } },
}

--- The badge every message of your own journal wears. `size` names the edge of the disc - 42 dp for a feed
--- row, 48 for a thread head, 36 for a reply, 20 for the mini avatar of a quote - and `pad` is the room the
--- glyph keeps inside it, which is what those diameters were drawn with.
function view.avatar(surface, size, pad)
    return {
        kind = "icon",
        key = "avatar",
        name = "round_person_24",
        surface = surface or "primary_container",
        shape = "pill",
        size = size or "normal",
        pad = pad or "normal",
    }
end

--- Who said it and when: the name bold, the moment mute beside it, and four points of room between the two,
--- because that is exactly how much the old header line kept.
function view.author(name, when, voice)
    local children = { {
        kind = "text",
        key = "name",
        text = name,
        tier = voice.name[1],
        size = voice.name[2],
        weight = "bold",
    } }

    if when then
        children[#children + 1] = {
            kind = "text",
            key = "when",
            text = when,
            tier = voice.when[1],
            size = voice.when[2],
            tone = "muted",
            lines = voice.when[3],
        }
    end

    return { kind = "row", key = "author", gap = "tight", align = "center", children = children }
end

--- What a message says. The text is read from the id by the host, so an edit shows and a caption the user
--- keeps out of the reading views stays out. The tier is the voice the user chose for the feed; the post a
--- reader opened is displayed instead of clamped.
function view.body(message, lines, tier)
    return { kind = "text", key = "body", from = message.id, lines = lines, tier = tier }
end

--- The attachments themselves: the host's media view, with the images the message holds and nothing a
--- script said about them.
function view.media(message)
    return { kind = "media", key = "media", from = message.id }
end

--- Does a quoted message carry anything at all? The host's own facts answer that, so what a quote shows is
--- decided from the real message rather than from what a script assumed about it.
function view.has_attachments(message)
    return message.hasVoice or message.hasMedia
end

--- The one line a quoted message with attachments is read as: a glyph and the chat's own placeholder. Which
--- of the two appears is the renderer's call, so this asks for the compact reading without being able to
--- relabel it, and tints it with the accent the old quote box used.
function view.teaser(message)
    return {
        kind = "media",
        key = "teaser",
        from = message.id,
        size = "compact",
        tone = "accent",
        accent = "primary",
    }
end

--- How many replies hang below a message, said in the user's language and plural rules. It is a display and
--- not a verb, so it draws as the same icon action as the two beside it, which is how the old bar read three
--- identical pieces instead of one highlighted pill among two plain glyphs.
function view.counter(count)
    return { kind = "button", verb = "inert", label = labels.replies(count) }
end

--- The same count where there is somewhere to go: tapping it opens the subtree below this message.
function view.replies(message, children)
    local count = #grouping.subtree_of(message.id, children)
    if count == 0 then
        return view.counter(0)
    end
    return { kind = "button", verb = "open", focus = message.id, label = labels.replies(count) }
end

--- The two verbs every message offers. A feed row and a thread head print the words beside the glyphs; a
--- reply leaves them off, which is what its narrow row used to do.
function view.copy(message_id, label)
    return { kind = "button", verb = "copy", from = message_id, label = label }
end

function view.share(message_id, label)
    return { kind = "button", verb = "share", from = message_id, label = label }
end

--- The row of verbs under a post: twelve points above and four below, the room the old bar kept. A thread
--- head spreads its three across the width between two rules that already carry that room, so it asks for
--- neither padding nor words of its own.
function view.actions(items, justify, top, bottom)
    return {
        kind = "row",
        key = "actions",
        gap = "wide",
        justify = justify or "space_between",
        pad_top = top,
        pad_bottom = bottom,
        children = items,
    }
end

--- The full-weight line that ends a block, with the room the old sandwich kept above and below it.
function view.rule(top, bottom)
    return { kind = "rule", solid = true, pad_top = top, pad_bottom = bottom }
end

--- The states a post is in, offered rather than asserted: the renderer checks every one against the real
--- message before it draws, so a plugin that guesses is corrected rather than trusted. A post in no state
--- at all returns nothing, which keeps five nodes and an empty row out of an ordinary message.
function view.states(message)
    local chips = {}

    if message.isPinned then
        chips[#chips + 1] = { kind = "marker", state = "pinned", from = message.id }
    end
    if message.editedText then
        chips[#chips + 1] = { kind = "marker", state = "edited", from = message.id }
    end
    if message.scheduledTimestamp then
        chips[#chips + 1] = { kind = "marker", state = "scheduled", from = message.id }
    end
    if message.isReminder then
        chips[#chips + 1] = { kind = "marker", state = "reminder", from = message.id }
    end

    if #chips == 0 then
        return nil
    end

    return { kind = "row", gap = "tight", align = "center", children = chips }
end

--- A step of room a block cannot ask for itself, which is where the old card put padding on a quoted box or
--- a spacer between a header and the body under it.
function view.space(gap)
    return { kind = "space", gap = gap }
end

--- The document both entries return: the rows the caller built, under this view mode's own title.
function view.document(rows)
    return { kind = "doc", title = labels.title, empty = labels.empty, rows = rows }
end

--- How many rows of one shape still fit the ceilings the host enforces. A document over them is refused
--- whole, so a plugin that counts trims the oldest rows off instead of failing on a big journal.
function view.room(count, nodes_per_row, buttons_per_row)
    local fits = math.min(
        math.floor(host.maxNodes() / nodes_per_row),
        math.floor(host.maxButtons() / buttons_per_row),
        host.maxItems()
    )
    return math.min(count, fits)
end

return view
