package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.dto.CreateActivityRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateContactRequest
import com.aquinofroilan.tessera.domain.crm.model.CrmActivityType
import com.aquinofroilan.tessera.domain.crm.service.ContactService
import com.aquinofroilan.tessera.domain.crm.service.CrmActivityService
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CrmActivityAuditingIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var contacts: ContactService

    @Autowired
    private lateinit var activities: CrmActivityService

    @Autowired
    private lateinit var entityManager: EntityManager

    @Test
    fun `recording and completing an activity preserves its creation timestamp`() {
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
            "activity-$orgId",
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
        val contact = contacts.createContact(CreateContactRequest(firstName = "Test", lastName = "Contact"), orgId, userId)
        val activity =
            activities.createActivity(
                CreateActivityRequest(
                    type = CrmActivityType.TASK,
                    subject = "Follow up",
                    relatedContactId = contact.id,
                    dueAt = LocalDateTime.now().plusDays(1),
                ),
                orgId,
                userId,
            )
        entityManager.flush()
        entityManager.clear()

        val recorded = activities.getActivity(activity.id, orgId)
        val createdAt = requireNotNull(recorded.createdAt)
        val updatedAt = requireNotNull(recorded.updatedAt)
        assertThat(recorded.relatedContactId).isEqualTo(contact.id)

        activities.completeActivity(activity.id, orgId, userId)
        entityManager.flush()
        entityManager.clear()

        val completed = activities.getActivity(activity.id, orgId)
        assertThat(completed.completed).isTrue()
        assertThat(completed.createdAt).isEqualTo(createdAt)
        assertThat(completed.updatedAt).isAfterOrEqualTo(updatedAt)
    }
}
