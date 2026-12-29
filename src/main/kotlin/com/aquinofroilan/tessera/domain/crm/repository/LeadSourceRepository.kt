package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.LeadSource
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import java.util.UUID

interface LeadSourceRepository : JpaRepository<LeadSource, UUID> {
    fun findByOrganizationIdOrderByName(organizationId: UUID): List<LeadSource>

    fun findByOrganizationIdAndIsActiveTrueOrderByName(organizationId: UUID): List<LeadSource>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByIdAndOrganizationId(
        id: UUID,
        organizationId: UUID,
    ): LeadSource?
}
