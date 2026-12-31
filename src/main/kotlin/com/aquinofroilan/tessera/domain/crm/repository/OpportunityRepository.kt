package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.Opportunity
import com.aquinofroilan.tessera.domain.crm.model.OpportunityStatus
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface OpportunityRepository : JpaRepository<Opportunity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByIdAndOrganizationId(
        id: UUID,
        organizationId: UUID,
    ): Opportunity?

    fun findByOrganizationId(organizationId: UUID): List<Opportunity>

    fun findByOrganizationIdAndStatus(
        organizationId: UUID,
        status: OpportunityStatus,
    ): List<Opportunity>

    fun findByOrganizationIdAndCustomerId(
        organizationId: UUID,
        customerId: UUID,
    ): List<Opportunity>

    fun findByOrganizationIdAndStageId(
        organizationId: UUID,
        stageId: UUID,
    ): List<Opportunity>

    fun findByOrganizationIdAndOwnerUserId(
        organizationId: UUID,
        ownerUserId: UUID,
    ): List<Opportunity>
}
