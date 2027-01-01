package com.aquinofroilan.tessera.domain.crm.controller

import com.aquinofroilan.tessera.domain.crm.dto.CreatePipelineRequest
import com.aquinofroilan.tessera.domain.crm.dto.PipelineResponse
import com.aquinofroilan.tessera.domain.crm.dto.UpdatePipelineRequest
import com.aquinofroilan.tessera.domain.crm.service.PipelineService
import com.aquinofroilan.tessera.security.CurrentOrganizationId
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/crm/pipelines")
class PipelineController(
    private val pipelines: PipelineService,
) {
    @GetMapping
    @PreAuthorize("hasAuthority('crm:read')")
    fun list(
        @CurrentOrganizationId orgId: UUID,
        @RequestParam(defaultValue = "true") activeOnly: Boolean,
    ): List<PipelineResponse> = pipelines.list(orgId, activeOnly).map { PipelineResponse.from(it) }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('crm:read')")
    fun get(
        @CurrentOrganizationId orgId: UUID,
        @PathVariable id: UUID,
    ): PipelineResponse = PipelineResponse.from(pipelines.get(id, orgId))

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('crm:write')")
    fun create(
        @CurrentOrganizationId orgId: UUID,
        @Valid @RequestBody request: CreatePipelineRequest,
    ): PipelineResponse = PipelineResponse.from(pipelines.create(orgId, request.name))

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('crm:write')")
    fun update(
        @CurrentOrganizationId orgId: UUID,
        @PathVariable id: UUID,
        @Valid @RequestBody request: UpdatePipelineRequest,
    ): PipelineResponse = PipelineResponse.from(pipelines.update(id, orgId, request.name, request.isActive))
}
