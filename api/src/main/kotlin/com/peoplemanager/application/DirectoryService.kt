package com.peoplemanager.application

import com.peoplemanager.application.port.input.DirectoryQueryPort
import com.peoplemanager.application.port.output.DirectoryRepository
import com.peoplemanager.application.queries.ListDirectoryQuery
import com.peoplemanager.domain.DirectoryEntry
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class DirectoryService(
    private val directoryRepository: DirectoryRepository
) : DirectoryQueryPort {

    override fun listDirectory(query: ListDirectoryQuery): Page<DirectoryEntry> =
        directoryRepository.findDirectory(
            userId = query.userId,
            updatedSince = query.updatedSince,
            includeDeleted = query.includeDeleted,
            pageable = PageRequest.of(query.page, query.size)
        )
}
