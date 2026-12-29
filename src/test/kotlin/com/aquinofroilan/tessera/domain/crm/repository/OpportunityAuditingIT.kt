package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.dto.CreateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.UpdateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import com.aquinofroilan.tessera.domain.crm.service.OpportunityService
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OpportunityAuditingIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var entityManager: EntityManager

    @Autowired
    private lateinit var stages: PipelineStageRepository

    @Autowired
    private lateinit var opportunities: OpportunityService

    @Test
    fun `creating an opportunity sets audit timestamps and editing preserves creation time`() {
        val organizationId = UUID.randomUUID()
        val userId = UUID.randomUUID()
        val customerId = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO organizations
              (uuid, org_slug, name, legal_name, trade_name, base_currency,
               fiscal_year_start, timezone, status, inventory_costing_method,
               is_active, created_at)
            VALUES (?, ?, 'Opportunity test', 'Opportunity test', 'Opportunity test', 'USD',
                    current_timestamp, 'UTC', 'ACTIVE', 'WEIGHTED_AVERAGE', true, current_timestamp)
            """.trimIndent(),
            organizationId,
            "opportunity-$organizationId",
        )
        jdbc.update(
            """
            INSERT INTO users (uuid, username, email, first_name, last_name, password_hash, organization_id)
            VALUES (?, ?, ?, 'Test', 'User', 'unused', ?)
            """.trimIndent(),
            userId,
            userId.toString(),
            "$userId@example.com",
            organizationId,
        )
        jdbc.update(
            "INSERT INTO customers (id, name, organization_id) VALUES (?, 'Opportunity customer', ?)",
            customerId,
            organizationId,
        )
        val stage = stages.saveAndFlush(PipelineStage(organizationId = organizationId, code = "DISCOVERY", name = "Discovery"))

        val opportunity =
            opportunities.createOpportunity(
                CreateOpportunityRequest(
                    name = "Replacement pumps",
                    customerId = customerId,
                    stageId = stage.id,
                    amount = BigDecimal("34000.00"),
                    currency = "USD",
                ),
                organizationId,
                userId,
            )
        entityManager.flush()
        entityManager.clear()

        val created = opportunities.getOpportunity(opportunity.id, organizationId)
        val createdAt = requireNotNull(created.createdAt)
        val initialUpdatedAt = requireNotNull(created.updatedAt)

        opportunities.updateOpportunity(opportunity.id, UpdateOpportunityRequest(name = "Pump replacement"), organizationId)
        entityManager.flush()
        entityManager.clear()

        val updated = opportunities.getOpportunity(opportunity.id, organizationId)
        assertThat(updated.name).isEqualTo("Pump replacement")
        assertThat(updated.createdAt).isEqualTo(createdAt)
        assertThat(updated.updatedAt).isAfterOrEqualTo(initialUpdatedAt)
    }
}
