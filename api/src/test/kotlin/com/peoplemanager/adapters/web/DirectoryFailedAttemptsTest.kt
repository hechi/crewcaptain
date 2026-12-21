package com.peoplemanager.adapters.web

import com.peoplemanager.adapters.auth.SecurityConfig
import com.peoplemanager.adapters.auth.UserProvisioningJwtAuthenticationConverter
import com.peoplemanager.application.UserProvisioningService
import com.peoplemanager.application.port.input.ApiKeyAuthenticationPort
import com.peoplemanager.application.port.input.AuthenticatedApiKey
import com.peoplemanager.application.port.input.DirectoryQueryPort
import com.peoplemanager.domain.*
import com.peoplemanager.domain.service.ApiKeyMaterial
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.data.domain.PageImpl
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import java.util.UUID

@WebMvcTest(controllers = [DirectoryController::class])
@Import(SecurityConfig::class, UserProvisioningJwtAuthenticationConverter::class, GlobalExceptionHandler::class)
@TestPropertySource(properties = [
    "spring.datasource.url=jdbc:h2:mem:test",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://auth.example.com",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://auth.example.com/jwks",
    "app.api-keys.max-failed-attempts-per-minute=3"
])
class DirectoryFailedAttemptsTest {

    @TestConfiguration
    class TestConfig {
        @Bean fun directoryQueryPort(): DirectoryQueryPort = mockk()
        @Bean fun apiKeyAuthenticationPort(): ApiKeyAuthenticationPort = mockk()
        @Bean fun userProvisioningService(): UserProvisioningService = mockk()
    }

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var directoryQueryPort: DirectoryQueryPort
    @Autowired private lateinit var port: ApiKeyAuthenticationPort

    private fun bad(ip: String, key: String) = mockMvc.perform(
        get("/api/v1/directory").header("Authorization", "Bearer $key").with { it.remoteAddr = ip; it }
    )

    @Test
    fun `an address that keeps presenting invalid keys is blocked with 429, even with a valid key, without hitting the database`() {
        val valid = ApiKeyMaterial.generate().plaintext
        every { port.authenticate(any()) } returns null
        every { port.authenticate(valid) } returns AuthenticatedApiKey(ApiKeyId.generate(), UserId.generate(), setOf(ApiKeyScope.DIRECTORY_READ))
        every { directoryQueryPort.listDirectory(any()) } returns PageImpl(emptyList())

        repeat(3) { bad("10.1.1.1", "ccp_" + "A".repeat(43)).andExpect(status().isUnauthorized) }

        bad("10.1.1.1", "ccp_" + "B".repeat(43)).andExpect(status().isTooManyRequests).andExpect(jsonPath("$.status").value(429))
        bad("10.1.1.1", valid).andExpect(status().isTooManyRequests)
        verify(exactly = 3) { port.authenticate(any()) } // blocked requests never reach the lookup

        // another address is unaffected
        bad("10.2.2.2", valid).andExpect(status().isOk)
    }

    @Test
    fun `successful requests never count as failures`() {
        val valid = ApiKeyMaterial.generate().plaintext
        every { port.authenticate(valid) } returns AuthenticatedApiKey(ApiKeyId.generate(), UserId.generate(), setOf(ApiKeyScope.DIRECTORY_READ))
        every { directoryQueryPort.listDirectory(any()) } returns PageImpl(emptyList())
        repeat(10) { bad("10.3.3.3", valid).andExpect(status().isOk) }
    }
}
