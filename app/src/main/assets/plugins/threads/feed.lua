-- The feed: one card per group, newest group first.
--
-- Reading the user's options and the journal is the whole of what this module does at build time. The
-- grouping rules live in grouping.lua, the words in labels.lua, the primitives in view.lua and the boxes in
-- card.lua, so any of the four can change without touching the others.

local card = require("card")
local grouping = require("grouping")
local view = require("view")

-- One card, counted the way the host counts: every node it builds plus every translated phrase inside one
-- and each of those phrases' arguments. This is card.feed at its widest - the box, the row beside the
-- avatar, the author line with its date, the four states a post wears, the post, its attachments, the bar
-- of three verbs, and a whole quote that counts its replies when the post answers one. The ceilings are
-- the host's numbers and a document past them is refused whole, so the feed trades its oldest groups for a
-- document that still opens.
local NODES_PER_CARD = 38
local VERBS_PER_CARD = 5

local function build()
    local lines = config.number("feed_lines")
    local tier = config.text("feed_style")
    local with_media = config.boolean("show_media")
    local messages = grouping.by_time(journal.all())
    local by_id = grouping.index_by_id(messages)
    local children = journal.groupedBy("repliedToId")
    local groups = grouping.group_messages(messages)
    local shown = view.room(#groups, NODES_PER_CARD, VERBS_PER_CARD)
    local cards = {}

    for index = #groups, #groups - shown + 1, -1 do
        local group = groups[index]
        local root = group[1]
        local quoted = root.repliedToId and by_id[root.repliedToId]
        cards[#cards + 1] = card.feed(root, quoted, group, children, lines, tier, with_media)
    end

    -- Every row frames and closes itself, so the stream around it asks for nothing at all: no gap, no pad,
    -- no surface. That is what lets one card's hairline sit against the next card's first pixel.
    return view.document({ { kind = "list", children = cards } })
end

return { build = build }
