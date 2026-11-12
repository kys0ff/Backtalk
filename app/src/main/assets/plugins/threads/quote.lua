-- The quoted message: the one box in a post that is somebody else's words.
--
-- This is the shape the app used to draw in Kotlin, rebuilt out of the primitives: an opaque box edged with
-- a hairline, twelve points of room inside it, a mini avatar, who said it and when, three lines of what they
-- said - or one line saying the message was only attachments - and how many replies hang below it. Tapping
-- anywhere in the box opens the thread below the quoted message, which is what the old box did.

local grouping = require("grouping")
local labels = require("labels")
local view = require("view")

local quote = {}

function quote.box(message, children)
    local blocks = {
        -- The header the old box laid out by hand: a twenty point mini avatar, eight points, the name in
        -- bold, four points, then the day on its own in the mute voice a quotation is attributed with.
        {
            kind = "row",
            key = "quote_head",
            align = "center",
            children = {
                view.avatar("primary_container", "tiny", "tight"),
                view.space("normal"),
                {
                    kind = "text",
                    key = "name",
                    text = labels.you,
                    tier = view.voices.quote.name[1],
                    size = view.voices.quote.name[2],
                    weight = "bold",
                },
                view.space("tight"),
                {
                    kind = "text",
                    key = "when",
                    text = labels.quote_date(message.id),
                    tier = view.voices.quote.when[1],
                    size = view.voices.quote.when[2],
                    tone = "muted",
                },
            },
        },
        view.space("tight"),
    }

    -- The message either says something or it is only its attachments, and the box shows one or the other.
    -- Which is decided from the real message, so a quote can never claim a picture that is not there.
    if view.has_attachments(message) then
        blocks[#blocks + 1] = view.teaser(message)
    else
        blocks[#blocks + 1] = { kind = "text", from = message.id, tier = "body", size = "compact", lines = 3 }
    end

    local count = #grouping.subtree_of(message.id, children)
    if count > 0 then
        blocks[#blocks + 1] = view.space("tight")
        blocks[#blocks + 1] = {
            kind = "text",
            key = "count",
            text = labels.replies(count),
            tier = "label",
            size = "compact",
            tone = "accent",
            accent = "primary",
            weight = "medium",
        }
    end

    return {
        kind = "card",
        key = "quote",
        verb = "open",
        focus = message.id,
        surface = "outline",
        pad = "roomy",
        children = blocks,
    }
end

return quote
