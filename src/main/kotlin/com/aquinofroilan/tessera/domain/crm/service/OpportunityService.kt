package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.auth.repository.UserRepository
import com.aquinofroilan.tessera.domain.crm.dto.CloseOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateOpportunityRequest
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
        if (!stage.isActive) {
            throw BusinessRuleException("Pipeline stage '${stage.code}' is inactive")
        }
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
    ): List<Opportunity> =
        when {
            status != null -> opportunityRepository.findByOrganizationIdAndStatus(organizationId, status)
            customerId != null -> opportunityRepository.findByOrganizationIdAndCustomerId(organizationId, customerId)
            stageId != null -> opportunityRepository.findByOrganizationIdAndStageId(organizationId, stageId)
            ownerUserId != null -> opportunityRepository.findByOrganizationIdAndOwnerUserId(organizationId, ownerUserId)
            else -> opportunityRepository.findByOrganizationId(organizationId)
        }

    @Transactional(readOnly = true)
    fun listStageHistory(
        id: UUID,
        organizationId: UUID,
        pageable: Pageable,
    ): Page<OpportunityStageEventResponse> {
        getOpportunity(id, organizationId)
        val events = stageHistory.findByOrganizationUuidAndOpportunityIdOrderByChangedAtDescIdDesc(organizationId, id, pageable)
        val actors =
            users.findAllById(events.content.map { it.changedBy }.distinct()).associate { user ->
                user.uuid to "${user.firstName} ${user.lastName}".trim().ifBlank { user.username }
            }
        return events.map { event ->
            OpportunityStageEventResponse(
                id = event.id,
                opportunityId = id,
                fromStage =
                    event.fromStageId?.let {
                        OpportunityStageEventResponse.Stage(it, requireNotNull(event.fromStageName))
                    },
                toStage = OpportunityStageEventResponse.Stage(event.toStageId, event.toStageName),
                changedAt = event.changedAt,
                changedBy = OpportunityStageEventResponse.Actor(event.changedBy, actors[event.changedBy]),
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
            if (!stage.isActive) throw BusinessRuleException("Pipeline stage '${stage.code}' is inactive")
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
                fromStageId = previousStageId,
                fromStageName = previousStage?.name,
                toStageId = stage.id,
                toStageName = stage.name,
                changedBy = userId,
            ),
        )
    }

    private fun orgCurrency(organizationId: UUID): String =
        organizationRepository.findById(organizationId).map { it.baseCurrency }.orElse("USD")

    fun amountZero(): BigDecimal = BigDecimal.ZERO
}
