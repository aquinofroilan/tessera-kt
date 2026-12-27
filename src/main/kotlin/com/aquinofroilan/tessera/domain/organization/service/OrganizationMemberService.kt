package com.aquinofroilan.tessera.domain.organization.service

import com.aquinofroilan.tessera.domain.auth.model.RoleAssignment
import com.aquinofroilan.tessera.domain.auth.model.User
import com.aquinofroilan.tessera.domain.auth.model.orgRoleAssignments
import com.aquinofroilan.tessera.domain.auth.model.orgRoleNames
import com.aquinofroilan.tessera.domain.auth.repository.UserRepository
import com.aquinofroilan.tessera.domain.auth.service.OrganizationRoleAssignmentPolicy
import com.aquinofroilan.tessera.domain.organization.dto.AssignableOrganizationRoleResponse
import com.aquinofroilan.tessera.domain.organization.dto.OrganizationMemberResponse
import com.aquinofroilan.tessera.domain.organization.dto.OrganizationMembershipStatus
import com.aquinofroilan.tessera.domain.organization.model.AuditAction
import com.aquinofroilan.tessera.domain.organization.model.AuditCategory
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class OrganizationMemberService(
    private val userRepository: UserRepository,
    private val roleAssignmentPolicy: OrganizationRoleAssignmentPolicy,
    private val auditService: OrganizationAuditService,
) {
    @Transactional(readOnly = true)
    fun listMembers(organizationId: UUID): List<OrganizationMemberResponse> =
        userRepository
            .findMembersByOrganizationId(organizationId)
            .map { OrganizationMemberResponse.from(it, organizationId) }
            .sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { "${it.lastName} ${it.firstName} ${it.email}" },
            )

    @Transactional(readOnly = true)
    fun listAssignableRoles(
        actorId: UUID,
        organizationId: UUID,
    ): List<AssignableOrganizationRoleResponse> {
        val actor = findUser(actorId)
        return roleAssignmentPolicy
            .listAssignableRoles(actor, organizationId)
            .map { AssignableOrganizationRoleResponse.from(it) }
    }

    @Transactional
    fun updateMemberRole(
        actorId: UUID,
        organizationId: UUID,
        memberId: UUID,
        requestedRoleName: String,
    ): OrganizationMemberResponse {
        val actor = findUser(actorId)
        val member = findMember(memberId, organizationId)
        val organizationAssignments = member.orgRoleAssignments(organizationId)
        val assignableRole =
            roleAssignmentPolicy.requireAssignableRole(actor, organizationId, requestedRoleName)
        val newRoleName = assignableRole.name
        val previousRoles = organizationAssignments.map { it.role }.distinct().sorted()
        val membershipActive = organizationAssignments.any { it.isActive }

        if (previousRoles == listOf(newRoleName)) {
            return OrganizationMemberResponse.from(member, organizationId)
        }

        if (
            organizationAssignments.any { it.role == "OWNER" && it.isActive } &&
            newRoleName != "OWNER"
        ) {
            ensureAnotherActiveOwner(organizationId, memberId)
        }

        member.roleAssignments =
            member.roleAssignments.filterNot { it.organizationId == organizationId } +
            RoleAssignment(
                role = assignableRole.name,
                organizationId = organizationId,
                isActive = membershipActive,
            )
        val saved = userRepository.save(member)
        val response = OrganizationMemberResponse.from(saved, organizationId)
        auditService.logEvent(
            organizationId = organizationId,
            action = AuditAction.MEMBER_ROLE_CHANGED.name,
            category = AuditCategory.MEMBERSHIP,
            entityType = "ORGANIZATION_MEMBER",
            entityId = memberId.toString(),
            oldValue = previousRoles,
            newValue = response.roles,
            actorId = actorId,
        )
        return response
    }

    @Transactional
    fun updateMembershipStatus(
        actorId: UUID,
        organizationId: UUID,
        memberId: UUID,
        active: Boolean,
    ): OrganizationMemberResponse {
        val member = findMember(memberId, organizationId)
        val assignments = member.orgRoleAssignments(organizationId)
        val currentStatus = assignments.any { it.isActive }

        if (currentStatus == active) return OrganizationMemberResponse.from(member, organizationId)
        if (!active && actorId == memberId) {
            throw BusinessRuleException("You cannot deactivate your own organization membership")
        }
        if (!active && assignments.any { it.role == "OWNER" }) {
            ensureAnotherActiveOwner(organizationId, memberId)
        }

        member.roleAssignments =
            member.roleAssignments.map { assignment ->
                if (assignment.organizationId == organizationId) {
                    assignment.isActive = active
                }
                assignment
            }
        val saved = userRepository.save(member)
        val response = OrganizationMemberResponse.from(saved, organizationId)
        auditService.logEvent(
            organizationId = organizationId,
            action = AuditAction.MEMBER_STATUS_CHANGED.name,
            category = AuditCategory.MEMBERSHIP,
            entityType = "ORGANIZATION_MEMBER",
            entityId = memberId.toString(),
            oldValue = mapOf("status" to if (currentStatus) OrganizationMembershipStatus.ACTIVE else OrganizationMembershipStatus.INACTIVE),
            newValue = mapOf("status" to response.status),
            actorId = actorId,
        )
        return response
    }

    private fun findUser(userId: UUID): User =
        userRepository.findById(userId).orElseThrow {
            ResourceNotFoundException("Organization member not found")
        }

    private fun findMember(
        memberId: UUID,
        organizationId: UUID,
    ): User =
        findUser(memberId).also { member ->
            if (member.orgRoleAssignments(organizationId).isEmpty()) {
                throw ResourceNotFoundException("Organization member not found")
            }
        }

    private fun ensureAnotherActiveOwner(
        organizationId: UUID,
        excludedMemberId: UUID,
    ) {
        val anotherOwnerExists =
            userRepository.findMembersByOrganizationId(organizationId).any { member ->
                member.uuid != excludedMemberId &&
                    member.orgRoleAssignments(organizationId).any { it.role == "OWNER" && it.isActive }
            }
        if (!anotherOwnerExists) {
            throw BusinessRuleException("The organization must retain at least one active owner")
        }
    }
}
