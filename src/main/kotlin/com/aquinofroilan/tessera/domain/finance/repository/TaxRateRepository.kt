package com.aquinofroilan.tessera.domain.finance.repository

import com.aquinofroilan.tessera.domain.finance.model.TaxRate
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.stereotype.Repository

@Repository
interface TaxRateRepository : JpaRepository<TaxRate, java.util.UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByOrganizationIdAndIdInOrderById(
        organizationId: java.util.UUID,
        ids: Collection<java.util.UUID>,
    ): List<TaxRate>

    fun findByOrganizationId(organizationId: java.util.UUID): List<TaxRate>

    fun findByOrganizationId(
        organizationId: java.util.UUID,
        pageable: Pageable,
    ): Page<TaxRate>

    fun findByOrganizationIdAndIsActive(
        organizationId: java.util.UUID,
        isActive: Boolean,
    ): List<TaxRate>

    fun findByOrganizationIdAndIsActive(
        organizationId: java.util.UUID,
        isActive: Boolean,
        pageable: Pageable,
    ): Page<TaxRate>
}
