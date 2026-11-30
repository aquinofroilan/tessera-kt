package com.aquinofroilan.tessera.domain.inventory.repository

import com.aquinofroilan.tessera.domain.inventory.model.StockMovement
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface StockMovementRepository :
    JpaRepository<StockMovement, java.util.UUID>,
    StockMovementQueries {
    fun findByOrganizationIdAndReference(
        organizationId: java.util.UUID,
        reference: String,
    ): List<StockMovement>

    fun findByOrganizationIdAndLotNumberOrderByOccurredAtAsc(
        organizationId: java.util.UUID,
        lotNumber: String,
    ): List<StockMovement>

    fun existsByOrganizationIdAndProductId(
        organizationId: java.util.UUID,
        productId: java.util.UUID,
    ): Boolean

    @Query(
        """
        SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END
        FROM StockMovement m
        WHERE m.organizationId = :organizationId
          AND (m.warehouseId = :warehouseId OR m.transferToWarehouseId = :warehouseId)
        """,
    )
    fun existsForWarehouse(
        @Param("organizationId") organizationId: java.util.UUID,
        @Param("warehouseId") warehouseId: java.util.UUID,
    ): Boolean
}
