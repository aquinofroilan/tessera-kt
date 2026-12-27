package com.aquinofroilan.tessera.domain.organization.controller

import com.aquinofroilan.tessera.annotation.LogLevel
import com.aquinofroilan.tessera.annotation.Loggable
import com.aquinofroilan.tessera.domain.organization.dto.AssignableOrganizationRoleResponse
import com.aquinofroilan.tessera.domain.organization.dto.OrganizationMemberResponse
import com.aquinofroilan.tessera.domain.organization.dto.UpdateOrganizationMemberRoleRequest
import com.aquinofroilan.tessera.domain.organization.dto.UpdateOrganizationMembershipStatusRequest
import com.aquinofroilan.tessera.domain.organization.service.OrganizationMemberService
import com.aquinofroilan.tessera.security.CurrentOrganizationId
import com.aquinofroilan.tessera.security.CurrentUserId
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/organization")
@Loggable(logParameters = false, logReturnValue = false, level = LogLevel.INFO)
class OrganizationMemberController(
    private val organizationMemberService: OrganizationMemberService,
) {
    @GetMapping("/members")
    @PreAuthorize("hasAuthority('user:read')")
    fun listMembers(
        @CurrentOrganizationId organizationId: UUID,
    ): ResponseEntity<List<OrganizationMemberResponse>> =
        ResponseEntity.ok(
            organizationMemberService.listMembers(organizationId),
        )

    @GetMapping("/roles/assignable")
    @PreAuthorize("hasAuthority('user:read')")
    fun listAssignableRoles(
        @CurrentOrganizationId organizationId: UUID,
        @CurrentUserId actorId: UUID,
    ): ResponseEntity<List<AssignableOrganizationRoleResponse>> =
        ResponseEntity.ok(
            organizationMemberService.listAssignableRoles(actorId, organizationId),
        )

    @PutMapping("/members/{memberId}/role")
    @PreAuthorize("hasAuthority('user:write')")
    fun updateMemberRole(
        @CurrentOrganizationId organizationId: UUID,
        @CurrentUserId actorId: UUID,
        @PathVariable memberId: UUID,
        @Valid @RequestBody request: UpdateOrganizationMemberRoleRequest,
    ): ResponseEntity<OrganizationMemberResponse> =
        ResponseEntity.ok(
            organizationMemberService.updateMemberRole(
                actorId = actorId,
                organizationId = organizationId,
                memberId = memberId,
                requestedRoleName = request.role,
            ),
        )

    @PatchMapping("/members/{memberId}/status")
    @PreAuthorize("hasAuthority('user:write')")
    fun updateMembershipStatus(
        @CurrentOrganizationId organizationId: UUID,
        @CurrentUserId actorId: UUID,
        @PathVariable memberId: UUID,
        @Valid @RequestBody request: UpdateOrganizationMembershipStatusRequest,
    ): ResponseEntity<OrganizationMemberResponse> =
        ResponseEntity.ok(
            organizationMemberService.updateMembershipStatus(
                actorId = actorId,
                organizationId = organizationId,
                memberId = memberId,
                active = request.active!!,
            ),
        )
}
