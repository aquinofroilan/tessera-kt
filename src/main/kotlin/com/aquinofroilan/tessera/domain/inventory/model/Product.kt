package com.aquinofroilan.tessera.domain.inventory.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(name = "products")
@EntityListeners(AuditingEntityListener::class)
class Product(
    @Id
    @Column(columnDefinition = "uuid")
    var id: java.util.UUID = java.util.UUID.ofEpochMillis(System.currentTimeMillis()),
    var sku: String,
    var name: String,
    var description: String? = null,
    @Column(name = "category_id", columnDefinition = "uuid")
    var categoryId: UUID? = null,
    @Column(name = "image_url")
    var imageUrl: String? = null,
    @Column(name = "list_price")
    var listPrice: BigDecimal,
    @Column(name = "price_currency", columnDefinition = "char(3)")
    var priceCurrency: String,
    @Column(name = "default_purchase_account_id", columnDefinition = "uuid")
    var defaultPurchaseAccountId: UUID? = null,
    @Column(name = "tax_group_id", columnDefinition = "uuid")
    var taxGroupId: UUID? = null,
    @Column(name = "uom_id", columnDefinition = "uuid")
    var uomId: UUID? = null,
    @Column(name = "organization_id", columnDefinition = "uuid")
    var organizationId: java.util.UUID,
    @Column(name = "is_lot_tracked")
    var isLotTracked: Boolean = false,
    @Column(name = "is_serialized")
    var isSerialized: Boolean = false,
    @Column(name = "has_expiry")
    var hasExpiry: Boolean = false,
    @Column(name = "is_active")
    var isActive: Boolean = true,
    @CreatedDate
    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null,
    @LastModifiedDate
    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null,
    @Column(name = "unit_weight_kg", precision = 18, scale = 6)
    var unitWeightKg: BigDecimal? = null,
    @Column(name = "unit_volume_cbm", precision = 18, scale = 6)
    var unitVolumeCbm: BigDecimal? = null,
)
