package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.crm.dto.CreateLeadRequest
import com.aquinofroilan.tessera.domain.crm.dto.LeadResponse
import com.aquinofroilan.tessera.domain.crm.dto.UpdateLeadRequest
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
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
class LeadSourceIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var entityManager: EntityManager

    @Autowired
    private lateinit var sources: LeadSourceService

    @Autowired
    private lateinit var leads: LeadService

    @Test
    fun `catalog is organization scoped and existing leads retain deactivated selections`() {
        val organization = insertOrganization()
        val otherOrganization = insertOrganization()
        val user = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO users (uuid, username, email, first_name, last_name, password_hash, organization_id)
            VALUES (?, ?, ?, 'Test', 'User', 'unused', ?)
            """.trimIndent(),
            user,
            user.toString(),
            "$user@example.com",
            organization,
        )
        val referral = sources.create(organization, "Referral")
        val otherReferral = sources.create(otherOrganization, "Referral")
        val request = CreateLeadRequest(fullName = "Ada", sourceId = referral.id)
        val lead = leads.createLead(request, organization, user)

        sources.rename(organization, referral.id, "Customer referral")
        sources.deactivate(organization, referral.id)
        entityManager.flush()
        entityManager.clear()

        assertThat(sources.list(organization, activeOnly = true)).isEmpty()
        assertThat(sources.list(otherOrganization, activeOnly = true).map { it.id }).containsExactly(otherReferral.id)
        val inactiveReferral = sources.list(organization, activeOnly = false).single()
        assertThat(inactiveReferral.id).isEqualTo(referral.id)
        assertThat(inactiveReferral.organization.uuid).isEqualTo(organization)
        val edited = LeadResponse.from(leads.updateLead(lead.id, UpdateLeadRequest(notes = "Follow up"), organization))
        assertThat(edited.sourceName).isEqualTo("Customer referral")
        assertThat(edited.sourceId).isEqualTo(referral.id)

        leads.updateLead(lead.id, UpdateLeadRequest(clearSource = true), organization)
        entityManager.flush()
        entityManager.clear()
        assertThat(leads.getLead(lead.id, organization).source).isNull()
        assertThatThrownBy { leads.createLead(request, organization, user) }
            .isInstanceOf(BusinessRuleException::class.java)
        assertThatThrownBy { leads.createLead(request.copy(sourceId = otherReferral.id), organization, user) }
            .isInstanceOf(ResourceNotFoundException::class.java)
    }

    private fun insertOrganization(): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO organizations
              (uuid, org_slug, name, legal_name, trade_name, base_currency,
               fiscal_year_start, timezone, status, inventory_costing_method,
               is_active, created_at)
            VALUES (?, ?, ?, ?, ?, 'USD', current_timestamp, 'UTC',
                    'ACTIVE', 'WEIGHTED_AVERAGE', true, current_timestamp)
            """.trimIndent(),
            id,
            "lead-source-$id",
            "CRM test $id",
            "CRM test $id",
            "CRM test $id",
        )
        return id
    }
}
