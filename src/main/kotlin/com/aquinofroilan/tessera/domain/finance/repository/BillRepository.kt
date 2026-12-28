package com.aquinofroilan.tessera.domain.finance.repository

import com.aquinofroilan.tessera.domain.finance.model.Bill
import com.aquinofroilan.tessera.domain.finance.model.BillStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.time.LocalDateTime

@Repository
interface BillRepository : JpaRepository<Bill, java.util.UUID> {
    @Query(
        value = "SELECT id FROM bills WHERE id = :billId AND organization_id = :organizationId FOR UPDATE",
        nativeQuery = true,
    )
    fun lockBill(
        billId: java.util.UUID,
        organizationId: java.util.UUID,
    ): java.util.UUID?

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        value = """
            UPDATE bills
            SET supplier_invoice_number = :supplierInvoiceNumber, updated_at = :updatedAt
            WHERE id = :billId AND organization_id = :organizationId AND status = 'DRAFT'
        """,
        nativeQuery = true,
    )
    fun updateDraftSupplierInvoiceNumber(
        billId: java.util.UUID,
        organizationId: java.util.UUID,
        supplierInvoiceNumber: String?,
        updatedAt: LocalDateTime,
    ): Int

    fun findByOrganizationId(organizationId: java.util.UUID): List<Bill>

    fun findByOrganizationIdAndStatus(
        organizationId: java.util.UUID,
        status: BillStatus,
    ): List<Bill>

    fun findByOrganizationIdAndVendorId(
        organizationId: java.util.UUID,
        vendorId: java.util.UUID,
    ): List<Bill>

    fun findByOrganizationIdAndStatusAndVendorId(
        organizationId: java.util.UUID,
        status: BillStatus,
        vendorId: java.util.UUID,
    ): List<Bill>

    fun findByOrganizationIdAndStatusIn(
        organizationId: java.util.UUID,
        statuses: List<BillStatus>,
    ): List<Bill>

    fun findByOrganizationIdAndDateBetween(
        organizationId: java.util.UUID,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<Bill>

    fun countByOrganizationId(organizationId: java.util.UUID): Long
}
