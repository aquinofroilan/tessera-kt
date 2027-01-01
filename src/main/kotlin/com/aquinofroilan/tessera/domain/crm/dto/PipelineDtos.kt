package com.aquinofroilan.tessera.domain.crm.dto

import com.aquinofroilan.tessera.domain.crm.model.Pipeline
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID

data class CreatePipelineRequest(
    @field:NotBlank
    @field:Size(max = 120)
    val name: String,
)

data class UpdatePipelineRequest(
    @field:Size(max = 120)
    val name: String? = null,
    @param:JsonProperty("isActive")
    @get:JsonProperty("isActive")
    val isActive: Boolean? = null,
)

data class PipelineResponse(
    val id: UUID,
    val name: String,
    @get:JsonProperty("isDefault")
    val isDefault: Boolean,
    @get:JsonProperty("isActive")
    val isActive: Boolean,
) {
    companion object {
        fun from(pipeline: Pipeline): PipelineResponse = PipelineResponse(pipeline.id, pipeline.name, pipeline.isDefault, pipeline.isActive)
    }
}
