package com.peoplemanager.integration

import com.peoplemanager.adapters.persistence.JpaUserRepositoryAdapter
import com.peoplemanager.domain.User
import com.peoplemanager.domain.UserId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Full-stack test (real PostgreSQL, real filter chains) for the people directory, API-key
 * authentication and key management.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Testcontainers
class DirectoryApiKeyIntegrationTest {

    companion object {
        @Container
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:16")

        @DynamicPropertySource
        @JvmStatic
        fun configureProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { postgres.jdbcUrl }
            registry.add("spring.datasource.username") { postgres.username }
            registry.add("spring.datasource.password") { postgres.password }
            registry.add("spring.flyway.enabled") { "true" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "validate" }
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri") { "http://localhost:9000" }
            registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri") { "http://localhost:9000/jwks" }
            registry.add("app.api-keys.rate-limit-per-minute") { "100000" }
            registry.add("app.api-keys.max-failed-attempts-per-minute") { "100000" }
        }
    }

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var objectMapper: ObjectMapper
    @Autowired lateinit var userRepository: JpaUserRepositoryAdapter
    @Autowired lateinit var jdbc: JdbcTemplate

    private lateinit var userA: User
    private lateinit var userB: User

    private fun jwt(userId: UserId): JwtAuthenticationToken {
        val jwt = Jwt.withTokenValue("test-token").header("alg", "RS256")
            .subject("sub-${userId.value}").issuer("http://localhost:9000")
            .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build()
        return JwtAuthenticationToken(jwt, listOf(SimpleGrantedAuthority("ROLE_USER")), "sub-${userId.value}")
            .also { it.details = userId }
    }

    private fun json(body: String): JsonNode = objectMapper.readTree(body)

    private fun items(node: JsonNode): List<JsonNode> = (0 until node.size()).map { node.get(it) }

    @BeforeEach
    fun setup() {
        jdbc.execute("DELETE FROM api_keys")
        jdbc.execute("DELETE FROM quick_notes")
        jdbc.execute("DELETE FROM kudos")
        jdbc.execute("DELETE FROM action_items")
        jdbc.execute("DELETE FROM pdp_updates")
        jdbc.execute("DELETE FROM pdp_goals")
        jdbc.execute("DELETE FROM agenda_items")
        jdbc.execute("DELETE FROM one_on_one_entries")
        jdbc.execute("DELETE FROM one_on_one_series")
        jdbc.execute("DELETE FROM pinned_remember_items")
        jdbc.execute("DELETE FROM persons")
        jdbc.execute("DELETE FROM users")
        userA = userRepository.save(User(UserId.generate(), "subject-a", "http://localhost:9000", "Manager A", "a@test.com"))
        userB = userRepository.save(User(UserId.generate(), "subject-b", "http://localhost:9000", "Manager B", "b@test.com"))
    }

    // ---- helpers ----

    private fun createPerson(user: User, name: String, extra: String = ""): String {
        val r = mockMvc.perform(
            post("/api/v1/persons").with(authentication(jwt(user.id))).contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"$name","email":"${name.lowercase().replace(' ', '.')}@example.com"$extra}""")
        ).andExpect(status().isCreated).andReturn()
        return json(r.response.contentAsString).get("id").asText()
    }

    /** Creates a key through the management API and returns (id, plaintext). */
    private fun createKey(user: User, name: String = "Notes sync", expiresInDays: Int? = null): Pair<String, String> {
        val body = if (expiresInDays == null) """{"name":"$name"}""" else """{"name":"$name","expiresInDays":$expiresInDays}"""
        val r = mockMvc.perform(
            post("/api/v1/api-keys").with(authentication(jwt(user.id))).contentType(MediaType.APPLICATION_JSON).content(body)
        ).andExpect(status().isCreated).andReturn()
        val node = json(r.response.contentAsString)
        return node.get("id").asText() to node.get("key").asText()
    }

    private fun directoryWithKey(key: String, vararg params: Pair<String, String>) =
        mockMvc.perform(
            get("/api/v1/directory").header("Authorization", "Bearer $key").also { b -> params.forEach { b.param(it.first, it.second) } }
        )

    private fun directoryWithJwt(user: User, vararg params: Pair<String, String>) =
        mockMvc.perform(
            get("/api/v1/directory").with(authentication(jwt(user.id))).also { b -> params.forEach { b.param(it.first, it.second) } }
        )

    private fun names(body: String): List<String> = items(json(body).get("content")).map { it.get("name").asText() }

    // ---------------- Directory ----------------

    @Nested
    inner class Directory {

        @Test
        fun `returns only the caller's persons with only the narrow fields`() {
            createPerson(userA, "Alice Smith")
            createPerson(userB, "Bob Other")

            val body = directoryWithJwt(userA).andExpect(status().isOk).andReturn().response.contentAsString
            names(body) shouldBe listOf("Alice Smith")
            json(body).get("content").get(0).propertyNames().asSequence().toSet() shouldBe
                setOf("id", "name", "preferredName", "email", "deletedAt", "updatedAt")
            json(body).get("content").get(0).get("email").asText() shouldBe "alice.smith@example.com"
        }

        @Test
        fun `sensitive person data never appears`() {
            val id = createPerson(
                userA, "Alice Smith",
                ""","roleTitle":"Engineer","tags":["secret-tag"],"timezone":"Europe/Berlin" """
            )
            mockMvc.perform(
                put("/api/v1/persons/$id/morale").with(authentication(jwt(userA.id)))
                    .contentType(MediaType.APPLICATION_JSON).content("""{"status":"RED","note":"burnout-note-xyz"}""")
            ).andExpect(status().isOk)
            mockMvc.perform(
                post("/api/v1/persons/$id/remember-items").with(authentication(jwt(userA.id)))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"text":"sensitive-remember-xyz","sensitive":true}""")
            ).andExpect(status().is2xxSuccessful)

            // precondition: the data really is on the person, so its absence below is meaningful
            val full = mockMvc.perform(get("/api/v1/persons/$id").with(authentication(jwt(userA.id))))
                .andReturn().response.contentAsString
            full shouldContain "burnout-note-xyz"
            full shouldContain "secret-tag"

            val body = directoryWithJwt(userA).andReturn().response.contentAsString
            listOf(
                "burnout-note-xyz", "sensitive-remember-xyz", "secret-tag", "Engineer", "Europe/Berlin", "RED",
                "morale", "remember", "tags", "workspace", "roleTitle", "userId"
            ).forEach { body shouldNotContain it }
        }

        @Test
        fun `cross-manager isolation holds for JWT and for keys`() {
            createPerson(userA, "Alice Smith")
            createPerson(userB, "Bob Other")
            val (_, keyB) = createKey(userB)

            names(directoryWithKey(keyB).andExpect(status().isOk).andReturn().response.contentAsString) shouldBe listOf("Bob Other")
            names(directoryWithJwt(userB).andReturn().response.contentAsString) shouldBe listOf("Bob Other")
        }

        @Test
        fun `updatedSince filters on updatedAt and is inclusive`() {
            val old = createPerson(userA, "Old Person")
            createPerson(userA, "New Person")
            val cutoff = Instant.now().minus(1, ChronoUnit.DAYS)
            jdbc.update("UPDATE persons SET updated_at = ? WHERE id = ?::uuid", Timestamp.from(cutoff.minus(5, ChronoUnit.DAYS)), old)

            names(directoryWithJwt(userA, "updatedSince" to cutoff.toString()).andReturn().response.contentAsString) shouldBe listOf("New Person")
            names(directoryWithJwt(userA).andReturn().response.contentAsString).toSet() shouldBe setOf("Old Person", "New Person")

            val exact = jdbc.queryForObject("SELECT updated_at FROM persons WHERE id = ?::uuid", Timestamp::class.java, old)!!.toInstant()
            names(directoryWithJwt(userA, "updatedSince" to exact.toString()).andReturn().response.contentAsString).toSet() shouldBe
                setOf("Old Person", "New Person")
        }

        @Test
        fun `updatedSince also matches deletedAt`() {
            val id = createPerson(userA, "Gone Person")
            val cutoff = Instant.now().minus(1, ChronoUnit.HOURS)
            // updated_at is old but the person was deleted recently
            jdbc.update(
                "UPDATE persons SET updated_at = ?, deleted_at = ? WHERE id = ?::uuid",
                Timestamp.from(cutoff.minus(3, ChronoUnit.DAYS)), Timestamp.from(Instant.now()), id
            )
            names(directoryWithJwt(userA, "updatedSince" to cutoff.toString()).andReturn().response.contentAsString) shouldBe listOf("Gone Person")
        }

        @Test
        fun `soft-deleting a person bumps updatedAt and the person appears with deletedAt`() {
            val id = createPerson(userA, "Alice Smith")
            val before = jdbc.queryForObject("SELECT updated_at FROM persons WHERE id = ?::uuid", Timestamp::class.java, id)!!.toInstant()
            jdbc.update("UPDATE persons SET updated_at = ? WHERE id = ?::uuid", Timestamp.from(before.minus(2, ChronoUnit.DAYS)), id)
            val aged = jdbc.queryForObject("SELECT updated_at FROM persons WHERE id = ?::uuid", Timestamp::class.java, id)!!.toInstant()
            val syncCursor = aged.plusSeconds(1)
            names(directoryWithJwt(userA, "updatedSince" to syncCursor.toString()).andReturn().response.contentAsString) shouldBe emptyList()

            mockMvc.perform(delete("/api/v1/persons/$id").with(authentication(jwt(userA.id)))).andExpect(status().isNoContent)

            val after = jdbc.queryForObject("SELECT updated_at FROM persons WHERE id = ?::uuid", Timestamp::class.java, id)!!.toInstant()
            after.isAfter(aged) shouldBe true // regression: soft delete must bump updated_at

            val body = directoryWithJwt(userA, "updatedSince" to syncCursor.toString()).andExpect(status().isOk).andReturn().response.contentAsString
            val entry = json(body).get("content").get(0)
            entry.get("name").asText() shouldBe "Alice Smith"
            entry.get("deletedAt").isNull shouldBe false
            Instant.parse(entry.get("updatedAt").asText()).isAfter(syncCursor) shouldBe true
        }

        @Test
        fun `includeDeleted false hides soft-deleted persons`() {
            val id = createPerson(userA, "Gone Person")
            createPerson(userA, "Here Person")
            mockMvc.perform(delete("/api/v1/persons/$id").with(authentication(jwt(userA.id)))).andExpect(status().isNoContent)

            names(directoryWithJwt(userA).andReturn().response.contentAsString).toSet() shouldBe setOf("Gone Person", "Here Person")
            names(directoryWithJwt(userA, "includeDeleted" to "false").andReturn().response.contentAsString) shouldBe listOf("Here Person")
        }

        @Test
        fun `paging is stable, ordered by updatedAt then id, and has correct boundaries`() {
            val ids = (1..5).map { createPerson(userA, "Person $it") }
            // two persons share an identical updated_at to exercise the id tiebreaker
            val same = Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS))
            jdbc.update("UPDATE persons SET updated_at = ? WHERE id IN (?::uuid, ?::uuid)", same, ids[0], ids[1])

            fun page(p: Int) = directoryWithJwt(userA, "page" to "$p", "size" to "2").andExpect(status().isOk).andReturn().response.contentAsString
            val p0 = page(0); val p1 = page(1); val p2 = page(2); val p3 = page(3)

            json(p0).get("totalElements").asLong() shouldBe 5
            json(p0).get("totalPages").asInt() shouldBe 3
            json(p0).get("size").asInt() shouldBe 2
            json(p0).get("content").size() shouldBe 2
            json(p1).get("content").size() shouldBe 2
            json(p2).get("content").size() shouldBe 1 // last, partial page
            json(p3).get("content").size() shouldBe 0 // past the end

            val all = listOf(p0, p1, p2).flatMap { b -> items(json(b).get("content")).map { it.get("id").asText() } }
            all.toSet().size shouldBe 5 // no duplicates, nothing skipped

            val expected = jdbc.queryForList("SELECT id::text FROM persons WHERE user_id = ?::uuid ORDER BY updated_at, id", String::class.java, userA.id.value.toString())
            all shouldBe expected
        }

        @Test
        fun `default page size is 100 and size is capped at 500`() {
            createPerson(userA, "Alice Smith")
            json(directoryWithJwt(userA).andReturn().response.contentAsString).get("size").asInt() shouldBe 100
            directoryWithJwt(userA, "size" to "500").andExpect(status().isOk)
            directoryWithJwt(userA, "size" to "501").andExpect(status().isBadRequest)
            directoryWithJwt(userA, "size" to "0").andExpect(status().isBadRequest)
            directoryWithJwt(userA, "page" to "-1").andExpect(status().isBadRequest)
            directoryWithJwt(userA, "updatedSince" to "not-a-date").andExpect(status().isBadRequest)
        }

        @Test
        fun `unauthenticated request is 401`() {
            mockMvc.perform(get("/api/v1/directory")).andExpect(status().isUnauthorized)
        }
    }

    // ---------------- Key authentication ----------------

    @Nested
    inner class KeyAuthentication {

        @Test
        fun `a valid key works`() {
            createPerson(userA, "Alice Smith")
            val (_, key) = createKey(userA)
            key.startsWith("ccp_") shouldBe true
            key.length shouldBe 47
            names(directoryWithKey(key).andExpect(status().isOk).andReturn().response.contentAsString) shouldBe listOf("Alice Smith")
        }

        @Test
        fun `unknown, malformed, expired and revoked keys all return the same 401`() {
            val (idExpired, expired) = createKey(userA, "expired")
            jdbc.update("UPDATE api_keys SET expires_at = ? WHERE id = ?::uuid", Timestamp.from(Instant.now().minusSeconds(1)), idExpired)
            val (idRevoked, revoked) = createKey(userA, "revoked")
            mockMvc.perform(delete("/api/v1/api-keys/$idRevoked").with(authentication(jwt(userA.id)))).andExpect(status().isNoContent)

            val messages = listOf(
                "ccp_" + "A".repeat(43), // well-formed but unknown
                "ccp_short", "ccp_", "ccp_" + "!".repeat(43), expired, revoked
            ).map { k ->
                directoryWithKey(k).andExpect(status().isUnauthorized)
                    .andExpect(jsonPath("$.status").value(401))
                    .andReturn().response.contentAsString.let { json(it).get("message").asText() }
            }
            messages.toSet() shouldBe setOf("Invalid or expired API key")
        }

        @Test
        fun `revocation takes effect immediately`() {
            val (id, key) = createKey(userA)
            directoryWithKey(key).andExpect(status().isOk)
            mockMvc.perform(delete("/api/v1/api-keys/$id").with(authentication(jwt(userA.id)))).andExpect(status().isNoContent)
            directoryWithKey(key).andExpect(status().isUnauthorized)
        }

        @Test
        fun `a key without the directory read scope gets 403`() {
            val (id, key) = createKey(userA)
            jdbc.update("UPDATE api_keys SET scopes = '{}' WHERE id = ?::uuid", id)
            directoryWithKey(key).andExpect(status().isForbidden).andExpect(jsonPath("$.status").value(403))
        }

        @Test
        fun `a valid key cannot access any other endpoint`() {
            val (_, key) = createKey(userA)
            createPerson(userA, "Alice Smith")
            directoryWithKey(key).andExpect(status().isOk)

            listOf("/api/v1/persons", "/api/v1/api-keys", "/api/v1/audit-log", "/api/v1/kudos", "/api/v1/dashboard", "/api/v1/action-items")
                .forEach { path ->
                    val s = mockMvc.perform(get(path).header("Authorization", "Bearer $key")).andReturn().response.status
                    (s == 401 || s == 403) shouldBe true
                }
            mockMvc.perform(get("/api/v1/persons").header("Authorization", "Bearer $key")).andExpect(status().isUnauthorized)
            mockMvc.perform(
                post("/api/v1/persons").header("Authorization", "Bearer $key").contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"Mallory"}""")
            ).andExpect(status().isUnauthorized)
            mockMvc.perform(post("/api/v1/directory").header("Authorization", "Bearer $key")).andExpect(status().isForbidden)
            jdbc.queryForObject("SELECT COUNT(*) FROM persons", Long::class.java) shouldBe 1L
        }

        @Test
        fun `a key in the query string does not authenticate`() {
            val (_, key) = createKey(userA)
            mockMvc.perform(get("/api/v1/directory").param("access_token", key)).andExpect(status().isUnauthorized)
            mockMvc.perform(get("/api/v1/directory").param("api_key", key)).andExpect(status().isUnauthorized)
            mockMvc.perform(get("/api/v1/directory").header("X-API-Key", key)).andExpect(status().isUnauthorized)
        }

        @Test
        fun `last_used_at is written at most once per minute`() {
            val (id, key) = createKey(userA)
            fun lastUsed() = jdbc.queryForObject("SELECT last_used_at FROM api_keys WHERE id = ?::uuid", Timestamp::class.java, id)?.toInstant()

            lastUsed() shouldBe null
            directoryWithKey(key).andExpect(status().isOk)
            val first = lastUsed()
            first shouldNotBe null

            directoryWithKey(key).andExpect(status().isOk)
            directoryWithKey(key).andExpect(status().isOk)
            lastUsed() shouldBe first // throttled: no further write within a minute

            val stale = first!!.minusSeconds(120)
            jdbc.update("UPDATE api_keys SET last_used_at = ? WHERE id = ?::uuid", Timestamp.from(stale), id)
            directoryWithKey(key).andExpect(status().isOk)
            lastUsed()!!.isAfter(stale) shouldBe true
        }

        @Test
        fun `the plaintext key is never stored`() {
            val (id, key) = createKey(userA)
            val row = jdbc.queryForMap("SELECT * FROM api_keys WHERE id = ?::uuid", id)
            row.values.map { it.toString() }.forEach { it shouldNotContain key }
            (row["key_hash"] as String).length shouldBe 64
            row["key_hash"] shouldNotBe key
            row["key_prefix"] shouldBe key.take(8)
            // not in the audit log either
            jdbc.queryForList("SELECT summary FROM audit_log", String::class.java).forEach {
                it shouldNotContain key
                it shouldNotContain (row["key_hash"] as String)
            }
        }
    }

    // ---------------- Management ----------------

    @Nested
    inner class Management {

        @Test
        fun `create, list and revoke`() {
            val created = mockMvc.perform(
                post("/api/v1/api-keys").with(authentication(jwt(userA.id))).contentType(MediaType.APPLICATION_JSON)
                    .content("""{"name":"Notes sync","expiresInDays":30}""")
            ).andExpect(status().isCreated)
                .andExpect(jsonPath("$.scopes[0]").value("directory:read"))
                .andReturn().response.contentAsString
            val c = json(created)
            val expires = Instant.parse(c.get("expiresAt").asText())
            expires.isAfter(Instant.now().plus(29, ChronoUnit.DAYS)) shouldBe true
            expires.isBefore(Instant.now().plus(31, ChronoUnit.DAYS)) shouldBe true

            val list = mockMvc.perform(get("/api/v1/api-keys").with(authentication(jwt(userA.id))))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Notes sync"))
                .andExpect(jsonPath("$[0].prefix").value(c.get("key").asText().take(8)))
                .andExpect(jsonPath("$[0].lastUsedAt").isEmpty)
                .andExpect(jsonPath("$[0].revokedAt").isEmpty)
                .andReturn().response.contentAsString
            list shouldNotContain c.get("key").asText()
            list shouldNotContain "keyHash"
            list shouldNotContain "key_hash"

            mockMvc.perform(delete("/api/v1/api-keys/${c.get("id").asText()}").with(authentication(jwt(userA.id))))
                .andExpect(status().isNoContent)
            mockMvc.perform(get("/api/v1/api-keys").with(authentication(jwt(userA.id))))
                .andExpect(jsonPath("$[0].revokedAt").isNotEmpty)
        }

        @Test
        fun `default expiry is 90 days and limits are validated`() {
            val (id, _) = createKey(userA)
            val expires = jdbc.queryForObject("SELECT expires_at FROM api_keys WHERE id = ?::uuid", Timestamp::class.java, id)!!.toInstant()
            expires.isAfter(Instant.now().plus(89, ChronoUnit.DAYS)) shouldBe true
            expires.isBefore(Instant.now().plus(91, ChronoUnit.DAYS)) shouldBe true

            listOf(0, 366).forEach {
                mockMvc.perform(
                    post("/api/v1/api-keys").with(authentication(jwt(userA.id))).contentType(MediaType.APPLICATION_JSON)
                        .content("""{"name":"k","expiresInDays":$it}""")
                ).andExpect(status().isBadRequest)
            }
        }

        @Test
        fun `one user cannot list or revoke another user's keys`() {
            val (idA, keyA) = createKey(userA)
            createKey(userB, "B key")

            mockMvc.perform(get("/api/v1/api-keys").with(authentication(jwt(userB.id))))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("B key"))

            mockMvc.perform(delete("/api/v1/api-keys/$idA").with(authentication(jwt(userB.id)))).andExpect(status().isNotFound)
            directoryWithKey(keyA).andExpect(status().isOk) // still valid
            jdbc.queryForObject("SELECT revoked_at FROM api_keys WHERE id = ?::uuid", Timestamp::class.java, idA) shouldBe null
        }

        @Test
        fun `revoking an unknown id returns 404`() {
            mockMvc.perform(delete("/api/v1/api-keys/${java.util.UUID.randomUUID()}").with(authentication(jwt(userA.id))))
                .andExpect(status().isNotFound)
        }

        @Test
        fun `at most 10 active keys per user, revoked keys free a slot, other users unaffected`() {
            val ids = (1..10).map { createKey(userA, "key $it").first }
            mockMvc.perform(
                post("/api/v1/api-keys").with(authentication(jwt(userA.id))).contentType(MediaType.APPLICATION_JSON).content("""{"name":"11th"}""")
            ).andExpect(status().isConflict)

            createKey(userB) // another user is unaffected
            mockMvc.perform(delete("/api/v1/api-keys/${ids[0]}").with(authentication(jwt(userA.id)))).andExpect(status().isNoContent)
            createKey(userA, "replacement")
        }

        @Test
        fun `the key appears only in the create response`() {
            val created = mockMvc.perform(
                post("/api/v1/api-keys").with(authentication(jwt(userA.id))).contentType(MediaType.APPLICATION_JSON).content("""{"name":"k"}""")
            ).andReturn().response.contentAsString
            val key = json(created).get("key").asText()
            created shouldContain key

            mockMvc.perform(get("/api/v1/api-keys").with(authentication(jwt(userA.id)))).andReturn().response.contentAsString shouldNotContain key
            mockMvc.perform(get("/api/v1/audit-log").with(authentication(jwt(userA.id)))).andReturn().response.contentAsString shouldNotContain key
        }

        @Test
        fun `create and revoke are in the audit log, scoped to the user`() {
            val (id, _) = createKey(userA, "Notes sync")
            mockMvc.perform(delete("/api/v1/api-keys/$id").with(authentication(jwt(userA.id)))).andExpect(status().isNoContent)
            mockMvc.perform(delete("/api/v1/api-keys/$id").with(authentication(jwt(userA.id)))).andExpect(status().isNoContent) // idempotent

            mockMvc.perform(get("/api/v1/audit-log").with(authentication(jwt(userA.id))).param("entityType", "API_KEY"))
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].action").value("REVOKE"))
                .andExpect(jsonPath("$.content[1].action").value("CREATE"))
                .andExpect(jsonPath("$.content[1].entityId").value(id))
            mockMvc.perform(get("/api/v1/audit-log").with(authentication(jwt(userB.id))).param("entityType", "API_KEY"))
                .andExpect(jsonPath("$.totalElements").value(0))
        }

        @Test
        fun `unauthenticated management requests return 401`() {
            mockMvc.perform(get("/api/v1/api-keys")).andExpect(status().isUnauthorized)
        }
    }
}
