package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.crm.dto.ConvertLeadRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateLeadRequest
import com.aquinofroilan.tessera.domain.crm.dto.CreateOpportunityRequest
import com.aquinofroilan.tessera.domain.crm.dto.UpdateLeadRequest
import com.aquinofroilan.tessera.domain.crm.model.Lead
import com.aquinofroilan.tessera.domain.crm.model.LeadSource
import com.aquinofroilan.tessera.domain.crm.model.LeadStatus
import com.aquinofroilan.tessera.domain.crm.model.Opportunity
import com.aquinofroilan.tessera.domain.crm.model.OpportunityStatus
import com.aquinofroilan.tessera.domain.crm.repository.LeadRepository
import com.aquinofroilan.tessera.domain.organization.model.Organizations
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import java.math.BigDecimal
import java.util.Optional
import java.util.UUID

class LeadServiceTest {
    private val leadId = java.util.UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val oppId = java.util.UUID.fromString("00000000-0000-0000-0000-000000000002")
    private val custId = java.util.UUID.fromString("00000000-0000-0000-0000-000000000003")
    private val stageId = java.util.UUID.fromString("00000000-0000-0000-0000-000000000004")
    private lateinit var repository: LeadRepository
    private lateinit var opportunityService: OpportunityService
    private lateinit var leadSourceService: LeadSourceService
    private lateinit var service: LeadService

    private val orgId = java.util.UUID.randomUUID()
    private val organization = mock(Organizations::class.java)
    private val userId = java.util.UUID.randomUUID()

    @BeforeEach
    fun setup() {
        repository = mock(LeadRepository::class.java)
        opportunityService = mock(OpportunityService::class.java)
        leadSourceService = mock(LeadSourceService::class.java)
        whenever(repository.save(any<Lead>())).thenAnswer { it.arguments[0] }
        service = LeadService(repository, opportunityService, leadSourceService)
    }

    @Test
    fun `create persists a lead with NEW status`() {
        val lead = service.createLead(CreateLeadRequest(fullName = "Ada Lovelace"), orgId, userId)
        assertThat(lead.fullName).isEqualTo("Ada Lovelace")
        assertThat(lead.status).isEqualTo(LeadStatus.NEW)
    }

    @Test
    fun `create assigns an active source from the lead organization`() {
        val source = LeadSource(organization = organization, name = "Referral")
        whenever(leadSourceService.getForUpdate(orgId, source.id)).thenReturn(source)

        val lead = service.createLead(CreateLeadRequest(fullName = "Ada", sourceId = source.id), orgId, userId)

        assertThat(lead.source).isEqualTo(source)
    }

    @Test
    fun `create rejects inactive sources`() {
        val source = LeadSource(organization = organization, name = "Referral", isActive = false)
        whenever(leadSourceService.getForUpdate(orgId, source.id)).thenReturn(source)

        assertThatThrownBy {
            service.createLead(CreateLeadRequest(fullName = "Ada", sourceId = source.id), orgId, userId)
        }.isInstanceOf(BusinessRuleException::class.java)
    }

    @Test
    fun `create rejects sources missing from the lead organization`() {
        val sourceId = UUID.randomUUID()
        whenever(leadSourceService.getForUpdate(orgId, sourceId)).thenThrow(ResourceNotFoundException("Lead source not found"))

        assertThatThrownBy {
            service.createLead(CreateLeadRequest(fullName = "Ada", sourceId = sourceId), orgId, userId)
        }.isInstanceOf(ResourceNotFoundException::class.java)
    }

    @Test
    fun `update preserves an inactive source unless asked to clear it`() {
        val source = LeadSource(organization = organization, name = "Referral", isActive = false)
        whenever(repository.findById(leadId)).thenReturn(Optional.of(lead(LeadStatus.NEW).copy(source = source)))

        val edited = service.updateLead(leadId, UpdateLeadRequest(notes = "Follow up"), orgId)
        val cleared = service.updateLead(leadId, UpdateLeadRequest(clearSource = true), orgId)

        assertThat(edited.source).isEqualTo(source)
        assertThat(cleared.source).isNull()
    }

    @Test
    fun `update rejects setting status to CONVERTED directly`() {
        whenever(repository.findById(leadId)).thenReturn(
            Optional.of(lead(LeadStatus.NEW)),
        )
        assertThatThrownBy {
            service.updateLead(leadId, UpdateLeadRequest(status = LeadStatus.CONVERTED), orgId)
        }.isInstanceOf(BusinessRuleException::class.java)
    }

    @Test
    fun `convert flips status and stamps converted_to_opportunity_id`() {
        whenever(repository.findById(leadId)).thenReturn(Optional.of(lead(LeadStatus.QUALIFIED)))
        val opp = stubOpportunity(oppId)
        whenever(opportunityService.createOpportunity(any<CreateOpportunityRequest>(), any(), any(), any())).thenReturn(opp)

        val (updatedLead, returnedOpp) =
            service.convertLead(
                leadId,
                ConvertLeadRequest(
                    customerId = custId,
                    stageId = stageId,
                    opportunityName = "Deal",
                    amount = BigDecimal("1000"),
                ),
                orgId,
                userId,
            )

        assertThat(updatedLead.status).isEqualTo(LeadStatus.CONVERTED)
        assertThat(updatedLead.convertedToOpportunityId).isEqualTo(oppId)
        assertThat(returnedOpp.id).isEqualTo(oppId)
    }

    @Test
    fun `convert rejects already-converted leads`() {
        whenever(repository.findById(leadId)).thenReturn(Optional.of(lead(LeadStatus.CONVERTED).copy(convertedToOpportunityId = oppId)))
        assertThatThrownBy {
            service.convertLead(
                leadId,
                ConvertLeadRequest(
                    customerId = custId,
                    stageId = stageId,
                    opportunityName = "Deal",
                    amount = BigDecimal("1000"),
                ),
                orgId,
                userId,
            )
        }.isInstanceOf(BusinessRuleException::class.java)
    }

    private fun lead(status: LeadStatus) =
        Lead(
            id = leadId,
            organizationId = orgId,
            fullName = "Ada",
            status = status,
            createdBy = userId,
        )

    private fun stubOpportunity(id: java.util.UUID) =
        Opportunity(
            id = id,
            organizationId = orgId,
            name = "Deal",
            customerId = custId,
            stageId = stageId,
            amount = BigDecimal("1000"),
            currency = "USD",
            status = OpportunityStatus.OPEN,
            createdBy = userId,
        )
}
