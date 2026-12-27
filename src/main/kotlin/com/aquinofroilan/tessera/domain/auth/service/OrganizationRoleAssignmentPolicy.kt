package com.aquinofroilan.tessera.domain.auth.service

import com.aquinofroilan.tessera.domain.auth.model.Role
import com.aquinofroilan.tessera.domain.auth.model.RoleLevel
import com.aquinofroilan.tessera.domain.auth.model.User
import com.aquinofroilan.tessera.domain.auth.repository.RoleRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import org.springframework.stereotype.Component
import java.util.Locale
import java.util.UUID

@Component
class OrganizationRoleAssignmentPolicy(
    private val roleRepository: RoleRepository,
) {
    fun listAssignableRoles(
        actor: User,
        organizationId: UUID,
    ): List<Role> {
        val actorRoleNames =
            actor.roleAssignments
                .filter { it.isActive && (it.organizationId == organizationId || it.organizationId == null) }
                .map { it.role }
                .toSet()
        val allRoles = roleRepository.findAll()
        val actorPermissions =
            allRoles
                .filter { it.name in actorRoleNames }
                .flatMap(Role::permissions)
                .toSet()

        return allRoles
            .filter { it.level == RoleLevel.ORGANIZATION }
            .filter { role -> role.permissions.all(actorPermissions::contains) }
            .sortedBy(Role::name)
    }

    fun requireAssignableRole(
        actor: User,
        organizationId: UUID,
        requestedRoleName: String,
    ): Role {
        val normalizedName = requestedRoleName.trim().uppercase(Locale.ROOT)
        return listAssignableRoles(actor, organizationId).firstOrNull { it.name == normalizedName }
            ?: throw BusinessRuleException("Role '$normalizedName' is not assignable by this user")
    }
}
