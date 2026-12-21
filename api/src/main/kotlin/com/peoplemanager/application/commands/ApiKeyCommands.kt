package com.peoplemanager.application.commands

import com.peoplemanager.domain.ApiKey
import com.peoplemanager.domain.ApiKeyId
import com.peoplemanager.domain.UserId

data class CreateApiKeyCommand(
    val userId: UserId,
    val name: String,
    val expiresInDays: Int = ApiKey.DEFAULT_EXPIRY_DAYS
) {
    init {
        require(name.isNotBlank()) { "API key name must not be blank" }
        require(name.trim().length <= ApiKey.MAX_NAME_LENGTH) {
            "API key name must not exceed ${ApiKey.MAX_NAME_LENGTH} characters"
        }
        require(expiresInDays in 1..ApiKey.MAX_EXPIRY_DAYS) {
            "expiresInDays must be between 1 and ${ApiKey.MAX_EXPIRY_DAYS}"
        }
    }
}

data class RevokeApiKeyCommand(
    val userId: UserId,
    val apiKeyId: ApiKeyId
)
