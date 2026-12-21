package com.peoplemanager.adapters.web.dto

import com.peoplemanager.domain.DirectoryEntry
import org.springframework.data.domain.Page
import java.time.Instant
import java.util.UUID

/**
 * Narrow people-directory view for external sync. Deliberately NOT built from Person or PersonResponse:
 * no morale, remember items, tags, notes, action items, workspace, role or any other person data.
 */
data class DirectoryEntryResponse(
    val id: UUID,
    val name: String,
    val preferredName: String?,
    val email: String?,
    val deletedAt: Instant?,
    val updatedAt: Instant
) {
    companion object {
        fun from(entry: DirectoryEntry) = DirectoryEntryResponse(
            id = entry.id.value,
            name = entry.name,
            preferredName = entry.preferredName,
            email = entry.email,
            deletedAt = entry.deletedAt,
            updatedAt = entry.updatedAt
        )
    }
}

data class PaginatedDirectoryResponse(
    val content: List<DirectoryEntryResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
) {
    companion object {
        fun from(result: Page<DirectoryEntry>) = PaginatedDirectoryResponse(
            content = result.content.map { DirectoryEntryResponse.from(it) },
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages
        )
    }
}
