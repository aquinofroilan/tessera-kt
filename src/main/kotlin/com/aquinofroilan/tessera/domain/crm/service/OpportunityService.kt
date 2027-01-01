package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.auth.repository.UserRepository
import com.aquinofroilan.tessera.domain.crm.dto.CloseOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.MoveOpportunityPipelineRequest
import com.aquinofroilan.tessera.domain.crm.dto.OpportunityResponse
import com.aquinofroilan.tessera.domain.crm.dto.OpportunityStageEventResponse
import com.aquinofroilan.tessera.domain.crm.dto.UpdateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.model.Opportunity
import com.aquinofroilan.tessera.domain.crm.model.OpportunityStageEvent
import com.aquinofroilan.tessera.domain.crm.model.OpportunityStatus
import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import com.aquinofroilan.tessera.domain.crm.repository.OpportunityRepository
import com.aquinofroilan.tessera.domain.crm.repository.OpportunityStageHistoryRepository
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.domain.sales.service.CustomerService
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Service
class OpportunityService(
    private val opportunityRepository: OpportunityRepository,
    private val customerService: CustomerService,
    private val contactService: ContactService,
    private val pipelineStageService: PipelineStageService,
    private val organizationRepository: OrganizationRepository,
    private val stageHistory: OpportunityStageHistoryRepository,
    private val users: UserRepository,
) {
    @Transactional
    fun createOpportunity(
        request: CreateOpportunityRequest,
        organizationId: UUID,
        createdBy: UUID,
        sourceLeadId: UUID? = null,
    ): Opportunity {
        val customer = customerService.getCustomer(request.customerId, organizationId)
        if (!customer.isActive) {
            throw BusinessRuleException("Customer is inactive")
        }
        val stage = pipelineStageService.getStage(request.stageId, organizationId)
        val pipeline = pipelineStageService.resolvePipeline(organizationId, request.pipelineId)
        validateStage(stage, pipeline.id)
        if (stage.isWon || stage.isLost) {
            throw BusinessRuleException("New opportunities must start in a non-terminal stage")
        }
        if (request.primaryContactId != null) {
            val c = contactService.getContact(request.primaryContactId, organizationId)
            if (c.customerId != null && c.customerId != customer.id) {
                throw BusinessRuleException("Contact is linked to a different customer")
            }
        }
        val amount = request.amount ?: throw BusinessRuleException("Amount is required")
        val currency = request.currency?.uppercase() ?: orgCurrency(organizationId)
        val opportunity =
            opportunityRepository.save(
                Opportunity(
                    organizationId = organizationId,
                    name = request.name.trim(),
                    customerId = customer.id,
                    primaryContactId = request.primaryContactId,
                    stageId = stage.id,
                    amount = amount,
                    currency = currency,
                    expectedCloseDate = request.expectedCloseDate,
                    ownerUserId = request.ownerUserId,
                    sourceLeadId = sourceLeadId,
                    notes = request.notes,
                    createdBy = createdBy,
                ),
            )
        recordStage(opportunity, null, stage, createdBy)
        return opportunity
    }

    fun getOpportunity(
        id: UUID,
        organizationId: UUID,
    ): Opportunity {
        val o =
            opportunityRepository.findById(id).orElseThrow {
                ResourceNotFoundException("Opportunity not found: $id")
            }
        if (o.organizationId != organizationId) {
            throw ResourceNotFoundException("Opportunity not found: $id")
        }
        return o
    }

    fun listOpportunities(
        organizationId: UUID,
        status: OpportunityStatus?,
        customerId: UUID?,
        stageId: UUID?,
        ownerUserId: UUID?,
        pipelineId: UUID? = null,
    ): List<Opportunity> {
        val pipeline = pipelineStageService.resolvePipeline(organizationId, pipelineId)
        return opportunityRepository.findInPipeline(organizationId, pipeline.id, status, customerId, stageId, ownerUserId)
    }

    fun response(opportunity: Opportunity): OpportunityResponse =
        OpportunityResponse.from(opportunity, pipelineStageService.getStage(opportunity.stageId, opportunity.organizationId).pipeline)

    fun responses(
        opportunities: List<Opportunity>,
        organizationId: UUID,
    ): List<OpportunityResponse> {
        if (opportunities.isEmpty()) return emptyList()
        val pipelines = pipelineStageService.pipelinesByStage(organizationId, opportunities.map { it.stageId }.distinct())
        return opportunities.map { OpportunityResponse.from(it, pipelines.getValue(it.stageId)) }
    }

    @Transactional(readOnly = true)
    fun listStageHistory(
        id: UUID,
        organizationId: UUID,
        pageable: Pageable,
    ): Page<OpportunityStageEventResponse> {
        getOpportunity(id, organizationId)
        val events = stageHistory.findByOrganizationUuidAndOpportunityIdOrderByChangedAtDescIdDesc(organizationId, id, pageable)
        return events.map { event ->
            val actor = event.changedBy
            OpportunityStageEventResponse(
                id = event.id,
                opportunityId = id,
                fromStage =
                    event.fromStage?.let {
                        OpportunityStageEventResponse.Stage(it.id, requireNotNull(event.fromStageName))
                    },
                toStage = OpportunityStageEventResponse.Stage(event.toStage.id, event.toStageName),
                changedAt = event.changedAt,
                changedBy =
                    OpportunityStageEventResponse.Actor(
                        actor.uuid,
                        "${actor.firstName} ${actor.lastName}".trim().ifBlank { actor.username },
                    ),
            )
        }
    }

    @Transactional
    fun updateOpportunity(
        id: UUID,
        request: UpdateOpportunityRequest,
        organizationId: UUID,
        userId: UUID,
    ): Opportunity {
        val o = lockOpportunity(id, organizationId)
        if (o.status != OpportunityStatus.OPEN) {
            throw BusinessRuleException("Cannot edit a ${o.status} opportunity")
        }
        val previousStageId = o.stageId
        val stage = request.stageId?.takeIf { it != previousStageId }?.let { pipelineStageService.getStage(it, organizationId) }
        if (stage != null) {
            val previousPipeline = pipelineStageService.getStage(previousStageId, organizationId).pipeline
            validateStage(stage, previousPipeline.id)
            if (stage.isWon || stage.isLost) {
                throw BusinessRuleException("Use the close endpoint to move into a terminal stage")
            }
        }
        if (request.primaryContactId != null && request.primaryContactId != o.primaryContactId) {
            val c = contactService.getContact(request.primaryContactId, organizationId)
            if (c.customerId != null && c.customerId != o.customerId) {
                throw BusinessRuleException("Contact is linked to a different customer")
            }
        }
        val updated =
            opportunityRepository.save(
                o.copy(
                    name = request.name?.trim() ?: o.name,
                    primaryContactId = request.primaryContactId ?: o.primaryContactId,
                    stageId = request.stageId ?: o.stageId,
                    amount = request.amount ?: o.amount,
                    currency = request.currency?.uppercase() ?: o.currency,
                    expectedCloseDate = request.expectedCloseDate ?: o.expectedCloseDate,
                    ownerUserId = request.ownerUserId ?: o.ownerUserId,
                    notes = request.notes ?: o.notes,
                ),
            )
        if (stage != null) recordStage(updated, previousStageId, stage, userId)
        return updated
    }

    @Transactional
    fun closeOpportunity(
        id: UUID,
        request: CloseOpportunityRequest,
        organizationId: UUID,
        userId: UUID,
    ): Opportunity {
        val o = lockOpportunity(id, organizationId)
        if (o.status != OpportunityStatus.OPEN) {
            throw BusinessRuleException("Opportunity is already ${o.status}")
        }
        val previousStageId = o.stageId
        val stage = pipelineStageService.getStage(request.stageId, organizationId)
        val previousPipeline = pipelineStageService.getStage(previousStageId, organizationId).pipeline
        validateStage(stage, previousPipeline.id)
        if (!stage.isWon && !stage.isLost) {
            throw BusinessRuleException("Closing stage must be flagged is_won or is_lost")
        }
        val nextStatus = if (stage.isWon) OpportunityStatus.WON else OpportunityStatus.LOST
        val closed =
            opportunityRepository.save(
                o.copy(
                    stageId = stage.id,
                    status = nextStatus,
                    notes = request.notes ?: o.notes,
                    closedAt = LocalDateTime.now(),
                    closedBy = userId,
                ),
            )
        if (stage.id != previousStageId) recordStage(closed, previousStageId, stage, userId)
        return closed
    }

    /** An open opportunity can transfer to a non-terminal stage in another active pipeline. */
    @Transactional
    fun moveToPipeline(
        id: UUID,
        request: MoveOpportunityPipelineRequest,
        organizationId: UUID,
        userId: UUID,
    ): Opportunity {
        val opportunity = lockOpportunity(id, organizationId)
        if (opportunity.status != OpportunityStatus.OPEN) {
            throw BusinessRuleException("Only open opportunities can move to another pipeline")
        }
        val previousStageId = opportunity.stageId
        val previousStage = pipelineStageService.getStage(previousStageId, organizationId)
        val destination = pipelineStageService.resolvePipeline(organizationId, request.pipelineId)
        val stage = pipelineStageService.getStage(request.stageId, organizationId)
        validateStage(stage, destination.id)
        if (destination.id == previousStage.pipeline.id || stage.isWon || stage.isLost) {
            throw BusinessRuleException("Choose an open stage in another pipeline")
        }
        val moved = opportunityRepository.save(opportunity.copy(stageId = stage.id))
        recordStage(moved, previousStageId, stage, userId)
        return moved
    }

    @Transactional
    fun abandonOpportunity(
        id: UUID,
        organizationId: UUID,
        userId: UUID,
    ): Opportunity {
        val o = lockOpportunity(id, organizationId)
        if (o.status != OpportunityStatus.OPEN) {
            throw BusinessRuleException("Opportunity is already ${o.status}")
        }
        return opportunityRepository.save(
            o.copy(
                status = OpportunityStatus.ABANDONED,
                closedAt = LocalDateTime.now(),
                closedBy = userId,
            ),
        )
    }

    private fun lockOpportunity(
        id: UUID,
        organizationId: UUID,
    ): Opportunity =
        opportunityRepository.findByIdAndOrganizationId(id, organizationId)
            ?: throw ResourceNotFoundException("Opportunity not found: $id")

    private fun validateStage(
        stage: PipelineStage,
        pipelineId: UUID,
    ) {
        if (stage.pipeline.id != pipelineId) throw BusinessRuleException("Pipeline stage belongs to a different pipeline")
        if (!stage.pipeline.isActive) throw BusinessRuleException("Pipeline '${stage.pipeline.name}' is inactive")
        if (!stage.isActive) throw BusinessRuleException("Pipeline stage '${stage.code}' is inactive")
    }

    private fun recordStage(
        opportunity: Opportunity,
        previousStageId: UUID?,
        stage: PipelineStage,
        userId: UUID,
    ) {
        val previousStage = previousStageId?.let { pipelineStageService.getStage(it, opportunity.organizationId) }
        stageHistory.save(
            OpportunityStageEvent(
                organization = organizationRepository.getReferenceById(opportunity.organizationId),
                opportunity = opportunity,
                fromStage = previousStage,
                fromStageName = previousStage?.name,
                toStage = stage,
                toStageName = stage.name,
                changedBy = users.getReferenceById(userId),
            ),
        )
    }

    private fun orgCurrency(organizationId: UUID): String =
        organizationRepository.findById(organizationId).map { it.baseCurrency }.orElse("USD")

    fun amountZero(): BigDecimal = BigDecimal.ZERO
}
