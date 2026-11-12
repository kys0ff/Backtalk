-- Every word this view mode says, and every timestamp it prints.
--
-- Strings stay the app's: a label is a "@string/…" reference, and a timestamp names the message it
-- belongs to instead of formatting one. The renderer substitutes the user's language, their date and
-- time formats, and their locale's plural rules, so a plugin shipped in one language reads correctly in
-- all of them and a date is never frozen into a document half built.

local labels = {}

labels.title = "@string/threads_title"
labels.empty = "@string/threads_empty"
labels.you = "@string/threads_you"
labels.at_you = "@string/threads_at_you"
labels.copy = "@string/common_copy"
labels.share = "@string/common_share"

--- How many replies hang below a message, said in the user's language and plural rules.
function labels.replies(count)
    return { text = "@string/threads_replies_count", args = { count } }
end

function labels.thread_date(message_id)
    return { text = "@string/threads_at_you_timestamp", args = { { ts = message_id, date = "date" } } }
end

function labels.message_time(message_id)
    return { text = "@string/threads_at_you_timestamp", args = { { ts = message_id, date = "time" } } }
end

--- The day a quote was written, on its own. The feed says who and when in one translated sentence, but a
--- quoted message already shows whose it is, and the box used to print nothing but the date beside it.
function labels.quote_date(message_id)
    return { text = "%1$s", args = { { ts = message_id, date = "date" } } }
end

return labels
