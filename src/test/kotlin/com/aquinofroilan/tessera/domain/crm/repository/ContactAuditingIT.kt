package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.dto.CreateContactRequest
import com.aquinofroilan.tessera.domain.crm.dto.UpdateContactRequest
import com.aquinofroilan.tessera.domain.crm.service.ContactService
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ContactAuditingIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var contacts: ContactService

    @Autowired
    private lateinit var entityManager: EntityManager

    @Test
    fun `creating and editing a contact preserves audit timestamps`() {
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
            "contact-$orgId",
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
        entityManager.flush()
        entityManager.clear()
        val created = contacts.getContact(contact.id, orgId)
        val createdAt = requireNotNull(created.createdAt)
        val updatedAt = requireNotNull(created.updatedAt)

        contacts.updateContact(contact.id, UpdateContactRequest(jobTitle = "Buyer"), orgId)
        entityManager.flush()
        entityManager.clear()

        val updated = contacts.getContact(contact.id, orgId)
        assertThat(updated.jobTitle).isEqualTo("Buyer")
        assertThat(updated.createdAt).isEqualTo(createdAt)
        assertThat(updated.updatedAt).isAfterOrEqualTo(updatedAt)
    }
}
