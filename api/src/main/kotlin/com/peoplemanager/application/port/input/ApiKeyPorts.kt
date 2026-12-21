package com.peoplemanager.application.port.input

import com.peoplemanager.application.commands.CreateApiKeyCommand
import com.peoplemanager.application.commands.RevokeApiKeyCommand
import com.peoplemanager.application.queries.ListApiKeysQuery
import com.peoplemanager.application.queries.ListDirectoryQuery
import com.peoplemanager.domain.ApiKey
import com.peoplemanager.domain.ApiKeyId
import com.peoplemanager.domain.ApiKeyScope
import com.peoplemanager.domain.DirectoryEntry
import com.peoplemanager.domain.UserId
import org.springframework.data.domain.Page

/** The result of creating a key. [plaintext] exists only here and is never retrievable again. */
data class CreatedApiKey(val apiKey: ApiKey, val plaintext: String)

/** The identity behind a successfully verified API key. */
data class AuthenticatedApiKey(val apiKeyId: ApiKeyId, val userId: UserId, val scopes: Set<ApiKeyScope>)

interface ApiKeyCommandPort {
    fun createApiKey(command: CreateApiKeyCommand): CreatedApiKey
    fun revokeApiKey(command: RevokeApiKeyCommand)
}

interface ApiKeyQueryPort {
    fun listApiKeys(query: ListApiKeysQuery): List<ApiKey>
}

interface ApiKeyAuthenticationPort {
    /** Returns the key's identity, or null for a malformed, unknown, expired or revoked key (indistinguishable). */
    fun authenticate(plaintextKey: String): AuthenticatedApiKey?
}

interface DirectoryQueryPort {
    fun listDirectory(query: ListDirectoryQuery): Page<DirectoryEntry>
}
