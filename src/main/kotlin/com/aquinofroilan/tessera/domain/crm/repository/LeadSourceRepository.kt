package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.LeadSource
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import java.util.UUID

interface LeadSourceRepository : JpaRepository<LeadSource, UUID> {
    fun findByOrganizationUuidOrderByName(organizationId: UUID): List<LeadSource>

    fun findByOrganizationUuidAndIsActiveTrueOrderByName(organizationId: UUID): List<LeadSource>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByIdAndOrganizationUuid(
        id: UUID,
        organizationId: UUID,
    ): LeadSource?
}
