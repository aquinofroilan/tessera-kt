package com.aquinofroilan.tessera.domain.organization.dto

import com.aquinofroilan.tessera.domain.auth.model.Role
import com.aquinofroilan.tessera.domain.auth.model.User
import com.aquinofroilan.tessera.domain.auth.model.orgRoleAssignments
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import java.time.LocalDateTime
import java.util.UUID

enum class OrganizationMembershipStatus {
    ACTIVE,
    INACTIVE,
}

data class OrganizationMemberResponse(
    val id: UUID,
    val username: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val roles: List<String>,
    val status: OrganizationMembershipStatus,
    val createdAt: LocalDateTime?,
) {
    companion object {
        fun from(
            user: User,
            organizationId: UUID,
        ): OrganizationMemberResponse {
            val assignments = user.orgRoleAssignments(organizationId)
            return OrganizationMemberResponse(
                id = user.uuid,
                username = user.username,
                email = user.email,
                firstName = user.firstName,
                lastName = user.lastName,
                roles = assignments.map { it.role }.distinct().sorted(),
                status =
                    if (assignments.any { it.isActive }) {
                        OrganizationMembershipStatus.ACTIVE
                    } else {
                        OrganizationMembershipStatus.INACTIVE
                    },
                createdAt = user.createdAt,
            )
        }
    }
}

data class AssignableOrganizationRoleResponse(
    val name: String,
    val description: String,
    val permissions: List<String>,
) {
    companion object {
        fun from(role: Role) =
            AssignableOrganizationRoleResponse(
                name = role.name,
                description = role.description,
                permissions = role.permissions.sorted(),
            )
    }
}

data class UpdateOrganizationMemberRoleRequest(
    @field:NotBlank(message = "Role is required")
    val role: String,
)

data class UpdateOrganizationMembershipStatusRequest(
    @field:NotNull(message = "Membership status is required")
    val active: Boolean?,
)
