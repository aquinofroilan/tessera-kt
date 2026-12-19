package com.aquinofroilan.tessera.domain.auth.controller

import com.aquinofroilan.tessera.aspect.LoggingAspect
import com.aquinofroilan.tessera.config.TestSecurityConfig
import com.aquinofroilan.tessera.config.WebMvcConfig
import com.aquinofroilan.tessera.domain.auth.model.RoleAssignment
import com.aquinofroilan.tessera.domain.auth.model.SessionToken
import com.aquinofroilan.tessera.domain.auth.model.User
import com.aquinofroilan.tessera.domain.auth.repository.PasswordResetTokenRepository
import com.aquinofroilan.tessera.domain.auth.repository.RefreshTokenRepository
import com.aquinofroilan.tessera.domain.auth.repository.SessionTokenRepository
import com.aquinofroilan.tessera.domain.auth.repository.UserRepository
import com.aquinofroilan.tessera.domain.auth.service.ApiKeyService
import com.aquinofroilan.tessera.domain.auth.service.AuthService
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import com.aquinofroilan.tessera.security.AuthenticationContext
import com.aquinofroilan.tessera.security.RolePermissionCache
import com.aquinofroilan.tessera.security.TesseraPermissionEvaluator
import com.aquinofroilan.tessera.util.TokenHasher
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

@WebMvcTest(controllers = [SessionController::class])
@Import(WebMvcConfig::class, LoggingAspect::class, TestSecurityConfig::class, TesseraPermissionEvaluator::class)
@ActiveProfiles("test")
class SessionControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var authService: AuthService

    @MockitoBean
    private lateinit var sessionTokenRepository: SessionTokenRepository

    @MockitoBean
    private lateinit var userRepository: UserRepository

    @MockitoBean
    private lateinit var organizationRepository: OrganizationRepository

    @MockitoBean
    private lateinit var passwordEncoder: PasswordEncoder

    @MockitoBean
    private lateinit var refreshTokenRepository: RefreshTokenRepository

    @MockitoBean
    private lateinit var passwordResetTokenRepository: PasswordResetTokenRepository

    @MockitoBean
    private lateinit var tokenHasher: TokenHasher

    @MockitoBean
    private lateinit var rolePermissionCache: RolePermissionCache

    @MockitoBean
    private lateinit var apiKeyService: ApiKeyService

    @MockitoBean
    private lateinit var authenticationContext: AuthenticationContext

    private val testUser =
        User(
            uuid = UUID.fromString("00000000-0000-0000-0000-000000000199"),
            username = "testuser",
            email = "test@example.com",
            firstName = "Test",
            lastName = "User",
            passwordHash = "encoded",
            organizationId = UUID.fromString("00000000-0000-0000-0000-000000000199"),
            roleAssignments = listOf(RoleAssignment("OWNER", UUID.fromString("00000000-0000-0000-0000-000000000199"))),
        )

    private val currentToken = "current-bearer-token"

    @BeforeEach
    fun setup() {
        setupAuthWithPermissions("session:read", "session:delete")
    }

    private fun setupAuthWithPermissions(vararg permissions: String) {
        val roleAuthorities = testUser.roleAssignments.map { SimpleGrantedAuthority("ROLE_${it.role}") }
        val permissionAuthorities = permissions.map { SimpleGrantedAuthority(it) }
        val authentication = UsernamePasswordAuthenticationToken(testUser, null, roleAuthorities + permissionAuthorities)
        SecurityContextHolder.getContext().authentication = authentication
    }

    @Test
    fun `GET sessions should return list with current session indicator`() {
        val sessions =
            listOf(
                SessionToken(
                    id = UUID.fromString("00000000-0000-0000-0000-000000000199"),
                    token = currentToken,
                    userId = testUser.uuid,
                    expiryAt = LocalDateTime.now(ZoneOffset.UTC).plusHours(12),
                    ipAddress = "127.0.0.1",
                    userAgent = "Mozilla/5.0",
                ),
                SessionToken(
                    id = UUID.fromString("00000000-0000-0000-0000-000000000199"),
                    token = "other-token",
                    userId = testUser.uuid,
                    expiryAt = LocalDateTime.now(ZoneOffset.UTC).plusHours(6),
                    ipAddress = "192.168.1.1",
                    userAgent = "Chrome",
                ),
            )
        `when`(authService.listSessions(testUser.uuid)).thenReturn(sessions)

        mockMvc
            .perform(
                get("/api/v1/auth/sessions")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].id").value("00000000-0000-0000-0000-000000000199"))
            .andExpect(jsonPath("$[0].current").value(true))
            .andExpect(jsonPath("$[0].ipAddress").value("127.0.0.1"))
            .andExpect(jsonPath("$[1].id").value("00000000-0000-0000-0000-000000000199"))
            .andExpect(jsonPath("$[1].current").value(false))
    }

    @Test
    fun `GET sessions should return empty list when no sessions`() {
        `when`(authService.listSessions(testUser.uuid)).thenReturn(emptyList())

        mockMvc
            .perform(
                get("/api/v1/auth/sessions")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(0))
    }

    @Test
    fun `DELETE session by id should return 200 on success`() {
        mockMvc
            .perform(
                delete("/api/v1/auth/sessions/00000000-0000-0000-0000-000000000199")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isOk)
            .andExpect(jsonPath("$.message").value("Session revoked"))
    }

    @Test
    fun `DELETE session by id should return 404 for non-owned session`() {
        `when`(authService.revokeSession(any(), any(), any()))
            .thenThrow(ResourceNotFoundException("Session not found"))

        mockMvc
            .perform(
                delete("/api/v1/auth/sessions/00000000-0000-0000-0000-000000000000")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isNotFound)
            .andExpect(jsonPath("$.detail").value("Session not found"))
    }

    @Test
    fun `DELETE session by id should return 400 when revoking the current session`() {
        `when`(authService.revokeSession(any(), any(), any()))
            .thenThrow(BusinessRuleException("Cannot revoke the current session"))

        mockMvc
            .perform(
                delete("/api/v1/auth/sessions/00000000-0000-0000-0000-000000000199")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.detail").value("Cannot revoke the current session"))
    }

    @Test
    fun `DELETE sessions should revoke others and return 200`() {
        mockMvc
            .perform(
                delete("/api/v1/auth/sessions")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isOk)
            .andExpect(jsonPath("$.message").value("All other sessions revoked"))
    }

    @Test
    fun `GET sessions should return 403 without session read permission`() {
        setupAuthWithPermissions()

        mockMvc
            .perform(
                get("/api/v1/auth/sessions")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isForbidden)
    }

    @Test
    fun `DELETE session should return 403 without session delete permission`() {
        setupAuthWithPermissions("session:read")

        mockMvc
            .perform(
                delete("/api/v1/auth/sessions/00000000-0000-0000-0000-000000000199")
                    .header("Authorization", "Bearer $currentToken"),
            ).andExpect(status().isForbidden)
    }
}
