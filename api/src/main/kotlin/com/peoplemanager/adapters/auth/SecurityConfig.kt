package com.peoplemanager.adapters.auth

import tools.jackson.databind.json.JsonMapper
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import com.peoplemanager.application.port.input.ApiKeyAuthenticationPort
import com.peoplemanager.domain.ApiKeyScope
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.intercept.AuthorizationFilter
import java.time.Instant

@Configuration
@EnableWebSecurity
class SecurityConfig(
    @Value("\${app.metrics.token:}") private val metricsToken: String,
    @Value("\${app.api-keys.rate-limit-per-minute:120}") private val apiKeyRateLimitPerMinute: Int,
    @Value("\${app.api-keys.max-failed-attempts-per-minute:10}") private val apiKeyMaxFailedAttemptsPerMinute: Int
) {

    /**
     * Public, unauthenticated chain for the feedback submission endpoints.
     * This is the only place in the app that permits anonymous access, and it is
     * scoped narrowly to the public feedback path. A per-IP rate-limit filter guards
     * the write endpoint. No bearer token is parsed here.
     */
    @Bean
    @Order(0)
    fun publicFeedbackSecurityFilterChain(
        http: HttpSecurity,
        rateLimitFilter: PublicFeedbackRateLimitFilter
    ): SecurityFilterChain {
        http
            .securityMatcher("/api/v1/public/feedback/**")
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { auth -> auth.anyRequest().permitAll() }
            .addFilterBefore(rateLimitFilter, AuthorizationFilter::class.java)
        return http.build()
    }

    @Bean
    @Order(1)
    fun actuatorSecurityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .securityMatcher("/actuator/**")
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers("/actuator/health").permitAll()
                auth.requestMatchers("/actuator/prometheus").permitAll()
                auth.anyRequest().denyAll()
            }
            .addFilterBefore(
                MetricsTokenFilter(metricsToken),
                AuthorizationFilter::class.java
            )
        return http.build()
    }

    /**
     * The only chain on which an API key authenticates: GET on /api/v1/directory and below. It accepts the normal JWT
     * (ROLE_USER, no scope check, the user owns the data) or `Authorization: Bearer ccp_...` with the
     * directory:read scope. The JWT decoder is told to ignore `ccp_` tokens so they reach the API-key filter.
     * Every other path stays on the JWT-only chain below, where a `ccp_` token fails JWT decoding (401).
     */
    @Bean
    @Order(2)
    fun directorySecurityFilterChain(
        http: HttpSecurity,
        jwtConverter: UserProvisioningJwtAuthenticationConverter,
        apiKeyAuthenticationPort: ObjectProvider<ApiKeyAuthenticationPort>
    ): SecurityFilterChain {
        val defaultResolver = DefaultBearerTokenResolver()
        val entryPoint = jsonAuthenticationEntryPoint()
        http
            .securityMatcher("/api/v1/directory", "/api/v1/directory/**")
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers(HttpMethod.GET)
                    .hasAnyAuthority("ROLE_USER", "SCOPE_${ApiKeyScope.DIRECTORY_READ.value}")
                auth.anyRequest().denyAll()
            }
            .oauth2ResourceServer { oauth2 ->
                oauth2.bearerTokenResolver { request ->
                    defaultResolver.resolve(request)?.takeUnless { it.startsWith("ccp_") }
                }
                oauth2.jwt { jwt -> jwt.jwtAuthenticationConverter(jwtConverter) }
            }
            .addFilterBefore(
                ApiKeyAuthenticationFilter(
                    apiKeyAuthenticationPort,
                    entryPoint,
                    ApiKeyRateLimiter(apiKeyRateLimitPerMinute),
                    FailedAttemptLimiter(apiKeyMaxFailedAttemptsPerMinute)
                ),
                BearerTokenAuthenticationFilter::class.java
            )
            .exceptionHandling { exceptions ->
                exceptions.authenticationEntryPoint(entryPoint)
                exceptions.accessDeniedHandler(jsonAccessDeniedHandler())
            }
        return http.build()
    }

    @Bean
    @Order(3)
    fun securityFilterChain(
        http: HttpSecurity,
        jwtConverter: UserProvisioningJwtAuthenticationConverter
    ): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { auth ->
                auth.anyRequest().authenticated()
            }
            .oauth2ResourceServer { oauth2 ->
                oauth2.jwt { jwt ->
                    jwt.jwtAuthenticationConverter(jwtConverter)
                }
            }
            .exceptionHandling { exceptions ->
                exceptions.authenticationEntryPoint(jsonAuthenticationEntryPoint())
            }
        return http.build()
    }

    @Bean
    fun jsonAccessDeniedHandler(): AccessDeniedHandler {
        return AccessDeniedHandler { _: HttpServletRequest, response: HttpServletResponse, _: AccessDeniedException ->
            response.status = HttpServletResponse.SC_FORBIDDEN
            response.contentType = MediaType.APPLICATION_JSON_VALUE
            val body = mapOf(
                "status" to 403,
                "error" to "Forbidden",
                "message" to "Insufficient permissions",
                "timestamp" to Instant.now().toString()
            )
            response.writer.write(JsonMapper.builder().build().writeValueAsString(body))
        }
    }

    @Bean
    fun jsonAuthenticationEntryPoint(): AuthenticationEntryPoint {
        return AuthenticationEntryPoint { _: HttpServletRequest, response: HttpServletResponse, authException: AuthenticationException ->
            response.status = HttpServletResponse.SC_UNAUTHORIZED
            response.contentType = MediaType.APPLICATION_JSON_VALUE
            val objectMapper = JsonMapper.builder().build()
            val body = mapOf(
                "status" to 401,
                "error" to "Unauthorized",
                "message" to (authException.message ?: "Authentication required"),
                "timestamp" to Instant.now().toString()
            )
            response.writer.write(objectMapper.writeValueAsString(body))
        }
    }
}
