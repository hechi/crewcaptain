package com.peoplemanager.adapters.persistence

import com.peoplemanager.application.port.output.DirectoryRepository
import com.peoplemanager.domain.DirectoryEntry
import com.peoplemanager.domain.PersonId
import com.peoplemanager.domain.UserId
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** Column-only projection of persons: morale, remember items, tags etc. are never selected. */
data class DirectoryRow(
    val id: UUID,
    val name: String,
    val preferredName: String?,
    val email: String?,
    val deletedAt: Instant?,
    val updatedAt: Instant
)

interface SpringDataDirectoryRepository : JpaRepository<PersonEntity, UUID> {

    @Query(
        value = """
            SELECT new com.peoplemanager.adapters.persistence.DirectoryRow(
                p.id, p.name, p.preferredName, p.email, p.deletedAt, p.updatedAt)
            FROM PersonEntity p
            WHERE p.userId = :userId
              AND (:includeDeleted = true OR p.deletedAt IS NULL)
              AND (p.updatedAt >= :since OR p.deletedAt >= :since)
            ORDER BY p.updatedAt ASC, p.id ASC
        """,
        countQuery = """
            SELECT COUNT(p) FROM PersonEntity p
            WHERE p.userId = :userId
              AND (:includeDeleted = true OR p.deletedAt IS NULL)
              AND (p.updatedAt >= :since OR p.deletedAt >= :since)
        """
    )
    fun findDirectory(
        @Param("userId") userId: UUID,
        @Param("since") since: Instant,
        @Param("includeDeleted") includeDeleted: Boolean,
        pageable: Pageable
    ): Page<DirectoryRow>
}

@Repository
@Transactional(readOnly = true)
class JpaDirectoryRepositoryAdapter(
    private val springDataDirectoryRepository: SpringDataDirectoryRepository
) : DirectoryRepository {

    override fun findDirectory(
        userId: UserId,
        updatedSince: Instant?,
        includeDeleted: Boolean,
        pageable: Pageable
    ): Page<DirectoryEntry> =
        springDataDirectoryRepository
            .findDirectory(userId.value, updatedSince ?: Instant.EPOCH, includeDeleted, pageable)
            .map {
                DirectoryEntry(
                    id = PersonId(it.id),
                    name = it.name,
                    preferredName = it.preferredName,
                    email = it.email,
                    deletedAt = it.deletedAt,
                    updatedAt = it.updatedAt
                )
            }
}
