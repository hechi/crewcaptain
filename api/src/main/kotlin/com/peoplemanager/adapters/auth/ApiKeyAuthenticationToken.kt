package com.peoplemanager.adapters.auth

import com.peoplemanager.application.port.input.AuthenticatedApiKey
import com.peoplemanager.domain.UserId
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority

/**
 * Authentication for a verified API key. Carries ROLE_API_KEY plus one SCOPE_<scope> authority per scope,
 * and deliberately not ROLE_USER. The owning user is exposed through [getDetails] as a [UserId],
 * so AuthenticatedUser.getUserId() resolves it like it does for a JWT.
 */
class ApiKeyAuthenticationToken(apiKey: AuthenticatedApiKey) : AbstractAuthenticationToken(
    listOf(SimpleGrantedAuthority(ROLE_API_KEY)) + apiKey.scopes.map { SimpleGrantedAuthority("$SCOPE_PREFIX${it.value}") }
) {
    private val keyId = apiKey.apiKeyId

    init {
        details = apiKey.userId
        isAuthenticated = true
    }

    override fun getCredentials(): Any? = null

    override fun getPrincipal(): Any = keyId

    companion object {
        const val ROLE_API_KEY = "ROLE_API_KEY"
        const val SCOPE_PREFIX = "SCOPE_"
    }
}
