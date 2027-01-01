package com.aquinofroilan.tessera.domain.crm.dto

import com.aquinofroilan.tessera.domain.crm.model.Lead
import com.aquinofroilan.tessera.domain.crm.model.LeadStatus
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class CreateLeadRequest(
    @field:NotBlank(message = "Full name is required")
    val fullName: String,
    val company: String? = null,
    @field:Email
    val email: String? = null,
    val phone: String? = null,
    val sourceId: UUID? = null,
    val ownerUserId: UUID? = null,
    val notes: String? = null,
)

data class UpdateLeadRequest(
    val fullName: String? = null,
    val company: String? = null,
    @field:Email
    val email: String? = null,
    val phone: String? = null,
    val sourceId: UUID? = null,
    val clearSource: Boolean = false,
    val status: LeadStatus? = null,
    val ownerUserId: UUID? = null,
    val notes: String? = null,
)

data class ConvertLeadRequest(
    val pipelineId: UUID? = null,
    @field:NotNull(message = "Customer ID is required for conversion")
    val customerId: UUID,
    val primaryContactId: UUID? = null,
    @field:NotNull(message = "Stage ID is required")
    val stageId: UUID,
    @field:NotBlank(message = "Opportunity name is required")
    val opportunityName: String,
    @field:NotNull(message = "Amount is required")
    @field:Positive(message = "Amount must be positive")
    val amount: BigDecimal?,
    val currency: String? = null,
    val expectedCloseDate: LocalDate? = null,
    val ownerUserId: UUID? = null,
    val notes: String? = null,
)

data class LeadResponse(
    val id: UUID,
    val fullName: String,
    val company: String?,
    val email: String?,
    val phone: String?,
    val sourceId: UUID?,
    val sourceName: String?,
    val status: LeadStatus,
    val ownerUserId: UUID?,
    val notes: String?,
    val convertedToOpportunityId: UUID?,
) {
    companion object {
        fun from(l: Lead) =
            LeadResponse(
                id = l.id,
                fullName = l.fullName,
                company = l.company,
                email = l.email,
                phone = l.phone,
                sourceId = l.source?.id,
                sourceName = l.source?.name,
                status = l.status,
                ownerUserId = l.ownerUserId,
                notes = l.notes,
                convertedToOpportunityId = l.convertedToOpportunityId,
            )
    }
}
