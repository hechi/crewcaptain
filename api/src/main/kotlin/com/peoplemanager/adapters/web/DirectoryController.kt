package com.peoplemanager.adapters.web

import com.peoplemanager.adapters.auth.AuthenticatedUser
import com.peoplemanager.adapters.web.dto.ErrorResponse
import com.peoplemanager.adapters.web.dto.PaginatedDirectoryResponse
import com.peoplemanager.application.port.input.DirectoryQueryPort
import com.peoplemanager.application.queries.ListDirectoryQuery
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import java.time.Instant

/**
 * Read-only people directory for external sync (e.g. CrewCaptain Notes). Reachable with a normal JWT or an
 * API key carrying directory:read; see SecurityConfig.directorySecurityFilterChain.
 */
@RestController
@RequestMapping("/api/v1/directory")
class DirectoryController(
    private val directoryQueryPort: DirectoryQueryPort
) {

    @GetMapping
    fun listDirectory(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) updatedSince: Instant?,
        @RequestParam(defaultValue = "true") includeDeleted: Boolean,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "${ListDirectoryQuery.DEFAULT_SIZE}") size: Int
    ): ResponseEntity<PaginatedDirectoryResponse> {
        val query = ListDirectoryQuery(
            userId = AuthenticatedUser.getUserId(),
            updatedSince = updatedSince,
            includeDeleted = includeDeleted,
            page = page,
            size = size
        )
        return ResponseEntity.ok(PaginatedDirectoryResponse.from(directoryQueryPort.listDirectory(query)))
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun handleBadParameter(ex: MethodArgumentTypeMismatchException): ResponseEntity<ErrorResponse> =
        ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ErrorResponse(
                status = HttpStatus.BAD_REQUEST.value(),
                error = HttpStatus.BAD_REQUEST.reasonPhrase,
                message = "Invalid value for parameter '${ex.name}'",
                timestamp = Instant.now()
            )
        )
}
