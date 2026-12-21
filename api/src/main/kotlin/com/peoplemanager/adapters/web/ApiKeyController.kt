package com.peoplemanager.adapters.web

import com.peoplemanager.adapters.auth.AuthenticatedUser
import com.peoplemanager.adapters.web.dto.ApiKeyResponse
import com.peoplemanager.adapters.web.dto.CreateApiKeyRequest
import com.peoplemanager.adapters.web.dto.CreatedApiKeyResponse
import com.peoplemanager.application.commands.CreateApiKeyCommand
import com.peoplemanager.application.commands.RevokeApiKeyCommand
import com.peoplemanager.application.port.input.ApiKeyCommandPort
import com.peoplemanager.application.port.input.ApiKeyQueryPort
import com.peoplemanager.application.queries.ListApiKeysQuery
import com.peoplemanager.domain.ApiKey
import com.peoplemanager.domain.ApiKeyId
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** Key management. JWT-only (main filter chain): an API key can never manage API keys. */
@RestController
@RequestMapping("/api/v1/api-keys")
class ApiKeyController(
    private val apiKeyCommandPort: ApiKeyCommandPort,
    private val apiKeyQueryPort: ApiKeyQueryPort
) {

    @PostMapping
    fun createApiKey(@Valid @RequestBody request: CreateApiKeyRequest): ResponseEntity<CreatedApiKeyResponse> {
        val created = apiKeyCommandPort.createApiKey(
            CreateApiKeyCommand(
                userId = AuthenticatedUser.getUserId(),
                name = request.name!!,
                expiresInDays = request.expiresInDays ?: ApiKey.DEFAULT_EXPIRY_DAYS
            )
        )
        return ResponseEntity.status(HttpStatus.CREATED)
            .header("Cache-Control", "no-store")
            .body(CreatedApiKeyResponse.from(created.apiKey, created.plaintext))
    }

    @GetMapping
    fun listApiKeys(): ResponseEntity<List<ApiKeyResponse>> {
        val keys = apiKeyQueryPort.listApiKeys(ListApiKeysQuery(AuthenticatedUser.getUserId()))
        return ResponseEntity.ok(keys.map { ApiKeyResponse.from(it) })
    }

    @DeleteMapping("/{id}")
    fun revokeApiKey(@PathVariable id: UUID): ResponseEntity<Void> {
        apiKeyCommandPort.revokeApiKey(RevokeApiKeyCommand(AuthenticatedUser.getUserId(), ApiKeyId(id)))
        return ResponseEntity.noContent().build()
    }
}
