package com.aquinofroilan.tessera.domain.crm.dto

import com.aquinofroilan.tessera.domain.crm.model.LeadSource
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID

data class LeadSourceRequest(
    @field:NotBlank
    @field:Size(max = 120)
    val name: String,
)

data class LeadSourceResponse(
    val id: UUID,
    val name: String,
    @param:JsonProperty("isActive")
    @get:JsonProperty("isActive")
    val isActive: Boolean,
) {
    companion object {
        fun from(source: LeadSource) = LeadSourceResponse(source.id, source.name, source.isActive)
    }
}
