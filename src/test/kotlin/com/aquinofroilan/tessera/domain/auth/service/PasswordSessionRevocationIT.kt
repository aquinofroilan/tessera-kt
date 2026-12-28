package com.aquinofroilan.tessera.domain.auth.service

import com.aquinofroilan.tessera.domain.auth.repository.RefreshTokenRepository
import com.aquinofroilan.tessera.domain.auth.repository.SessionTokenRepository
import com.aquinofroilan.tessera.domain.auth.repository.UserRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.ActiveProfiles
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
class PasswordSessionRevocationIT {
    @Autowired
    private lateinit var auth: AuthService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var users: UserRepository

    @Autowired
    private lateinit var sessions: SessionTokenRepository

    @Autowired
    private lateinit var refreshTokens: RefreshTokenRepository

    @Autowired
    private lateinit var passwords: PasswordEncoder

    private val organizationId = UUID.randomUUID()
    private val userId = UUID.randomUUID()
    private val email = "$userId@example.com"
    private val sessionId = UUID.randomUUID()
    private val refreshId = UUID.randomUUID()
    private val currentPassword = "fixture-old-password"
    private val newPassword = "fixture-new-password"

    @BeforeEach
    fun seedAccountWithSession() {
        jdbc.update(
            """
            INSERT INTO organizations (uuid, org_slug, name, legal_name, trade_name, base_currency, fiscal_year_start, timezone)
            VALUES (?, ?, ?, 'Test', 'Test', 'USD', current_timestamp, 'UTC')
            """.trimIndent(),
            organizationId,
            "test-$organizationId",
            "Org $organizationId",
        )
        jdbc.update(
            """
            INSERT INTO users (uuid, username, email, first_name, last_name, password_hash, organization_id)
            VALUES (?, ?, ?, 'Test', 'User', ?, ?)
            """.trimIndent(),
            userId,
            userId.toString(),
            email,
            passwords.encode(currentPassword),
            organizationId,
        )
        jdbc.update(
            "INSERT INTO session_tokens (id, token, user_id, expiry_at) VALUES (?, ?, ?, current_timestamp + interval '1 day')",
            sessionId,
            "session-$sessionId",
            userId,
        )
        jdbc.update(
            """
            INSERT INTO refresh_tokens (id, token_hash, user_id, session_token_id, expiry_at)
            VALUES (?, ?, ?, ?, current_timestamp + interval '1 day')
            """.trimIndent(),
            refreshId,
            "refresh-$refreshId",
            userId,
            sessionId,
        )
    }

    @Test
    fun `password change commits and revokes the session and refresh token`() {
        auth.changePassword(users.findById(userId).orElseThrow(), currentPassword, newPassword)

        assertUpdatedPasswordAndRevokedTokens()
    }

    @Test
    fun `password reset commits and revokes the session and refresh token`() {
        auth.resetPassword(requireNotNull(auth.forgotPassword(email)), newPassword)

        assertUpdatedPasswordAndRevokedTokens()
    }

    private fun assertUpdatedPasswordAndRevokedTokens() {
        val updated = users.findById(userId).orElseThrow()
        assertThat(passwords.matches(newPassword, updated.passwordHash)).isTrue()
        assertThat(sessions.existsById(sessionId)).isFalse()
        assertThat(refreshTokens.existsById(refreshId)).isFalse()
    }
}
