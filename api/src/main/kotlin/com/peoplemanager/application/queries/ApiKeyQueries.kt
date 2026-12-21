package com.peoplemanager.application.queries

import com.peoplemanager.domain.UserId
import java.time.Instant

data class ListApiKeysQuery(val userId: UserId)

data class ListDirectoryQuery(
    val userId: UserId,
    val updatedSince: Instant? = null,
    val includeDeleted: Boolean = true,
    val page: Int = 0,
    val size: Int = DEFAULT_SIZE
) {
    init {
        require(page >= 0) { "page must not be negative" }
        require(size in 1..MAX_SIZE) { "size must be between 1 and $MAX_SIZE" }
    }

    companion object {
        const val DEFAULT_SIZE = 100
        const val MAX_SIZE = 500
    }
}
