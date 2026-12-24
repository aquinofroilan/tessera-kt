package com.aquinofroilan.tessera.domain.inventory.repository

import com.aquinofroilan.tessera.domain.inventory.model.Product
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface ProductRepository :
    JpaRepository<Product, java.util.UUID>,
    ProductQueries {
    @Query(
        """
        select new com.aquinofroilan.tessera.domain.inventory.repository.ProductTracking(
            p.id, p.isLotTracked, p.isSerialized, p.hasExpiry
        ) from Product p where p.organizationId = :organizationId and p.id in :ids
        """,
    )
    fun findTracking(
        organizationId: UUID,
        ids: Set<UUID>,
    ): List<ProductTracking>
}

data class ProductTracking(
    val id: UUID,
    val isLotTracked: Boolean,
    val isSerialized: Boolean,
    val hasExpiry: Boolean,
)
