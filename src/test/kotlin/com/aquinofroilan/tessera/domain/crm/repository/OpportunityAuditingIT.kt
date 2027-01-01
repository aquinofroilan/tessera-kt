package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.dto.CloseOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.ConvertLeadRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateLeadRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreatePipelineStageRequest
import com.aquinofroilan.tessera.domain.crm.dto.MoveOpportunityPipelineRequest
import com.aquinofroilan.tessera.domain.crm.dto.UpdateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import com.aquinofroilan.tessera.domain.crm.service.LeadService
import com.aquinofroilan.tessera.domain.crm.service.OpportunityService
import com.aquinofroilan.tessera.domain.crm.service.PipelineService
import com.aquinofroilan.tessera.domain.crm.service.PipelineStageService
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.transaction.TestTransaction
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

    @Autowired
    private lateinit var pipelines: PipelineService

    @Autowired
    private lateinit var stageService: PipelineStageService

    @Autowired
    private lateinit var leads: LeadService

    @Test
    fun `opportunity audit timestamps and stage history reflect successful changes`() {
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
        val pipeline = pipelines.defaultPipeline(organizationId)
        val stage =
            stages.saveAndFlush(PipelineStage(organizationId = organizationId, pipeline = pipeline, code = "DISCOVERY", name = "Discovery"))
        val proposal =
            stages.saveAndFlush(PipelineStage(organizationId = organizationId, pipeline = pipeline, code = "PROPOSAL", name = "Proposal"))
        val won =
            stages
                .saveAndFlush(PipelineStage(organizationId = organizationId, pipeline = pipeline, code = "WON", name = "Won", isWon = true))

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

        opportunities.updateOpportunity(opportunity.id, UpdateOpportunityRequest(name = "Pump replacement"), organizationId, userId)
        entityManager.flush()
        entityManager.clear()

        val updated = opportunities.getOpportunity(opportunity.id, organizationId)
        assertThat(updated.name).isEqualTo("Pump replacement")
        assertThat(updated.createdAt).isEqualTo(createdAt)
        assertThat(updated.updatedAt).isAfterOrEqualTo(initialUpdatedAt)

        opportunities.updateOpportunity(opportunity.id, UpdateOpportunityRequest(stageId = proposal.id), organizationId, userId)
        opportunities.updateOpportunity(opportunity.id, UpdateOpportunityRequest(stageId = proposal.id), organizationId, userId)
        opportunities.closeOpportunity(opportunity.id, CloseOpportunityRequest(stageId = won.id), organizationId, userId)

        entityManager.flush()
        jdbc.update("UPDATE crm_pipeline_stages SET name = 'Proposal sent' WHERE id = ?", proposal.id)
        entityManager.clear()
        val history = opportunities.listStageHistory(opportunity.id, organizationId, PageRequest.of(0, 2))
        assertThat(history.totalElements).isEqualTo(3)
        assertThat(history.content.map { it.toStage.name }).containsExactly("Won", "Proposal")
        assertThat(history.content.map { it.fromStage?.name }).containsExactly("Proposal", "Discovery")
        assertThat(history.content.map { it.changedBy.displayName }).containsOnly("Test User")
        val initial = opportunities.listStageHistory(opportunity.id, organizationId, PageRequest.of(1, 2)).content.single()
        assertThat(initial.fromStage).isNull()
        assertThat(initial.toStage.id).isEqualTo(stage.id)
        assertThatThrownBy {
            opportunities.listStageHistory(opportunity.id, UUID.randomUUID(), PageRequest.of(0, 2))
        }.isInstanceOf(ResourceNotFoundException::class.java)

        val lead = leads.createLead(CreateLeadRequest(fullName = "Test lead"), organizationId, userId)
        val (_, converted) =
            leads.convertLead(
                lead.id,
                ConvertLeadRequest(
                    customerId = customerId,
                    stageId = stage.id,
                    opportunityName = "Converted lead",
                    amount = BigDecimal.TEN,
                ),
                organizationId,
                userId,
            )
        val conversion = opportunities.listStageHistory(converted.id, organizationId, PageRequest.of(0, 2)).content.single()
        assertThat(conversion.fromStage).isNull()
        assertThat(conversion.toStage.id).isEqualTo(stage.id)
        assertThat(conversion.changedBy.id).isEqualTo(userId)

        val renewals = pipelines.create(organizationId, "Renewals")
        val renewalStage =
            stageService.createStage(
                CreatePipelineStageRequest(code = "DISCOVERY", name = "Renewal discovery"),
                organizationId,
                renewals.id,
            )
        assertThat(stageService.listStages(organizationId, true).map { it.id }).doesNotContain(renewalStage.id)
        assertThat(stageService.listStages(organizationId, true, renewals.id).map { it.id }).containsExactly(renewalStage.id)
        assertThatThrownBy {
            pipelines.get(renewals.id, UUID.randomUUID())
        }.isInstanceOf(ResourceNotFoundException::class.java)
        assertThatThrownBy {
            opportunities.updateOpportunity(converted.id, UpdateOpportunityRequest(stageId = renewalStage.id), organizationId, userId)
        }.isInstanceOf(BusinessRuleException::class.java)
        val moved =
            opportunities.moveToPipeline(
                converted.id,
                MoveOpportunityPipelineRequest(renewals.id, renewalStage.id),
                organizationId,
                userId,
            )
        assertThat(opportunities.response(moved).pipelineName).isEqualTo("Renewals")
        assertThat(opportunities.listOpportunities(organizationId, null, null, null, null).map { it.id })
            .containsExactly(opportunity.id)
        val renewalDeals = opportunities.listOpportunities(organizationId, null, customerId, null, null, renewals.id)
        assertThat(opportunities.responses(renewalDeals, organizationId).single().pipelineId).isEqualTo(renewals.id)
        val transfer = opportunities.listStageHistory(converted.id, organizationId, PageRequest.of(0, 2)).content.first()
        assertThat(transfer.fromStage?.id).isEqualTo(stage.id)
        assertThat(transfer.toStage.id).isEqualTo(renewalStage.id)

        pipelines.update(renewals.id, organizationId, null, false)
        assertThat(stageService.listStages(organizationId, true, renewals.id)).isEmpty()
        assertThat(opportunities.getOpportunity(converted.id, organizationId).stageId).isEqualTo(renewalStage.id)

        TestTransaction.flagForRollback()
        TestTransaction.end()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM crm_opportunity_stage_history WHERE organization_id = ?",
                Long::class.java,
                organizationId,
            ),
        ).isZero()
    }
}
