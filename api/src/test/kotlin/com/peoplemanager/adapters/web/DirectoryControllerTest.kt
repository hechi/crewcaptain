package com.peoplemanager.adapters.web

import com.peoplemanager.adapters.auth.SecurityConfig
import com.peoplemanager.adapters.auth.UserProvisioningJwtAuthenticationConverter
import com.peoplemanager.application.UserProvisioningService
import com.peoplemanager.application.port.input.ApiKeyAuthenticationPort
import com.peoplemanager.application.port.input.AuthenticatedApiKey
import com.peoplemanager.application.port.input.DirectoryQueryPort
import com.peoplemanager.application.queries.ListDirectoryQuery
import com.peoplemanager.domain.*
import com.peoplemanager.domain.service.ApiKeyMaterial
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.stereotype.Controller
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ResponseBody
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@WebMvcTest(controllers = [DirectoryController::class, OtherApiController::class])
@Import(SecurityConfig::class, UserProvisioningJwtAuthenticationConverter::class, GlobalExceptionHandler::class)
@TestPropertySource(properties = [
    "spring.datasource.url=jdbc:h2:mem:test",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://auth.example.com",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://auth.example.com/jwks",
    "app.api-keys.rate-limit-per-minute=3"
])
class DirectoryControllerTest {

    @TestConfiguration
    class TestConfig {
        @Bean
        fun directoryQueryPort(): DirectoryQueryPort = mockk()

        @Bean
        fun apiKeyAuthenticationPort(): ApiKeyAuthenticationPort = mockk()

        @Bean
        fun userProvisioningService(): UserProvisioningService = mockk()
    }

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var directoryQueryPort: DirectoryQueryPort
    @Autowired private lateinit var apiKeyAuthenticationPort: ApiKeyAuthenticationPort

    private val userId = UserId(UUID.randomUUID())
    private val validKey = ApiKeyMaterial.generate().plaintext
    private val updated = Instant.parse("2026-03-01T10:00:00Z")

    private val entry = DirectoryEntry(
        id = PersonId(UUID.randomUUID()),
        name = "Alice Smith",
        preferredName = "Ali",
        email = "alice@example.com",
        deletedAt = null,
        updatedAt = updated
    )

    @BeforeEach
    fun reset() {
        clearMocks(directoryQueryPort, apiKeyAuthenticationPort)
        every { directoryQueryPort.listDirectory(any()) } returns PageImpl(listOf(entry), PageRequest.of(0, 100), 1)
    }

    private fun jwtAuth(): JwtAuthenticationToken {
        val jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("s").issuer("https://auth.example.com")
            .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build()
        return JwtAuthenticationToken(jwt, listOf(SimpleGrantedAuthority("ROLE_USER")), "s").also { it.details = userId }
    }

    private fun keyFor(
        scopes: Set<ApiKeyScope> = setOf(ApiKeyScope.DIRECTORY_READ),
        key: String = validKey,
        owner: UserId = userId,
        id: ApiKeyId = ApiKeyId.generate()
    ) {
        every { apiKeyAuthenticationPort.authenticate(key) } returns AuthenticatedApiKey(id, owner, scopes)
    }

    @Test
    fun `JWT user gets a narrow, paginated payload`() {
        mockMvc.perform(get("/api/v1/directory").with(authentication(jwtAuth())))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.content[0].id").value(entry.id.value.toString()))
            .andExpect(jsonPath("$.content[0].name").value("Alice Smith"))
            .andExpect(jsonPath("$.content[0].preferredName").value("Ali"))
            .andExpect(jsonPath("$.content[0].email").value("alice@example.com"))
            .andExpect(jsonPath("$.content[0].updatedAt").value("2026-03-01T10:00:00Z"))
            .andExpect(jsonPath("$.content[0].deletedAt").isEmpty)
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(100))
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.totalPages").value(1))
    }

    @Test
    fun `payload has exactly the six narrow fields and nothing sensitive`() {
        val body = mockMvc.perform(get("/api/v1/directory").with(authentication(jwtAuth())))
            .andReturn().response.contentAsString
        val fields = com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("content").get(0)
            .fieldNames().asSequence().toSet()
        fields shouldBe setOf("id", "name", "preferredName", "email", "deletedAt", "updatedAt")
        listOf("morale", "remember", "tags", "note", "actionItem", "workspace", "roleTitle", "userId").forEach {
            body.contains(it, ignoreCase = true) shouldBe false
        }
    }

    @Test
    fun `valid API key with directory read scope is accepted and queries as the key's owner`() {
        keyFor()
        val query = slot<ListDirectoryQuery>()
        every { directoryQueryPort.listDirectory(capture(query)) } returns PageImpl(listOf(entry))

        mockMvc.perform(get("/api/v1/directory").header("Authorization", "Bearer $validKey"))
            .andExpect(status().isOk)

        query.captured.userId shouldBe userId
    }

    @Test
    fun `query parameters are passed through with defaults`() {
        mockMvc.perform(get("/api/v1/directory").with(authentication(jwtAuth())))
            .andExpect(status().isOk)
        verify {
            directoryQueryPort.listDirectory(ListDirectoryQuery(userId, null, true, 0, 100))
        }

        mockMvc.perform(
            get("/api/v1/directory").with(authentication(jwtAuth()))
                .param("updatedSince", "2026-01-01T00:00:00Z").param("includeDeleted", "false")
                .param("page", "2").param("size", "500")
        ).andExpect(status().isOk)
        verify {
            directoryQueryPort.listDirectory(
                ListDirectoryQuery(userId, Instant.parse("2026-01-01T00:00:00Z"), false, 2, 500)
            )
        }
    }

    @Test
    fun `invalid parameters return 400`() {
        listOf("size" to "501", "size" to "0", "page" to "-1", "updatedSince" to "yesterday", "includeDeleted" to "maybe")
            .forEach { (k, v) ->
                mockMvc.perform(get("/api/v1/directory").with(authentication(jwtAuth())).param(k, v))
                    .andExpect(status().isBadRequest)
            }
    }

    @Test
    fun `key with a different scope set gets 403 in the JSON error shape`() {
        keyFor(scopes = emptySet())
        mockMvc.perform(get("/api/v1/directory").header("Authorization", "Bearer $validKey"))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.error").value("Forbidden"))
        verify(exactly = 0) { directoryQueryPort.listDirectory(any()) }
    }

    @Test
    fun `unknown, expired, revoked and malformed keys all get the same 401`() {
        val unknown = ApiKeyMaterial.generate().plaintext
        every { apiKeyAuthenticationPort.authenticate(any()) } returns null // port cannot tell why
        listOf(unknown, "ccp_malformed", "ccp_").forEach { k ->
            mockMvc.perform(get("/api/v1/directory").header("Authorization", "Bearer $k"))
                .andExpect(status().isUnauthorized)
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid or expired API key"))
        }
    }

    @Test
    fun `missing credentials return 401`() {
        mockMvc.perform(get("/api/v1/directory")).andExpect(status().isUnauthorized)
    }

    @Test
    fun `a non-key bearer token still goes to the JWT decoder and is rejected`() {
        mockMvc.perform(get("/api/v1/directory").header("Authorization", "Bearer not-a-jwt"))
            .andExpect(status().isUnauthorized)
        verify(exactly = 0) { apiKeyAuthenticationPort.authenticate(any()) }
    }

    @Test
    fun `key in the query string is ignored`() {
        every { apiKeyAuthenticationPort.authenticate(any()) } returns null
        mockMvc.perform(get("/api/v1/directory").param("access_token", validKey).param("api_key", validKey))
            .andExpect(status().isUnauthorized)
        verify(exactly = 0) { apiKeyAuthenticationPort.authenticate(any()) }
    }

    @Test
    fun `a valid key cannot reach any other endpoint`() {
        keyFor()
        listOf("/api/v1/other", "/api/v1/persons", "/api/v1/api-keys").forEach { path ->
            mockMvc.perform(get(path).header("Authorization", "Bearer $validKey"))
                .andExpect(status().isUnauthorized)
        }
        // the key is not even looked up on the JWT-only chain
        verify(exactly = 0) { apiKeyAuthenticationPort.authenticate(any()) }
    }

    @Test
    fun `a key cannot write to the directory path`() {
        keyFor()
        mockMvc.perform(post("/api/v1/directory").header("Authorization", "Bearer $validKey"))
            .andExpect(status().isForbidden)
    }

    @Test
    fun `key is rate limited per key`() {
        val limited = ApiKeyMaterial.generate().plaintext
        val other = ApiKeyMaterial.generate().plaintext
        keyFor(key = limited)
        keyFor(key = other)

        repeat(3) {
            mockMvc.perform(get("/api/v1/directory").header("Authorization", "Bearer $limited")).andExpect(status().isOk)
        }
        mockMvc.perform(get("/api/v1/directory").header("Authorization", "Bearer $limited"))
            .andExpect(status().isTooManyRequests)
            .andExpect(jsonPath("$.status").value(429))
        mockMvc.perform(get("/api/v1/directory").header("Authorization", "Bearer $other")).andExpect(status().isOk)
    }
}

@Controller
class OtherApiController {
    @GetMapping("/api/v1/other")
    @ResponseBody
    fun other(): Map<String, String> = mapOf("status" to "ok")
}
