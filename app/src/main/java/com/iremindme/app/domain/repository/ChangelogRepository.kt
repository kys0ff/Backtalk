package com.iremindme.app.domain.repository

import com.iremindme.app.domain.model.ChangelogEntry

/**
 * Interface for loading changelog data.
 */
interface ChangelogRepository {
    /**
     * Returns a list of parsed changelog entries.
     */
    fun getChangelogEntries(): List<ChangelogEntry>
}
