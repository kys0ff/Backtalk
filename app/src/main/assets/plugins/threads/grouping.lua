-- The shape of a thread, with no opinion about how one is drawn.
--
-- This module never builds a node: it only moves messages around. That is the separation the package
-- exists for - the rules about what belongs together are testable, and cannot smuggle a widget layer
-- back in, because nothing here can produce a document.

local EMPTY = {}

local grouping = {}

--- Ordering has to be stable and table.sort is not, so the journal's incoming order (seq) breaks ties
--- exactly like the stable sort the app used before.
function grouping.by_time(messages)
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

function grouping.index_by_id(messages)
    local by_id = {}
    for _, message in ipairs(messages) do
        by_id[message.id] = message
    end
    return by_id
end

--- Every message hanging below this one, transitively, walked without recursion. The API has no notion
--- of a thread: journal.groupedBy("repliedToId") hands out the journal indexed by a field and keyed by
--- the parent's id, and the tree a thread is gets built here.
function grouping.subtree_of(root_id, children)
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

--- Grouping rules, kept exactly as the app shipped them for years:
---   * messages are read oldest first;
---   * a reply joins the group whose *first* message it replies to;
---   * otherwise it joins the newest group while it stays inside host.timeGap() of that group's last
---     message (only the last group is ever considered);
---   * anything else opens a new group, and the feed shows the newest group first.
function grouping.group_messages(messages)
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
function grouping.thread_replies(root_id, messages, children)
    for _, group in ipairs(grouping.group_messages(messages)) do
        if group[1].id == root_id then
            local below = {}
            for index = 2, #group do
                below[#below + 1] = group[index]
            end
            return below
        end
    end
    return grouping.by_time(grouping.subtree_of(root_id, children))
end

return grouping
