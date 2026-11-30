package com.aquinofroilan.tessera.domain.inventory.dto

import com.aquinofroilan.tessera.domain.inventory.model.InventoryCountLine
import com.aquinofroilan.tessera.domain.inventory.model.InventoryCountSession
import com.aquinofroilan.tessera.domain.inventory.model.InventoryCountStatus
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.PositiveOrZero
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class CreateCountSessionRequest(
    @field:NotBlank(message = "Code is required")
    val code: String,
    @field:NotBlank(message = "Warehouse ID is required")
    val warehouseId: UUID,
    val scheduledFor: LocalDate? = null,
    val notes: String? = null,
)

data class RecordCountRequest(
    @field:NotNull(message = "Counted quantity is required")
    @field:PositiveOrZero(message = "Counted quantity cannot be negative")
    val countedQuantity: BigDecimal?,
    val countedSerialNumbers: List<String>? = null,
    val notes: String? = null,
)

data class CountLineResponse(
    val id: UUID,
    val lineNumber: Int,
    val productId: UUID,
    val locationId: UUID?,
    val lotNumber: String?,
    val productSku: String,
    val productName: String,
    val expectedQuantity: BigDecimal,
    val expectedSerialNumbers: List<String>,
    val countedQuantity: BigDecimal?,
    val countedSerialNumbers: List<String>?,
    val varianceQuantity: BigDecimal?,
    val adjustmentMovementId: UUID?,
    val adjustmentMovementIds: List<UUID>,
    val notes: String?,
) {
    companion object {
        fun from(l: InventoryCountLine) =
            CountLineResponse(
                id = l.id,
                lineNumber = l.lineNumber,
                productId = l.productId,
                locationId = l.locationId,
                lotNumber = l.lotNumber,
                productSku = l.productSku,
                productName = l.productName,
                expectedQuantity = l.expectedQuantity,
                expectedSerialNumbers = l.expectedSerialNumbers,
                countedQuantity = l.countedQuantity,
                countedSerialNumbers = l.countedSerialNumbers,
                varianceQuantity = l.varianceQuantity,
                adjustmentMovementId = l.adjustmentMovementId,
                adjustmentMovementIds = l.adjustmentMovementIds,
                notes = l.notes,
            )
    }
}

data class CountSessionResponse(
    val id: UUID,
    val code: String,
    val warehouseId: UUID,
    val status: InventoryCountStatus,
    val scheduledFor: LocalDate?,
    val startedAt: String?,
    val postedAt: String?,
    val notes: String?,
    val lines: List<CountLineResponse>,
) {
    companion object {
        fun from(s: InventoryCountSession) =
            CountSessionResponse(
                id = s.id,
                code = s.code,
                warehouseId = s.warehouseId,
                status = s.status,
                scheduledFor = s.scheduledFor,
                startedAt = s.startedAt?.toString(),
                postedAt = s.postedAt?.toString(),
                notes = s.notes,
                lines = s.lines.map { CountLineResponse.from(it) },
            )
    }
}
