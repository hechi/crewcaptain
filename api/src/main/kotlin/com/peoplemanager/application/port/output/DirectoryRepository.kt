package com.peoplemanager.application.port.output

import com.peoplemanager.domain.DirectoryEntry
import com.peoplemanager.domain.UserId
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import java.time.Instant

interface DirectoryRepository {
    /**
     * The user's persons, narrowed to directory fields, ordered by updatedAt then id.
     * [updatedSince] (inclusive) is compared against both updatedAt and deletedAt.
     * The [pageable] must be unsorted: ordering is fixed by the implementation.
     */
    fun findDirectory(userId: UserId, updatedSince: Instant?, includeDeleted: Boolean, pageable: Pageable): Page<DirectoryEntry>
}
