package com.aquinofroilan.tessera.domain.inventory.service

import com.aquinofroilan.tessera.domain.finance.model.Account
import com.aquinofroilan.tessera.domain.finance.model.AccountType
import com.aquinofroilan.tessera.domain.finance.model.Currency
import com.aquinofroilan.tessera.domain.finance.model.TaxGroup
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.finance.service.CurrencyService
import com.aquinofroilan.tessera.domain.finance.service.TaxGroupService
import com.aquinofroilan.tessera.domain.inventory.dto.CreateProductRequest
import com.aquinofroilan.tessera.domain.inventory.dto.UpdateProductRequest
import com.aquinofroilan.tessera.domain.inventory.model.Product
import com.aquinofroilan.tessera.domain.inventory.repository.ProductCategoryRepository
import com.aquinofroilan.tessera.domain.inventory.repository.ProductRepository
import com.aquinofroilan.tessera.domain.inventory.repository.StockMovementRepository
import com.aquinofroilan.tessera.domain.inventory.repository.StockOnHandRepository
import com.aquinofroilan.tessera.domain.organization.model.Organizations
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.springframework.dao.DuplicateKeyException
import java.math.BigDecimal
import java.util.Optional

class ProductServiceTest {
    private lateinit var productService: ProductService
    private lateinit var productRepository: ProductRepository
    private lateinit var categoryRepository: ProductCategoryRepository
    private lateinit var organizationRepository: OrganizationRepository
    private lateinit var currencyService: CurrencyService
    private lateinit var taxGroupService: TaxGroupService
    private lateinit var stockOnHandRepository: StockOnHandRepository
    private lateinit var stockMovementRepository: StockMovementRepository
    private lateinit var accountRepository: AccountRepository

    private val orgId = java.util.UUID.fromString("6c2f6004-070c-3d2d-9893-030d9211c19d")
    private val otherOrgId = java.util.UUID.fromString("8576b8f7-dd04-3e57-b849-081b3776f223")

    @BeforeEach
    fun setup() {
        productRepository = mock(ProductRepository::class.java)
        categoryRepository = mock(ProductCategoryRepository::class.java)
        organizationRepository = mock(OrganizationRepository::class.java)
        currencyService = mock(CurrencyService::class.java)
        taxGroupService = mock(TaxGroupService::class.java)
        stockOnHandRepository = mock(StockOnHandRepository::class.java)
        stockMovementRepository = mock(StockMovementRepository::class.java)
        accountRepository = mock(AccountRepository::class.java)
        productService =
            ProductService(
                productRepository,
                categoryRepository,
                organizationRepository,
                currencyService,
                taxGroupService,
                stockOnHandRepository,
                stockMovementRepository,
                accountRepository,
            )
    }

    private fun createMockProduct(
        sku: String = "WIDGET-001",
        organizationId: java.util.UUID = orgId,
        isActive: Boolean = true,
        priceCurrency: String = "USD",
        defaultPurchaseAccountId: java.util.UUID? = null,
    ) = Product(
        id = java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"),
        sku = sku,
        name = "Widget",
        description = "A test widget",
        categoryId = java.util.UUID.fromString("00000000-0000-0000-0000-000000000123"),
        imageUrl = "https://example.com/image.jpg",
        listPrice = BigDecimal("99.99"),
        priceCurrency = priceCurrency,
        defaultPurchaseAccountId = defaultPurchaseAccountId,
        taxGroupId = java.util.UUID.fromString("e8092e91-5002-31da-a72f-782e3cddd45b"),
        organizationId = organizationId,
        isActive = isActive,
    )

    private fun mockCurrency(code: String = "USD") {
        `when`(currencyService.getCurrency(code))
            .thenReturn(Currency(code = code, name = "US Dollar", symbol = "$", decimalPlaces = 2))
    }

    private fun mockPurchaseAccount(
        id: java.util.UUID,
        organizationId: java.util.UUID = orgId,
        type: AccountType = AccountType.EXPENSE,
        isActive: Boolean = true,
    ) {
        `when`(accountRepository.findById(id))
            .thenReturn(
                Optional.of(
                    Account(
                        id = id,
                        code = "6000",
                        name = "Operating Expenses",
                        type = type,
                        organizationId = organizationId,
                        isActive = isActive,
                    ),
                ),
            )
    }

    private fun mockOrganization(
        id: java.util.UUID = orgId,
        baseCurrency: String = "USD",
    ) {
        `when`(organizationRepository.findById(id))
            .thenReturn(
                Optional.of(
                    Organizations(
                        uuid = id,
                        orgSlug = "test-org",
                        name = "Test Org",
                        legalName = "Test Organization LLC",
                        tradeName = "Test Org",
                        baseCurrency = baseCurrency,
                        fiscalYearStart = java.time.LocalDateTime.now(),
                        timezone = "UTC",
                    ),
                ),
            )
    }

    @Test
    fun `createProduct should save product with explicit currency`() {
        mockCurrency("USD")
        `when`(productRepository.save(any<Product>())).thenAnswer { it.arguments[0] }

        val request =
            CreateProductRequest(
                sku = "WIDGET-001",
                name = "Widget",
                listPrice = BigDecimal("99.99"),
                priceCurrency = "USD",
            )

        val result = productService.createProduct(request, orgId)

        assertThat(result.sku).isEqualTo("WIDGET-001")
        assertThat(result.priceCurrency).isEqualTo("USD")
        assertThat(result.organizationId).isEqualTo(orgId)
    }

    @Test
    fun `createProduct should default priceCurrency to org base currency`() {
        mockOrganization(baseCurrency = "EUR")
        mockCurrency("EUR")
        `when`(productRepository.save(any<Product>())).thenAnswer { it.arguments[0] }

        val request =
            CreateProductRequest(
                sku = "PRODUCT-001",
                name = "Product",
                listPrice = BigDecimal("50.00"),
            )

        val result = productService.createProduct(request, orgId)

        assertThat(result.priceCurrency).isEqualTo("EUR")
    }

    @Test
    fun `createProduct should uppercase currency code`() {
        mockCurrency("USD")
        `when`(productRepository.save(any<Product>())).thenAnswer { it.arguments[0] }

        val request =
            CreateProductRequest(
                sku = "WIDGET-001",
                name = "Widget",
                listPrice = BigDecimal("99.99"),
                priceCurrency = " usd ",
            )

        val result = productService.createProduct(request, orgId)

        assertThat(result.priceCurrency).isEqualTo("USD")
    }

    @Test
    fun `createProduct should validate and save the default purchase account`() {
        val accountId = java.util.UUID.fromString("f7c06625-8f10-4f54-a5c6-81653a0bc102")
        mockCurrency("USD")
        mockPurchaseAccount(accountId)
        `when`(productRepository.save(any<Product>())).thenAnswer { it.arguments[0] }

        val result =
            productService.createProduct(
                CreateProductRequest(
                    sku = "WIDGET-001",
                    name = "Widget",
                    listPrice = BigDecimal("99.99"),
                    priceCurrency = "USD",
                    defaultPurchaseAccountId = accountId,
                ),
                orgId,
            )

        assertThat(result.defaultPurchaseAccountId).isEqualTo(accountId)
    }

    @Test
    fun `createProduct rejects a purchase account from another organization`() {
        val accountId = java.util.UUID.fromString("f7c06625-8f10-4f54-a5c6-81653a0bc102")
        mockCurrency("USD")
        mockPurchaseAccount(accountId, organizationId = otherOrgId)

        assertThrows<ResourceNotFoundException> {
            productService.createProduct(
                CreateProductRequest(
                    sku = "WIDGET-001",
                    name = "Widget",
                    listPrice = BigDecimal("99.99"),
                    priceCurrency = "USD",
                    defaultPurchaseAccountId = accountId,
                ),
                orgId,
            )
        }
    }

    @Test
    fun `createProduct should validate tax group exists and is active`() {
        mockOrganization()
        mockCurrency("USD")
        `when`(taxGroupService.getTaxGroup(java.util.UUID.fromString("e8092e91-5002-31da-a72f-782e3cddd45b"), orgId))
            .thenReturn(
                TaxGroup(
                    id = java.util.UUID.fromString("e8092e91-5002-31da-a72f-782e3cddd45b"),
                    code = "TS",
                    name = "Test",
                    taxRateIds = listOf(),
                    combinedRate = BigDecimal("5.00"),
                    organizationId = orgId,
                    isActive = false,
                ),
            )

        val request =
            CreateProductRequest(
                sku = "WIDGET-001",
                name = "Widget",
                listPrice = BigDecimal("99.99"),
                taxGroupId = java.util.UUID.fromString("e8092e91-5002-31da-a72f-782e3cddd45b"),
            )

        val exception =
            assertThrows<BusinessRuleException> {
                productService.createProduct(request, orgId)
            }
        assertThat(exception.message).contains("inactive")
    }

    @Test
    fun `createProduct should throw on duplicate SKU in organization`() {
        mockOrganization()
        mockCurrency("USD")
        `when`(productRepository.save(any<Product>()))
            .thenThrow(DuplicateKeyException("duplicate key error"))

        val request =
            CreateProductRequest(
                sku = "WIDGET-001",
                name = "Widget",
                listPrice = BigDecimal("99.99"),
            )

        val exception =
            assertThrows<BusinessRuleException> {
                productService.createProduct(request, orgId)
            }
        assertThat(exception.message)
            .contains("Product with SKU 'WIDGET-001' already exists in this organization")
    }

    @Test
    fun `getProduct should return product when org matches`() {
        val product = createMockProduct()
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(product))

        val result = productService.getProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), orgId)

        assertThat(result.id).isEqualTo(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"))
        assertThat(result.organizationId).isEqualTo(orgId)
    }

    @Test
    fun `getProduct should throw 404 when product not found`() {
        `when`(productRepository.findById(java.util.UUID.fromString("85900132-4a97-3e48-b90b-cad212e94cac"))).thenReturn(Optional.empty())

        assertThrows<ResourceNotFoundException> {
            productService.getProduct(java.util.UUID.fromString("85900132-4a97-3e48-b90b-cad212e94cac"), orgId)
        }
    }

    @Test
    fun `getProduct should throw 404 when org does not match (cross-org isolation)`() {
        val product = createMockProduct(organizationId = otherOrgId)
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(product))

        assertThrows<ResourceNotFoundException> {
            productService.getProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), orgId)
        }
    }

    @Test
    fun `listProducts defaults to active-only with no other filters`() {
        val product1 = createMockProduct(sku = "GADGET-001")
        val product2 = createMockProduct(sku = "WIDGET-001")
        `when`(productRepository.search(orgId, true, null, null)).thenReturn(listOf(product1, product2))

        val result = productService.listProducts(orgId)

        assertThat(result.map { it.sku }).containsExactly("GADGET-001", "WIDGET-001")
    }

    @Test
    fun `listProducts passes category through to repository`() {
        val product = createMockProduct()
        val categoryId = product.categoryId
        `when`(productRepository.search(orgId, true, categoryId, null)).thenReturn(listOf(product))

        val result = productService.listProducts(orgId, categoryId = categoryId)

        assertThat(result).hasSize(1)
        assertThat(result[0].categoryId).isEqualTo(categoryId)
    }

    @Test
    fun `listProducts passes explicit isActive false for soft-deleted listing`() {
        val inactive = createMockProduct(sku = "OLD-001", isActive = false)
        `when`(productRepository.search(orgId, false, null, null)).thenReturn(listOf(inactive))

        val result = productService.listProducts(orgId, isActive = false)

        assertThat(result).hasSize(1)
        assertThat(result[0].isActive).isFalse()
    }

    @Test
    fun `listProducts combines category and isActive filters`() {
        val product = createMockProduct()
        val categoryId = product.categoryId
        `when`(productRepository.search(orgId, true, categoryId, null)).thenReturn(listOf(product))

        val result = productService.listProducts(orgId, categoryId = categoryId, isActive = true)

        assertThat(result).hasSize(1)
        assertThat(result[0].categoryId).isEqualTo(categoryId)
    }

    @Test
    fun `listProducts passes search term through to repository`() {
        val product = createMockProduct(sku = "WIDGET-001")
        `when`(productRepository.search(orgId, true, null, "widget")).thenReturn(listOf(product))

        val result = productService.listProducts(orgId, search = "widget")

        assertThat(result).hasSize(1)
        assertThat(result[0].sku).isEqualTo("WIDGET-001")
    }

    @Test
    fun `listProducts returns empty when repository search yields nothing`() {
        `when`(productRepository.search(orgId, true, null, "NOMATCH")).thenReturn(emptyList())

        val result = productService.listProducts(orgId, search = "NOMATCH")

        assertThat(result).isEmpty()
    }

    @Test
    fun `updateProduct should perform partial update`() {
        val existing = createMockProduct()
        val updated = existing.apply { name = "Updated Widget" }
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))
        mockCurrency("USD")
        `when`(productRepository.save(any<Product>())).thenReturn(updated)

        val request = UpdateProductRequest(name = "Updated Widget")
        val result = productService.updateProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), request, orgId)

        assertThat(result.name).isEqualTo("Updated Widget")
        assertThat(result.sku).isEqualTo("WIDGET-001") // unchanged
    }

    @Test
    fun `updateProduct can set and clear default purchase account`() {
        val productId = java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")
        val accountId = java.util.UUID.fromString("f7c06625-8f10-4f54-a5c6-81653a0bc102")
        val product = createMockProduct()
        mockPurchaseAccount(accountId)
        `when`(productRepository.findById(productId)).thenReturn(Optional.of(product))
        `when`(productRepository.save(any<Product>())).thenAnswer { it.arguments[0] }

        val setRequest = UpdateProductRequest().apply { assignDefaultPurchaseAccountId(accountId) }
        val updated = productService.updateProduct(productId, setRequest, orgId)
        assertThat(updated.defaultPurchaseAccountId).isEqualTo(accountId)

        val clearRequest = UpdateProductRequest().apply { assignDefaultPurchaseAccountId(null) }
        val cleared = productService.updateProduct(productId, clearRequest, orgId)
        assertThat(cleared.defaultPurchaseAccountId).isNull()
    }

    @Test
    fun `updateProduct should throw when product inactive`() {
        val existing = createMockProduct(isActive = false)
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))

        val request = UpdateProductRequest(name = "Updated Widget")

        assertThrows<BusinessRuleException> {
            productService.updateProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), request, orgId)
        }
    }

    @Test
    fun `updateProduct should validate new tax group is active`() {
        val existing = createMockProduct()
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))
        mockCurrency("USD")
        `when`(taxGroupService.getTaxGroup(java.util.UUID.fromString("b634f85e-352e-3c6a-98de-9237abf136c3"), orgId))
            .thenReturn(
                TaxGroup(
                    id = java.util.UUID.fromString("b634f85e-352e-3c6a-98de-9237abf136c3"),
                    code = "NT",
                    name = "New",
                    taxRateIds = listOf(),
                    combinedRate = BigDecimal("5.00"),
                    organizationId = orgId,
                    isActive = false,
                ),
            )

        val request = UpdateProductRequest(taxGroupId = java.util.UUID.fromString("b634f85e-352e-3c6a-98de-9237abf136c3"))

        assertThrows<BusinessRuleException> {
            productService.updateProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), request, orgId)
        }
    }

    @Test
    fun `updateProduct should allow currency change`() {
        val existing = createMockProduct(priceCurrency = "USD")
        mockCurrency("EUR")
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))
        val updated = existing.apply { priceCurrency = "EUR" }
        `when`(productRepository.save(any<Product>())).thenReturn(updated)

        val request = UpdateProductRequest(priceCurrency = "EUR")
        val result = productService.updateProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), request, orgId)

        assertThat(result.priceCurrency).isEqualTo("EUR")
    }

    @Test
    fun `deleteProduct should set isActive to false (soft delete)`() {
        val existing = createMockProduct(isActive = true)
        val deleted = createMockProduct(isActive = false)
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))
        `when`(productRepository.save(any<Product>())).thenReturn(deleted)

        val result = productService.deleteProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), orgId)

        assertThat(result.isActive).isEqualTo(false)
    }

    @Test
    fun `deleteProduct should throw when already inactive`() {
        val existing = createMockProduct(isActive = false)
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))

        assertThrows<BusinessRuleException> {
            productService.deleteProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), orgId)
        }

        @Test
        fun `deleteProduct rejects products with stock or movement history`() {
            val existing = createMockProduct()
            `when`(productRepository.findById(existing.id)).thenReturn(Optional.of(existing))
            `when`(stockMovementRepository.existsByOrganizationIdAndProductId(orgId, existing.id)).thenReturn(true)

            assertThrows<BusinessRuleException> {
                productService.deleteProduct(existing.id, orgId)
            }
        }
    }

    @Test
    fun `deleteProduct should enforce cross-org isolation`() {
        val product = createMockProduct(organizationId = otherOrgId)
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(product))

        assertThrows<ResourceNotFoundException> {
            productService.deleteProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), orgId)
        }
    }

    @Test
    fun `createProduct trims surrounding whitespace from sku and name`() {
        mockCurrency("USD")
        `when`(productRepository.save(any<Product>())).thenAnswer { it.arguments[0] }

        val request =
            CreateProductRequest(
                sku = "  WIDGET-001  ",
                name = "  Widget  ",
                listPrice = BigDecimal("1"),
                priceCurrency = "USD",
            )

        val result = productService.createProduct(request, orgId)

        assertThat(result.sku).isEqualTo("WIDGET-001")
        assertThat(result.name).isEqualTo("Widget")
    }

    @Test
    fun `createProduct rejects blank sku after trim`() {
        mockCurrency("USD")
        val request =
            CreateProductRequest(
                sku = "   ",
                name = "Widget",
                listPrice = BigDecimal("1"),
                priceCurrency = "USD",
            )
        val ex =
            assertThrows<BusinessRuleException> {
                productService.createProduct(request, orgId)
            }
        assertThat(ex.message).contains("SKU")
    }

    @Test
    fun `createProduct rejects blank name after trim`() {
        mockCurrency("USD")
        val request =
            CreateProductRequest(
                sku = "WIDGET-001",
                name = "   ",
                listPrice = BigDecimal("1"),
                priceCurrency = "USD",
            )
        val ex =
            assertThrows<BusinessRuleException> {
                productService.createProduct(request, orgId)
            }
        assertThat(ex.message).contains("name")
    }

    @Test
    fun `updateProduct trims name when provided`() {
        val existing = createMockProduct()
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))
        mockCurrency("USD")
        `when`(productRepository.save(any<Product>())).thenAnswer { it.arguments[0] }

        val request = UpdateProductRequest(name = "  Renamed Widget  ")
        val result = productService.updateProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), request, orgId)

        assertThat(result.name).isEqualTo("Renamed Widget")
    }

    @Test
    fun `updateProduct rejects blank name`() {
        val existing = createMockProduct()
        `when`(
            productRepository.findById(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f")),
        ).thenReturn(Optional.of(existing))

        val request = UpdateProductRequest(name = "   ")
        assertThrows<BusinessRuleException> {
            productService.updateProduct(java.util.UUID.fromString("5bb2c240-6e9f-3a0e-8813-ed834a8c079f"), request, orgId)
        }
    }
}
