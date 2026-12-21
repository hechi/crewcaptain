package com.peoplemanager.adapters.web

import com.peoplemanager.adapters.auth.SecurityConfig
import com.peoplemanager.adapters.auth.UserProvisioningJwtAuthenticationConverter
import com.peoplemanager.application.ApiKeyLimitExceededException
import com.peoplemanager.application.ApiKeyNotFoundException
import com.peoplemanager.application.UserProvisioningService
import com.peoplemanager.application.commands.CreateApiKeyCommand
import com.peoplemanager.application.commands.RevokeApiKeyCommand
import com.peoplemanager.application.port.input.ApiKeyAuthenticationPort
import com.peoplemanager.application.port.input.ApiKeyCommandPort
import com.peoplemanager.application.port.input.ApiKeyQueryPort
import com.peoplemanager.application.port.input.CreatedApiKey
import com.peoplemanager.application.queries.ListApiKeysQuery
import com.peoplemanager.domain.*
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@WebMvcTest(controllers = [ApiKeyController::class])
@Import(SecurityConfig::class, UserProvisioningJwtAuthenticationConverter::class, GlobalExceptionHandler::class)
@TestPropertySource(properties = [
    "spring.datasource.url=jdbc:h2:mem:test",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://auth.example.com",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://auth.example.com/jwks"
])
class ApiKeyControllerTest {

    @TestConfiguration
    class TestConfig {
        @Bean fun apiKeyCommandPort(): ApiKeyCommandPort = mockk()
        @Bean fun apiKeyQueryPort(): ApiKeyQueryPort = mockk()
        @Bean fun apiKeyAuthenticationPort(): ApiKeyAuthenticationPort = mockk()
        @Bean fun userProvisioningService(): UserProvisioningService = mockk()
    }

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var commands: ApiKeyCommandPort
    @Autowired private lateinit var queries: ApiKeyQueryPort

    private val userId = UserId(UUID.randomUUID())
    private val now = Instant.parse("2026-06-01T12:00:00Z")

    private val stored = ApiKey(
        id = ApiKeyId.generate(), userId = userId, name = "Notes sync", keyPrefix = "ccp_abcd", keyHash = "deadbeef",
        scopes = setOf(ApiKeyScope.DIRECTORY_READ), expiresAt = now.plus(90, ChronoUnit.DAYS),
        lastUsedAt = now, createdAt = now
    )

    @BeforeEach
    fun reset() = clearMocks(commands, queries)

    private fun auth(): JwtAuthenticationToken {
        val jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("s").issuer("https://auth.example.com")
            .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build()
        return JwtAuthenticationToken(jwt, listOf(SimpleGrantedAuthority("ROLE_USER")), "s").also { it.details = userId }
    }

    @Test
    fun `create returns 201 with the plaintext key exactly once and no hash`() {
        val plaintext = "ccp_" + "A".repeat(43)
        every { commands.createApiKey(any()) } returns CreatedApiKey(stored, plaintext)

        val body = mockMvc.perform(
            post("/api/v1/api-keys").with(authentication(auth())).contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"Notes sync","expiresInDays":30}""")
        )
            .andExpect(status().isCreated)
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.key").value(plaintext))
            .andExpect(jsonPath("$.prefix").value("ccp_abcd"))
            .andExpect(jsonPath("$.scopes[0]").value("directory:read"))
            .andReturn().response.contentAsString

        body.contains("deadbeef") shouldBe false
        verify { commands.createApiKey(CreateApiKeyCommand(userId, "Notes sync", 30)) }
    }

    @Test
    fun `create defaults expiresInDays to 90`() {
        every { commands.createApiKey(any()) } returns CreatedApiKey(stored, "ccp_x")
        mockMvc.perform(
            post("/api/v1/api-keys").with(authentication(auth())).contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"Notes sync"}""")
        ).andExpect(status().isCreated)
        verify { commands.createApiKey(CreateApiKeyCommand(userId, "Notes sync", 90)) }
    }

    @Test
    fun `create validates name and expiry`() {
        listOf(
            """{"name":""}""", """{}""", """{"name":"${"x".repeat(101)}"}""",
            """{"name":"k","expiresInDays":0}""", """{"name":"k","expiresInDays":366}"""
        ).forEach { json ->
            mockMvc.perform(
                post("/api/v1/api-keys").with(authentication(auth())).contentType(MediaType.APPLICATION_JSON).content(json)
            ).andExpect(status().isBadRequest)
        }
        verify(exactly = 0) { commands.createApiKey(any()) }
    }

    @Test
    fun `create returns 409 when the active key limit is reached`() {
        every { commands.createApiKey(any()) } throws ApiKeyLimitExceededException()
        mockMvc.perform(
            post("/api/v1/api-keys").with(authentication(auth())).contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"k"}""")
        ).andExpect(status().isConflict)
    }

    @Test
    fun `list never exposes the key or hash`() {
        every { queries.listApiKeys(ListApiKeysQuery(userId)) } returns listOf(stored)
        val body = mockMvc.perform(get("/api/v1/api-keys").with(authentication(auth())))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(stored.id.value.toString()))
            .andExpect(jsonPath("$[0].name").value("Notes sync"))
            .andExpect(jsonPath("$[0].prefix").value("ccp_abcd"))
            .andExpect(jsonPath("$[0].expiresAt").value("2026-08-30T12:00:00Z"))
            .andExpect(jsonPath("$[0].lastUsedAt").value("2026-06-01T12:00:00Z"))
            .andExpect(jsonPath("$[0].createdAt").value("2026-06-01T12:00:00Z"))
            .andExpect(jsonPath("$[0].revokedAt").isEmpty)
            .andReturn().response.contentAsString
        body.contains("deadbeef") shouldBe false
        body.contains("\"key\"") shouldBe false
        body.contains("keyHash") shouldBe false
    }

    @Test
    fun `revoke returns 204 and scopes to the caller`() {
        every { commands.revokeApiKey(any()) } returns Unit
        mockMvc.perform(delete("/api/v1/api-keys/${stored.id.value}").with(authentication(auth())))
            .andExpect(status().isNoContent)
        verify { commands.revokeApiKey(RevokeApiKeyCommand(userId, stored.id)) }
    }

    @Test
    fun `revoking a key that is not the caller's returns 404`() {
        every { commands.revokeApiKey(any()) } throws ApiKeyNotFoundException(stored.id)
        mockMvc.perform(delete("/api/v1/api-keys/${stored.id.value}").with(authentication(auth())))
            .andExpect(status().isNotFound)
    }

    @Test
    fun `unauthenticated requests return 401`() {
        mockMvc.perform(get("/api/v1/api-keys")).andExpect(status().isUnauthorized)
        mockMvc.perform(post("/api/v1/api-keys").contentType(MediaType.APPLICATION_JSON).content("""{"name":"k"}"""))
            .andExpect(status().isUnauthorized)
        mockMvc.perform(delete("/api/v1/api-keys/${UUID.randomUUID()}")).andExpect(status().isUnauthorized)
    }

    @Test
    fun `an API key cannot manage API keys`() {
        mockMvc.perform(get("/api/v1/api-keys").header("Authorization", "Bearer ccp_" + "A".repeat(43)))
            .andExpect(status().isUnauthorized)
    }
}
