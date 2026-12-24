package com.aquinofroilan.tessera.domain.procurement.service

import com.aquinofroilan.tessera.domain.inventory.repository.ProductRepository
import com.aquinofroilan.tessera.domain.procurement.dto.PurchaseOrderResponse
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrder
import org.springframework.stereotype.Component

@Component
class PurchaseOrderResponseMapper(
    private val products: ProductRepository,
) {
    fun from(order: PurchaseOrder) = from(listOf(order)).single()

    fun from(orders: List<PurchaseOrder>): List<PurchaseOrderResponse> {
        if (orders.isEmpty()) return emptyList()
        val ids = orders.flatMap { it.lines }.mapTo(mutableSetOf()) { it.productId }
        val tracked = if (ids.isEmpty()) emptyMap() else products.findTracking(orders.first().organizationId, ids).associateBy { it.id }
        return orders.map { PurchaseOrderResponse.from(it, tracked) }
    }
}
