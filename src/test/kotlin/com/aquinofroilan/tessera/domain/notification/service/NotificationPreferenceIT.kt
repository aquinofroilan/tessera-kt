package com.aquinofroilan.tessera.domain.notification.service

import com.aquinofroilan.tessera.domain.notification.dto.CreateNotificationRequest
import com.aquinofroilan.tessera.domain.notification.dto.NotificationPreferenceEntry
import com.aquinofroilan.tessera.domain.notification.model.NotificationChannel
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@SpringBootTest(properties = ["tessera.notifications.email.enabled=false"])
@ActiveProfiles("test")
@Transactional
class NotificationPreferenceIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var preferences: NotificationPreferenceService

    @Autowired
    private lateinit var notifications: NotificationService

    @Test
    fun `saved in-app preferences filter future inbox deliveries and unread counts`() {
        val orgId = UUID.randomUUID()
        val userId = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO organizations
              (uuid, org_slug, name, legal_name, trade_name, base_currency, fiscal_year_start, timezone,
               status, inventory_costing_method, is_active, created_at)
            VALUES (?, ?, 'Test', 'Test', 'Test', 'USD', current_timestamp, 'UTC',
                    'ACTIVE', 'WEIGHTED_AVERAGE', true, current_timestamp)
            """.trimIndent(),
            orgId,
            "preferences-$orgId",
        )
        jdbc.update(
            """
            INSERT INTO users (uuid, username, email, first_name, last_name, password_hash, organization_id)
            VALUES (?, ?, ?, 'Test', 'User', 'unused', ?)
            """.trimIndent(),
            userId,
            userId.toString(),
            "$userId@example.com",
            orgId,
        )
        val kind = NotificationKinds.LEAVE_REQUEST_APPROVED
        val request = CreateNotificationRequest(recipientUserId = userId, kind = kind, title = "Leave approved")
        val first = notifications.publish(request, orgId)
        val optOut = NotificationPreferenceEntry(kind, NotificationChannel.IN_APP, false)
        assertThat(preferences.upsertAll(userId, orgId, listOf(optOut)).single().enabled).isFalse()
        assertThat(preferences.isEnabled(userId, orgId, kind, NotificationChannel.EMAIL)).isTrue()

        val hidden = notifications.publish(request, orgId)
        assertThat(hidden.inApp).isFalse()
        assertThat(notifications.listFor(userId, orgId).map { it.id }).containsExactly(first.id)
        assertThat(notifications.unreadCountFor(userId, orgId)).isEqualTo(1)

        assertThat(preferences.upsertAll(userId, orgId, listOf(optOut.copy(enabled = true)))).isEmpty()
        val latest = notifications.publish(request, orgId)
        assertThat(notifications.listFor(userId, orgId).map { it.id })
            .containsExactlyInAnyOrder(first.id, latest.id)
        assertThat(notifications.markAllRead(userId, orgId)).isEqualTo(2)
        assertThat(notifications.unreadCountFor(userId, orgId)).isZero()
    }
}
