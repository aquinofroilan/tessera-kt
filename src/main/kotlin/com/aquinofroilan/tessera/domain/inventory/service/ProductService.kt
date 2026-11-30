package com.aquinofroilan.tessera.domain.inventory.service

import com.aquinofroilan.tessera.domain.finance.service.CurrencyService
import com.aquinofroilan.tessera.domain.finance.service.TaxGroupService
import com.aquinofroilan.tessera.domain.inventory.dto.CreateProductRequest
import com.aquinofroilan.tessera.domain.inventory.dto.UpdateProductRequest
import com.aquinofroilan.tessera.domain.inventory.model.Product
import com.aquinofroilan.tessera.domain.inventory.repository.ProductCategoryRepository
import com.aquinofroilan.tessera.domain.inventory.repository.ProductRepository
import com.aquinofroilan.tessera.domain.inventory.repository.StockMovementRepository
import com.aquinofroilan.tessera.domain.inventory.repository.StockOnHandRepository
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.dao.DuplicateKeyException
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ProductService(
    private val productRepository: ProductRepository,
    private val categoryRepository: ProductCategoryRepository,
    private val organizationRepository: OrganizationRepository,
    private val currencyService: CurrencyService,
    private val taxGroupService: TaxGroupService,
    private val stockOnHandRepository: StockOnHandRepository,
    private val stockMovementRepository: StockMovementRepository,
) {
    @Transactional
    fun createProduct(
        request: CreateProductRequest,
        organizationId: java.util.UUID,
    ): Product {
        val sku = requireNonBlankTrimmed(request.sku, "SKU")
        val name = requireNonBlankTrimmed(request.name, "Product name")
        val priceCurrency = (request.priceCurrency ?: getBaseCurrency(organizationId)).uppercase()
        currencyService.getCurrency(priceCurrency)

        if (request.taxGroupId != null) {
            validateTaxGroup(request.taxGroupId, organizationId)
        }

        val product =
            Product(
                sku = sku,
                name = name,
                description = request.description,
                categoryId = request.categoryId?.also { validateCategory(it, organizationId) },
                imageUrl = request.imageUrl,
                listPrice = request.listPrice,
                priceCurrency = priceCurrency,
                taxGroupId = request.taxGroupId,
                organizationId = organizationId,
                isLotTracked = request.isLotTracked ?: false,
                isSerialized = request.isSerialized ?: false,
                hasExpiry = request.hasExpiry ?: false,
                unitWeightKg = request.unitWeightKg,
                unitVolumeCbm = request.unitVolumeCbm,
            )

        return try {
            productRepository.save(product)
        } catch (e: DuplicateKeyException) {
            throw BusinessRuleException(
                "Product with SKU '$sku' already exists in this organization",
                e,
            )
        }
    }

    fun getProduct(
        productId: java.util.UUID,
        organizationId: java.util.UUID,
    ): Product {
        val product =
            productRepository.findById(productId).orElseThrow {
                ResourceNotFoundException("Product not found")
            }
        if (product.organizationId != organizationId) {
            throw ResourceNotFoundException("Product not found")
        }
        return product
    }

    fun listProducts(
        organizationId: java.util.UUID,
        categoryId: UUID? = null,
        isActive: Boolean = true,
        search: String? = null,
    ): List<Product> = productRepository.search(organizationId, isActive, categoryId, search)

    fun listProducts(
        organizationId: UUID,
        categoryId: UUID?,
        isActive: Boolean,
        search: String?,
        pageable: Pageable,
    ): Page<Product> = productRepository.search(organizationId, isActive, categoryId, search, pageable)

    @Transactional
    fun updateProduct(
        productId: java.util.UUID,
        request: UpdateProductRequest,
        organizationId: java.util.UUID,
    ): Product {
        val existing = getProduct(productId, organizationId)
        if (!existing.isActive) {
            throw BusinessRuleException("Cannot update inactive product")
        }

        val newCurrency =
            request.priceCurrency?.uppercase()?.also { currencyService.getCurrency(it) }
                ?: existing.priceCurrency

        if (request.taxGroupId != null && request.taxGroupId != existing.taxGroupId) {
            validateTaxGroup(request.taxGroupId, organizationId)
        }
        if (request.categoryIdProvided) {
            request.categoryId?.let { validateCategory(it, organizationId) }
        }

        val newName =
            request.name?.let { requireNonBlankTrimmed(it, "Product name") } ?: existing.name

        existing.apply {
            name = newName
            description = request.description ?: existing.description
            if (request.categoryIdProvided) {
                categoryId = request.categoryId
            }
            imageUrl = request.imageUrl ?: existing.imageUrl
            listPrice = request.listPrice ?: existing.listPrice
            priceCurrency = newCurrency
            taxGroupId = request.taxGroupId ?: existing.taxGroupId
            if (request.isLotTracked != null) {
                isLotTracked = request.isLotTracked
            }
            if (request.isSerialized != null) {
                isSerialized = request.isSerialized
            }
            if (request.hasExpiry != null) {
                hasExpiry = request.hasExpiry
            }
            if (request.unitWeightKg != null) {
                unitWeightKg = request.unitWeightKg
            }
            if (request.unitVolumeCbm != null) {
                unitVolumeCbm = request.unitVolumeCbm
            }
        }

        return productRepository.save(existing)
    }

    private fun requireNonBlankTrimmed(
        value: String,
        fieldLabel: String,
    ): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            throw BusinessRuleException("$fieldLabel must not be blank")
        }
        return trimmed
    }

    @Transactional
    fun deleteProduct(
        productId: java.util.UUID,
        organizationId: java.util.UUID,
    ): Product {
        val product = getProduct(productId, organizationId)
        if (!product.isActive) {
            throw BusinessRuleException("Product is already inactive")
        }
        if (stockOnHandRepository.existsByOrganizationIdAndProductId(organizationId, productId) ||
            stockMovementRepository.existsByOrganizationIdAndProductId(organizationId, productId)
        ) {
            throw BusinessRuleException("Cannot deactivate a product with stock or movement history")
        }
        product.isActive = false
        return productRepository.save(product)
    }

    private fun validateTaxGroup(
        taxGroupId: java.util.UUID,
        organizationId: java.util.UUID,
    ) {
        val group = taxGroupService.getTaxGroup(taxGroupId, organizationId)
        if (!group.isActive) {
            throw BusinessRuleException("Tax group '${group.code}' is inactive")
        }
    }

    private fun validateCategory(
        categoryId: UUID,
        organizationId: UUID,
    ) {
        val category =
            categoryRepository.findById(categoryId).orElseThrow {
                ResourceNotFoundException("Product category not found")
            }
        if (category.organizationId != organizationId) throw ResourceNotFoundException("Product category not found")
        if (!category.isActive) throw BusinessRuleException("Product category '${category.name}' is inactive")
    }

    private fun getBaseCurrency(organizationId: java.util.UUID): String =
        organizationRepository
            .findById(organizationId)
            .orElseThrow {
                ResourceNotFoundException("Organization not found")
            }.baseCurrency
}
