-- The three boxes a thread is read in, and the only place in the package that says what a card is.
--
-- A card frames itself: the host lays no gutter around it and puts no surface behind it, so every number
-- here is one the app used to hardcode in the Kotlin row this replaces. A feed row runs to the edge of the
-- screen and closes against the next one with a hairline; a thread head keeps sixteen points of room on
-- every side and shuts its verbs between two rules; a reply hangs its content beside the rail that joins it
-- to the next answer, and is tapped in the content rather than in the rail.

local labels = require("labels")
local view = require("view")
local quote = require("quote")

local card = {}

--- One group in the feed. Sixteen points from each edge, twelve above the content and eight below it, the
--- avatar twelve clear of the text, and a hairline the full width of the screen under the whole thing. The
--- bar of verbs belongs to the text, not to the row: it ran under the post and beside it, never under the
--- avatar, and the box - the hairline included - opens the group.
function card.feed(root, quoted, group, children, lines, tier, with_media)
    local reading = { view.author(labels.you, labels.thread_date(root.id), view.voices.feed) }
    local states = view.states(root)
    if states then
        reading[#reading + 1] = states
    end
    reading[#reading + 1] = view.body(root, lines, tier)
    if with_media then
        reading[#reading + 1] = view.media(root)
    end
    if quoted then
        reading[#reading + 1] = view.space("roomy")
        reading[#reading + 1] = quote.box(quoted, children)
    end
    reading[#reading + 1] = view.actions({
        view.counter(#group - 1),
        view.copy(root.id, labels.copy),
        view.share(root.id, labels.share),
    }, "space_between", "roomy", "tight")

    return {
        kind = "card",
        key = "card",
        verb = "open",
        focus = root.id,
        divider = "hairline",
        pad_start = "wide",
        pad_end = "wide",
        pad_top = "roomy",
        pad_bottom = "normal",
        children = {
            {
                kind = "row",
                key = "post",
                gap = "roomy",
                children = {
                    view.avatar("primary_container"),
                    { kind = "column", flex = 1, children = reading },
                },
            },
        },
    }
end

--- The message a detail opens with. The name and the handle stack instead of sharing a line, the post is
--- displayed rather than clamped, and the verbs sit between two full-weight rules - the pair the old head
--- card closed its block with. Nothing here is a tap target but the quote inside it, which is how the head
--- left the reader where they were.
function card.head(root, quoted, reply_count, children)
    local states = view.states(root)
    local blocks = {
        {
            kind = "row",
            gap = "roomy",
            align = "center",
            children = {
                view.avatar("primary_container", "prominent"),
                {
                    kind = "column",
                    flex = 1,
                    children = {
                        {
                            kind = "text",
                            text = labels.you,
                            tier = view.voices.head.name[1],
                            size = view.voices.head.name[2],
                            weight = "bold",
                        },
                        {
                            kind = "text",
                            text = labels.at_you,
                            tier = view.voices.head.when[1],
                            size = view.voices.head.when[2],
                            tone = "muted",
                        },
                    },
                },
            },
        },
        view.space("wide"),
    }

    if states then
        blocks[#blocks + 1] = states
    end

    blocks[#blocks + 1] = view.body(root, nil, "headline")
    blocks[#blocks + 1] = view.media(root)

    if quoted then
        blocks[#blocks + 1] = view.space("wide")
        blocks[#blocks + 1] = quote.box(quoted, children)
    end

    blocks[#blocks + 1] = view.space("wide")
    blocks[#blocks + 1] = {
        kind = "date",
        from = root.id,
        date = "full",
        tier = "body",
        size = "compact",
        tone = "muted",
    }
    blocks[#blocks + 1] = view.rule("wide", "wide")
    blocks[#blocks + 1] = view.actions({
        view.counter(reply_count),
        view.copy(root.id, labels.copy),
        view.share(root.id, labels.share),
    }, "space_around", "roomy", "tight")
    blocks[#blocks + 1] = view.rule("wide")

    return { kind = "card", key = "card", pad = "wide", children = blocks }
end

--- One reply, hung under the one before it. The rail is a column of its own beside the content so that it
--- reaches the bottom of the row while the post keeps the twelve points below it, and the tap target is the
--- content, which is why the rail is not inside the button. The content is a card and not a button because a
--- button beside a rail would lay its post out across the row: a card always stacks what it holds.
function card.reply(message, children, connect)
    local rail = { view.avatar("secondary_container", "compact") }
    if connect then
        rail[#rail + 1] = { kind = "rule", key = "rail", dir = "vertical" }
    end

    local states = view.states(message)
    local reading = {
        view.author(labels.you, labels.message_time(message.id), view.voices.reply),
        view.space("tight"),
    }
    if states then
        reading[#reading + 1] = states
    end
    reading[#reading + 1] = view.body(message, nil, "body")
    reading[#reading + 1] = view.media(message)
    reading[#reading + 1] = view.actions({
        view.replies(message, children),
        view.copy(message.id),
        view.share(message.id),
    }, "space_between", "roomy", "tight")

    return {
        kind = "card",
        key = "card",
        pad_start = "wide",
        pad_end = "wide",
        children = {
            {
                kind = "row",
                gap = "roomy",
                align = "stretch",
                children = {
                    {
                        kind = "column",
                        align = "center",
                        children = rail
                    },
                    {
                        kind = "card",
                        key = "content",
                        verb = "open",
                        focus = message.id,
                        flex = 1,
                        pad_bottom = "roomy",
                        children = reading,
                    },
                },
            },
        },
    }
end

return card
