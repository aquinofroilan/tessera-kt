package com.aquinofroilan.tessera.domain.crm.controller

import com.aquinofroilan.tessera.domain.crm.dto.LeadSourceRequest
import com.aquinofroilan.tessera.domain.crm.dto.LeadSourceResponse
import com.aquinofroilan.tessera.domain.crm.service.LeadSourceService
import com.aquinofroilan.tessera.security.CurrentOrganizationId
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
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
@RequestMapping("/api/v1/crm/lead-sources")
class LeadSourceController(
    private val service: LeadSourceService,
) {
    @GetMapping
    @PreAuthorize("hasAuthority('crm:read')")
    fun list(
        @CurrentOrganizationId organizationId: UUID,
        @RequestParam(defaultValue = "true") activeOnly: Boolean,
    ): List<LeadSourceResponse> = service.list(organizationId, activeOnly).map(LeadSourceResponse::from)

    @PostMapping
    @PreAuthorize("hasAuthority('crm:write')")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @CurrentOrganizationId organizationId: UUID,
        @Valid @RequestBody request: LeadSourceRequest,
    ): LeadSourceResponse = LeadSourceResponse.from(service.create(organizationId, request.name))

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('crm:write')")
    fun rename(
        @CurrentOrganizationId organizationId: UUID,
        @PathVariable id: UUID,
        @Valid @RequestBody request: LeadSourceRequest,
    ): LeadSourceResponse = LeadSourceResponse.from(service.rename(organizationId, id, request.name))

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('crm:write')")
    fun deactivate(
        @CurrentOrganizationId organizationId: UUID,
        @PathVariable id: UUID,
    ): LeadSourceResponse = LeadSourceResponse.from(service.deactivate(organizationId, id))
}
