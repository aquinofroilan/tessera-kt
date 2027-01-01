package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.crm.dto.ConvertLeadRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateLeadRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.UpdateLeadRequest
import com.aquinofroilan.tessera.domain.crm.model.Lead
import com.aquinofroilan.tessera.domain.crm.model.LeadSource
import com.aquinofroilan.tessera.domain.crm.model.LeadStatus
import com.aquinofroilan.tessera.domain.crm.model.Opportunity
import com.aquinofroilan.tessera.domain.crm.repository.LeadRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

@Service
class LeadService(
    private val leadRepository: LeadRepository,
    private val opportunityService: OpportunityService,
    private val leadSourceService: LeadSourceService,
) {
    @Transactional
    fun createLead(
        request: CreateLeadRequest,
        organizationId: UUID,
        userId: UUID,
    ): Lead {
        if (request.fullName.isBlank()) {
            throw BusinessRuleException("Full name is required")
        }
        return leadRepository.save(
            Lead(
                organizationId = organizationId,
                fullName = request.fullName.trim(),
                company = request.company?.trim(),
                email = request.email?.trim(),
                phone = request.phone?.trim(),
                source = request.sourceId?.let { assignableSource(organizationId, it) },
                ownerUserId = request.ownerUserId,
                notes = request.notes,
                createdBy = userId,
            ),
        )
    }

    fun getLead(
        id: UUID,
        organizationId: UUID,
    ): Lead {
        val l =
            leadRepository.findById(id).orElseThrow {
                ResourceNotFoundException("Lead not found: $id")
            }
        if (l.organizationId != organizationId) {
            throw ResourceNotFoundException("Lead not found: $id")
        }
        return l
    }

    fun listLeads(
        organizationId: UUID,
        status: LeadStatus?,
        ownerUserId: UUID?,
    ): List<Lead> =
        when {
            status != null -> leadRepository.findByOrganizationIdAndStatus(organizationId, status)
            ownerUserId != null -> leadRepository.findByOrganizationIdAndOwnerUserId(organizationId, ownerUserId)
            else -> leadRepository.findByOrganizationId(organizationId)
        }

    @Transactional
    fun updateLead(
        id: UUID,
        request: UpdateLeadRequest,
        organizationId: UUID,
    ): Lead {
        val l = getLead(id, organizationId)
        if (l.status == LeadStatus.CONVERTED) {
            throw BusinessRuleException("Cannot edit a CONVERTED lead")
        }
        if (request.status == LeadStatus.CONVERTED) {
            throw BusinessRuleException("Use the convert endpoint to convert a lead")
        }
        if (request.clearSource && request.sourceId != null) {
            throw BusinessRuleException("Provide either sourceId or clearSource")
        }
        val sourceId = request.sourceId
        val source =
            when {
                request.clearSource -> null
                sourceId == null || sourceId == l.source?.id -> l.source
                else -> assignableSource(organizationId, sourceId)
            }
        return leadRepository.save(
            l.copy(
                fullName = request.fullName?.trim() ?: l.fullName,
                company = request.company?.trim() ?: l.company,
                email = request.email?.trim() ?: l.email,
                phone = request.phone?.trim() ?: l.phone,
                source = source,
                status = request.status ?: l.status,
                ownerUserId = request.ownerUserId ?: l.ownerUserId,
                notes = request.notes ?: l.notes,
            ),
        )
    }

    private fun assignableSource(
        organizationId: UUID,
        sourceId: UUID,
    ): LeadSource {
        val source = leadSourceService.getForUpdate(organizationId, sourceId)
        if (!source.isActive) {
            throw BusinessRuleException("Lead source is inactive")
        }
        return source
    }

    @Transactional
    fun convertLead(
        id: UUID,
        request: ConvertLeadRequest,
        organizationId: UUID,
        userId: UUID,
    ): Pair<Lead, Opportunity> {
        val lead = getLead(id, organizationId)
        if (lead.status == LeadStatus.CONVERTED) {
            throw BusinessRuleException("Lead is already converted to opportunity ${lead.convertedToOpportunityId}")
        }
        if (lead.status == LeadStatus.DISQUALIFIED) {
            throw BusinessRuleException("Cannot convert a DISQUALIFIED lead; re-qualify first")
        }
        val opportunity =
            opportunityService.createOpportunity(
                CreateOpportunityRequest(
                    name = request.opportunityName,
                    customerId = request.customerId,
                    primaryContactId = request.primaryContactId,
                    stageId = request.stageId,
                    pipelineId = request.pipelineId,
                    amount = request.amount,
                    currency = request.currency,
                    expectedCloseDate = request.expectedCloseDate,
                    ownerUserId = request.ownerUserId ?: lead.ownerUserId,
                    notes = request.notes,
                ),
                organizationId,
                userId,
                sourceLeadId = lead.id,
            )
        val saved =
            leadRepository.save(
                lead.copy(
                    status = LeadStatus.CONVERTED,
                    convertedToOpportunityId = opportunity.id,
                    convertedAt = LocalDateTime.now(),
                ),
            )
        return saved to opportunity
    }

    @Transactional
    fun disqualifyLead(
        id: UUID,
        organizationId: UUID,
    ): Lead {
        val l = getLead(id, organizationId)
        if (l.status == LeadStatus.CONVERTED) {
            throw BusinessRuleException("Cannot disqualify a CONVERTED lead")
        }
        if (l.status == LeadStatus.DISQUALIFIED) return l
        return leadRepository.save(l.copy(status = LeadStatus.DISQUALIFIED))
    }
}
