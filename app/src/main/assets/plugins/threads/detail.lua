-- The detail: the conversation a card promised, its head first and the rest of its group under it.
--
-- Tapping a card arrives here with the head's id; tapping a reply or a quote anywhere in the journal
-- arrives with that message's id, and the subtree below it is opened instead. The grouping rules live in
-- grouping.lua, the words in labels.lua, the primitives in view.lua and the boxes in card.lua.

local card = require("card")
local grouping = require("grouping")
local view = require("view")

-- A head costs more than a reply does - it displays its post at full size and carries a quote of its own -
-- so the two are counted apart. The head is always drawn, and what it leaves of each ceiling is exactly
-- what the replies get to spend; counting every row as a head would trim a long thread for no reason. Both
-- numbers are what the host charges for the dearest row of their shape: every node it builds, plus every
-- translated phrase inside one and each of those phrases' arguments. A post in every state the host badges,
-- with its attachments, and a quote that counts the replies hanging under it.
local NODES_PER_HEAD = 40
local VERBS_PER_HEAD = 4
local NODES_PER_REPLY = 25
local VERBS_PER_REPLY = 4

local function replies_that_fit(count)
    local nodes = math.floor((host.maxNodes() - NODES_PER_HEAD) / NODES_PER_REPLY)
    local verbs = math.floor((host.maxButtons() - VERBS_PER_HEAD) / VERBS_PER_REPLY)
    local rows = host.maxItems() - 1
    return math.max(0, math.min(count, nodes, verbs, rows))
end

local function build(focus_id)
    local root = focus_id and journal.byId(focus_id)

    if not root then
        return view.document({})
    end

    local messages = grouping.by_time(journal.all())
    local children = journal.groupedBy("repliedToId")
    local replies = grouping.thread_replies(root.id, messages, children)
    local quoted = root.repliedToId and journal.byId(root.repliedToId)
    local shown = replies_that_fit(#replies)
    local rows = { card.head(root, quoted, #replies, children) }

    for index = 1, shown do
        rows[#rows + 1] = card.reply(replies[index], children, index < shown)
    end

    -- Each row frames itself, so the stream adds no gutter and no box of its own; the rail of one reply
    -- meets the avatar of the next at the seam between two rows, which is where the old thread layout drew
    -- the whole conversation as a single column.
    return view.document({ { kind = "list", children = rows } })
end

return { build = build }
