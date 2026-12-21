package com.peoplemanager.application

import com.peoplemanager.application.port.output.DirectoryRepository
import com.peoplemanager.application.queries.ListDirectoryQuery
import com.peoplemanager.domain.UserId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import java.time.Instant

class DirectoryServiceTest {
    private val repo = mockk<DirectoryRepository>()
    private val service = DirectoryService(repo)
    private val userId = UserId.generate()

    @Test
    fun `passes user, filters and an unsorted page request to the repository`() {
        val since = Instant.parse("2026-01-01T00:00:00Z")
        val pageable = slot<Pageable>()
        every { repo.findDirectory(userId, since, false, capture(pageable)) } returns PageImpl(emptyList())

        service.listDirectory(ListDirectoryQuery(userId, since, false, 2, 50))

        verify { repo.findDirectory(userId, since, false, any()) }
        pageable.captured.pageNumber shouldBe 2
        pageable.captured.pageSize shouldBe 50
        pageable.captured.sort.isSorted shouldBe false
    }

    @Test
    fun `query defaults are includeDeleted true and size 100`() {
        val q = ListDirectoryQuery(userId)
        q.includeDeleted shouldBe true
        q.size shouldBe 100
    }

    @Test
    fun `query rejects size above 500, size below 1 and negative page`() {
        shouldThrow<IllegalArgumentException> { ListDirectoryQuery(userId, size = 501) }
        shouldThrow<IllegalArgumentException> { ListDirectoryQuery(userId, size = 0) }
        shouldThrow<IllegalArgumentException> { ListDirectoryQuery(userId, page = -1) }
        ListDirectoryQuery(userId, size = 500).size shouldBe 500
    }
}
