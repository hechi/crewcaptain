package com.peoplemanager.adapters.auth

import com.peoplemanager.domain.UserId
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken

object AuthenticatedUser {

    fun getUserId(): UserId {
        val authentication = SecurityContextHolder.getContext().authentication
            ?: throw IllegalStateException("No authentication in security context")

        if (authentication !is JwtAuthenticationToken && authentication !is ApiKeyAuthenticationToken) {
            throw IllegalStateException("Authentication is neither JWT- nor API-key-based")
        }

        return authentication.details as? UserId
            ?: throw IllegalStateException("UserId not found in authentication details")
    }
}
