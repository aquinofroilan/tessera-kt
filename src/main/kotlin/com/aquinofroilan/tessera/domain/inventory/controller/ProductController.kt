package com.aquinofroilan.tessera.domain.inventory.controller

import com.aquinofroilan.tessera.annotation.LogLevel
import com.aquinofroilan.tessera.annotation.Loggable
import com.aquinofroilan.tessera.domain.inventory.dto.CreateProductRequest
import com.aquinofroilan.tessera.domain.inventory.dto.ProductResponse
import com.aquinofroilan.tessera.domain.inventory.dto.UpdateProductRequest
import com.aquinofroilan.tessera.domain.inventory.model.Product
import com.aquinofroilan.tessera.domain.inventory.service.ProductService
import com.aquinofroilan.tessera.security.AuthenticationContext
import com.aquinofroilan.tessera.security.CurrentOrganizationId
import com.aquinofroilan.tessera.util.PaginationResponse
import com.aquinofroilan.tessera.util.optionalPageable
import jakarta.validation.Valid
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/inventory/products")
@Loggable(logParameters = false, logReturnValue = false, level = LogLevel.INFO)
class ProductController(
    private val productService: ProductService,
    private val authContext: AuthenticationContext,
) {
    @PostMapping
    @PreAuthorize("hasAuthority('inventory:write')")
    fun createProduct(
        @CurrentOrganizationId orgId: UUID,
        @Valid @RequestBody request: CreateProductRequest,
    ): ResponseEntity<Any> {
        val product = productService.createProduct(request, orgId)
        return ResponseEntity.status(HttpStatus.CREATED).body(product.toResponse())
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory:read')")
    fun listProducts(
        @CurrentOrganizationId orgId: UUID,
        @RequestParam(required = false) categoryId: java.util.UUID?,
        @RequestParam(required = false, defaultValue = "true") isActive: Boolean,
        @RequestParam(required = false) search: String?,
        @RequestParam(required = false) page: Int? = null,
        @RequestParam(required = false) size: Int? = null,
    ): ResponseEntity<Any> {
        val pageable = optionalPageable(page, size, Sort.by("sku").ascending().and(Sort.by("id").ascending()))
        return if (pageable.isUnpaged) {
            val products = productService.listProducts(orgId, categoryId, isActive, search)
            ResponseEntity.ok(products.map { it.toResponse() })
        } else {
            val products = productService.listProducts(orgId, categoryId, isActive, search, pageable)
            ResponseEntity.ok(PaginationResponse.from(products.map { it.toResponse() }))
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:read')")
    fun getProduct(
        @CurrentOrganizationId orgId: UUID,
        @PathVariable id: java.util.UUID,
    ): ResponseEntity<Any> {
        val product = productService.getProduct(id, orgId)
        return ResponseEntity.ok(product.toResponse())
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:write')")
    fun updateProduct(
        @CurrentOrganizationId orgId: UUID,
        @PathVariable id: java.util.UUID,
        @Valid @RequestBody request: UpdateProductRequest,
    ): ResponseEntity<Any> {
        val product = productService.updateProduct(id, request, orgId)
        return ResponseEntity.ok(product.toResponse())
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:write')")
    fun deleteProduct(
        @CurrentOrganizationId orgId: UUID,
        @PathVariable id: java.util.UUID,
    ): ResponseEntity<Any> {
        val product = productService.deleteProduct(id, orgId)
        return ResponseEntity.ok(product.toResponse())
    }

    private fun Product.toResponse() =
        ProductResponse(
            id = id,
            sku = sku,
            name = name,
            description = description,
            categoryId = categoryId,
            imageUrl = imageUrl,
            listPrice = listPrice,
            priceCurrency = priceCurrency,
            defaultPurchaseAccountId = defaultPurchaseAccountId,
            taxGroupId = taxGroupId,
            organizationId = organizationId,
            isLotTracked = isLotTracked,
            isSerialized = isSerialized,
            hasExpiry = hasExpiry,
            isActive = isActive,
            unitWeightKg = unitWeightKg,
            unitVolumeCbm = unitVolumeCbm,
            createdAt = createdAt?.toString(),
            updatedAt = updatedAt?.toString(),
        )
}
