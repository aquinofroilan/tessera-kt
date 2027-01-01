package com.aquinofroilan.tessera.domain.crm.dto

import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.util.UUID

data class CreatePipelineStageRequest(
    @field:NotBlank(message = "Code is required")
    @field:Size(max = 64)
    val code: String,
    @field:NotBlank(message = "Name is required")
    val name: String,
    val description: String? = null,
    val sortOrder: Int? = null,
    @field:DecimalMin("0.00")
    @field:DecimalMax("100.00")
    val probabilityPct: BigDecimal? = null,
    @param:JsonProperty("isWon")
    @get:JsonProperty("isWon")
    val isWon: Boolean = false,
    @param:JsonProperty("isLost")
    @get:JsonProperty("isLost")
    val isLost: Boolean = false,
)

data class UpdatePipelineStageRequest(
    val name: String? = null,
    val description: String? = null,
    val sortOrder: Int? = null,
    @field:DecimalMin("0.00")
    @field:DecimalMax("100.00")
    val probabilityPct: BigDecimal? = null,
    @param:JsonProperty("isWon")
    @get:JsonProperty("isWon")
    val isWon: Boolean? = null,
    @param:JsonProperty("isLost")
    @get:JsonProperty("isLost")
    val isLost: Boolean? = null,
    @param:JsonProperty("isActive")
    @get:JsonProperty("isActive")
    val isActive: Boolean? = null,
)

data class PipelineStageResponse(
    val id: UUID,
    val pipelineId: UUID,
    val code: String,
    val name: String,
    val description: String?,
    val sortOrder: Int,
    val probabilityPct: BigDecimal,
    @param:JsonProperty("isWon")
    @get:JsonProperty("isWon")
    val isWon: Boolean,
    @param:JsonProperty("isLost")
    @get:JsonProperty("isLost")
    val isLost: Boolean,
    @param:JsonProperty("isActive")
    @get:JsonProperty("isActive")
    val isActive: Boolean,
) {
    companion object {
        fun from(s: PipelineStage) =
            PipelineStageResponse(
                id = s.id,
                pipelineId = s.pipeline.id,
                code = s.code,
                name = s.name,
                description = s.description,
                sortOrder = s.sortOrder,
                probabilityPct = s.probabilityPct,
                isWon = s.isWon,
                isLost = s.isLost,
                isActive = s.isActive,
            )
    }
}
