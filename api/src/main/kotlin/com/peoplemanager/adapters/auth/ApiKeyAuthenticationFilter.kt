package com.peoplemanager.adapters.auth

import com.peoplemanager.application.port.input.ApiKeyAuthenticationPort
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.ObjectProvider
import org.springframework.http.MediaType
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
import java.time.Instant

/**
 * Authenticates `Authorization: Bearer ccp_...` requests. It is NOT a Spring bean and is only added to the
 * directory filter chain, so a key can never authenticate any other path.
 *
 * Requests without a `ccp_` bearer token pass through untouched (the JWT resource server handles them).
 * Unknown, malformed, expired and revoked keys all produce the same 401 message.
 * The key is read from the Authorization header only, never from the query string.
 */
class ApiKeyAuthenticationFilter(
    private val authenticationPort: ObjectProvider<ApiKeyAuthenticationPort>,
    private val entryPoint: AuthenticationEntryPoint,
    private val rateLimiter: ApiKeyRateLimiter,
    private val failedAttemptLimiter: FailedAttemptLimiter
) : OncePerRequestFilter() {

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val token = extractApiKey(request)
        if (token == null) {
            chain.doFilter(request, response)
            return
        }

        // Not X-Forwarded-For: it is client-controlled. Behind a reverse proxy, configure Spring's
        // forward-headers handling so remoteAddr is the real client.
        val client = request.remoteAddr ?: "unknown"
        if (failedAttemptLimiter.isBlocked(client)) {
            writeTooManyRequests(response, "Too many invalid API key attempts. Try again later.")
            return
        }

        val authenticated = authenticationPort.getIfAvailable()?.authenticate(token)
        if (authenticated == null) {
            failedAttemptLimiter.recordFailure(client)
            SecurityContextHolder.clearContext()
            entryPoint.commence(request, response, BadCredentialsException(INVALID_KEY_MESSAGE))
            return
        }

        if (!rateLimiter.tryAcquire(authenticated.apiKeyId)) {
            writeTooManyRequests(response, "API key rate limit exceeded. Try again later.")
            return
        }

        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = ApiKeyAuthenticationToken(authenticated)
        SecurityContextHolder.setContext(context)
        chain.doFilter(request, response)
    }

    private fun writeTooManyRequests(response: HttpServletResponse, message: String) {
        response.status = 429
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.setHeader("Retry-After", "60")
        response.writer.write(
            MAPPER.writeValueAsString(
                mapOf(
                    "status" to 429,
                    "error" to "Too Many Requests",
                    "message" to message,
                    "timestamp" to Instant.now().toString()
                )
            )
        )
    }

    companion object {
        const val INVALID_KEY_MESSAGE = "Invalid or expired API key"
        private val MAPPER: JsonMapper = JsonMapper.builder().build()

        /** The `ccp_` bearer token of the request, or null when the request carries something else. */
        fun extractApiKey(request: HttpServletRequest): String? {
            val header = request.getHeader("Authorization") ?: return null
            if (!header.startsWith("Bearer ", ignoreCase = true)) return null
            val token = header.substring(7).trim()
            return token.takeIf { it.startsWith("ccp_") }
        }
    }
}
