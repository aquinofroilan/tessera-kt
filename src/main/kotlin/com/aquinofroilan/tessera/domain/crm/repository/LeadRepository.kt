package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.Lead
import com.aquinofroilan.tessera.domain.crm.model.LeadStatus
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface LeadRepository : JpaRepository<Lead, UUID> {
    @EntityGraph(attributePaths = ["source"])
    fun findByOrganizationId(organizationId: UUID): List<Lead>

    @EntityGraph(attributePaths = ["source"])
    fun findByOrganizationIdAndStatus(
        organizationId: UUID,
        status: LeadStatus,
    ): List<Lead>

    @EntityGraph(attributePaths = ["source"])
    fun findByOrganizationIdAndOwnerUserId(
        organizationId: UUID,
        ownerUserId: UUID,
    ): List<Lead>
}
