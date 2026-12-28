package com.aquinofroilan.tessera.domain.procurement.service

import com.aquinofroilan.tessera.domain.finance.dto.CreateBillRequest
import com.aquinofroilan.tessera.domain.finance.model.Account
import com.aquinofroilan.tessera.domain.finance.model.AccountType
import com.aquinofroilan.tessera.domain.finance.model.Bill
import com.aquinofroilan.tessera.domain.finance.model.Currency
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.finance.service.BillService
import com.aquinofroilan.tessera.domain.finance.service.CurrencyService
import com.aquinofroilan.tessera.domain.inventory.model.Product
import com.aquinofroilan.tessera.domain.inventory.model.ProductLot
import com.aquinofroilan.tessera.domain.inventory.model.StockMovementType
import com.aquinofroilan.tessera.domain.inventory.model.Warehouse
import com.aquinofroilan.tessera.domain.inventory.repository.ProductLotRepository
import com.aquinofroilan.tessera.domain.inventory.repository.ProductTracking
import com.aquinofroilan.tessera.domain.inventory.service.ProductService
import com.aquinofroilan.tessera.domain.inventory.service.StockMovementService
import com.aquinofroilan.tessera.domain.inventory.service.WarehouseService
import com.aquinofroilan.tessera.domain.organization.model.AuditAction
import com.aquinofroilan.tessera.domain.organization.model.AuditCategory
import com.aquinofroilan.tessera.domain.organization.model.Organizations
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.domain.organization.service.OrganizationAuditService
import com.aquinofroilan.tessera.domain.procurement.dto.BillMatchLineRequest
import com.aquinofroilan.tessera.domain.procurement.dto.BillMatchRequest
import com.aquinofroilan.tessera.domain.procurement.dto.CreatePurchaseOrderLineRequest
import com.aquinofroilan.tessera.domain.procurement.dto.CreatePurchaseOrderRequest
import com.aquinofroilan.tessera.domain.procurement.dto.GenerateBillLine
import com.aquinofroilan.tessera.domain.procurement.dto.GenerateBillRequest
import com.aquinofroilan.tessera.domain.procurement.dto.MatchStatus
import com.aquinofroilan.tessera.domain.procurement.dto.PurchaseOrderResponse
import com.aquinofroilan.tessera.domain.procurement.dto.ReceivePurchaseOrderLine
import com.aquinofroilan.tessera.domain.procurement.dto.ReceivePurchaseOrderRequest
import com.aquinofroilan.tessera.domain.procurement.dto.UpdatePurchaseOrderLineRequest
import com.aquinofroilan.tessera.domain.procurement.dto.UpdatePurchaseOrderRequest
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrder
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrderBillingStatus
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrderStatus
import com.aquinofroilan.tessera.domain.procurement.model.Vendor
import com.aquinofroilan.tessera.domain.procurement.model.VendorStatus
import com.aquinofroilan.tessera.domain.procurement.repository.PurchaseOrderRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Optional

class PurchaseOrderServiceTest {
    private lateinit var repository: PurchaseOrderRepository
    private lateinit var vendorService: VendorService
    private lateinit var warehouseService: WarehouseService
    private lateinit var productService: ProductService
    private val productLots = mock(ProductLotRepository::class.java)
    private lateinit var stockMovementService: StockMovementService
    private lateinit var accountRepository: AccountRepository
    private lateinit var billService: BillService
    private lateinit var journalEntryService: com.aquinofroilan.tessera.domain.finance.service.JournalEntryService
    private lateinit var organizationRepository: OrganizationRepository
    private lateinit var currencyService: CurrencyService
    private lateinit var auditService: OrganizationAuditService

    private lateinit var service: PurchaseOrderService

    private val orgId = java.util.UUID.fromString("e5628ca4-87a8-3e6f-8ae2-20213cc7ef92")
    private val userId = java.util.UUID.fromString("1db2395f-13ba-3d37-9d2b-f77d3eb3aa2e")
    private val productAccountId = java.util.UUID.fromString("429ce644-cc77-4a46-8913-286f8ee8b7b1")
    private val vendorDefaultAccountId = java.util.UUID.fromString("d0367730-a538-4592-9fd0-18e9d55f340f")
    private val lineOverrideAccountId = java.util.UUID.fromString("e7364c73-f87c-4bd0-9e85-5df6a9c5e661")
    private val encumbranceAccountId = java.util.UUID.fromString("6dcd8c02-7d54-4600-9423-e593f32ac101")

    @BeforeEach
    fun setup() {
        repository = mock(PurchaseOrderRepository::class.java)
        vendorService = mock(VendorService::class.java)
        warehouseService = mock(WarehouseService::class.java)
        productService = mock(ProductService::class.java)
        stockMovementService = mock(StockMovementService::class.java)
        accountRepository = mock(AccountRepository::class.java)
        billService = mock(BillService::class.java)
        journalEntryService = mock(com.aquinofroilan.tessera.domain.finance.service.JournalEntryService::class.java)
        organizationRepository = mock(OrganizationRepository::class.java)
        currencyService = mock(CurrencyService::class.java)
        auditService = mock(OrganizationAuditService::class.java)
        listOf("EUR", "PHP", "USD").forEach { code ->
            whenever(currencyService.getCurrency(code)).thenReturn(Currency(code, code, code, 2))
        }
        whenever(repository.countByOrganizationId(orgId)).thenReturn(0L)
        whenever(repository.save(any<PurchaseOrder>())).thenAnswer { it.arguments[0] }
        whenever(accountRepository.findById(any())).thenAnswer { invocation ->
            val id = invocation.getArgument<java.util.UUID>(0)
            Optional.of(
                Account(
                    id = id,
                    code = "6000",
                    name = "Operating Expenses",
                    type = AccountType.EXPENSE,
                    organizationId = orgId,
                ),
            )
        }
        whenever(accountRepository.findByOrganizationIdAndCode(orgId, "2160")).thenReturn(
            Optional.of(
                Account(
                    id = encumbranceAccountId,
                    code = "2160",
                    name = "Purchase Order Encumbrances",
                    type = AccountType.LIABILITY,
                    organizationId = orgId,
                ),
            ),
        )
        val dummyJe =
            com.aquinofroilan.tessera.domain.finance.model.JournalEntry(
                entryNumber = "JE-0001",
                date = LocalDate.now(),
                description = "Dummy",
                organizationId = orgId,
                lines = emptyList(),
                createdBy = userId,
            )
        whenever(journalEntryService.createJournalEntry(any(), any(), any())).thenReturn(dummyJe)
        whenever(
            vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId),
        ).thenReturn(
            Vendor(
                id = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                name = "Acme",
                organizationId = orgId,
                defaultExpenseAccountId = vendorDefaultAccountId,
                currencyCode = "PHP",
            ),
        )
        whenever(warehouseService.getWarehouse(java.util.UUID.fromString("c91d2c12-b2b4-3634-a3bb-d0ff561af4ff"), orgId))
            .thenReturn(
                Warehouse(
                    id = java.util.UUID.fromString("c91d2c12-b2b4-3634-a3bb-d0ff561af4ff"),
                    code = "MAIN",
                    name = "Main",
                    organizationId = orgId,
                ),
            )
        whenever(productService.getProduct(java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89"), orgId)).thenReturn(
            Product(
                id = java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89"),
                sku = "SKU-1",
                name = "Widget",
                listPrice = BigDecimal("9"),
                priceCurrency = "USD",
                organizationId = orgId,
                defaultPurchaseAccountId = productAccountId,
            ),
        )
        service =
            PurchaseOrderService(
                repository,
                vendorService,
                warehouseService,
                productService,
                stockMovementService,
                accountRepository,
                billService,
                journalEntryService,
                organizationRepository,
                currencyService,
                auditService,
                productLots,
            )
    }

    private fun createRequest(
        currencyCode: String? = null,
        accountId: java.util.UUID? = null,
    ) = CreatePurchaseOrderRequest(
        vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
        warehouseId = java.util.UUID.fromString("c91d2c12-b2b4-3634-a3bb-d0ff561af4ff"),
        orderDate = LocalDate.of(2026, 5, 1),
        lines =
            listOf(
                CreatePurchaseOrderLineRequest(
                    productId = java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89"),
                    accountId = accountId,
                    quantity = BigDecimal("10"),
                    unitCost = BigDecimal("5"),
                ),
            ),
        currencyCode = currencyCode,
    )

    private fun verifyPurchaseOrderAudit(
        action: AuditAction,
        purchaseOrder: PurchaseOrder,
        actorId: java.util.UUID,
    ) {
        verify(auditService).logEvent(
            organizationId = eq(orgId),
            action = eq(action.name),
            category = eq(AuditCategory.PROCUREMENT),
            entityType = eq("PURCHASE_ORDER"),
            entityId = eq(purchaseOrder.id.toString()),
            oldValue = anyOrNull(),
            newValue = anyOrNull(),
            actorId = eq(actorId),
            actorName = anyOrNull(),
            ipAddress = anyOrNull(),
            userAgent = anyOrNull(),
        )
    }

    private fun updateRequest(
        po: PurchaseOrder,
        lineId: java.util.UUID? = po.lines.first().id,
    ) = UpdatePurchaseOrderRequest(
        vendorId = po.vendorId,
        warehouseId = po.warehouseId,
        orderDate = po.orderDate,
        lines =
            listOf(
                UpdatePurchaseOrderLineRequest(
                    id = lineId,
                    productId = po.lines.first().productId,
                    quantity = BigDecimal("10"),
                    unitCost = BigDecimal("5"),
                ),
            ),
    )

    @Test
    fun `create computes line totals and order total and starts in DRAFT`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)

        assertThat(po.poNumber).isEqualTo("PO-0001")
        assertThat(po.status).isEqualTo(PurchaseOrderStatus.DRAFT)
        assertThat(po.lines).hasSize(1)
        assertThat(po.lines.first().lineTotal).isEqualByComparingTo("50")
        assertThat(po.totalAmount).isEqualByComparingTo("50")
        assertThat(po.lines.first().productSku).isEqualTo("SKU-1")
        assertThat(po.lines.first().purchaseOrder).isSameAs(po)
        assertThat(po.lines.first().accountId).isEqualTo(productAccountId)
        assertThat(po.currencyCode).isEqualTo("PHP")
        val tracking = ProductTracking(po.lines.first().productId, isLotTracked = true, isSerialized = true, hasExpiry = true)
        val response = PurchaseOrderResponse.from(po, mapOf(tracking.id to tracking))
        assertThat(response.currencyCode).isEqualTo("PHP")
        assertThat(response.lines.first().isLotTracked).isTrue()
        assertThat(response.lines.first().isSerialized).isTrue()
        assertThat(response.lines.first().hasExpiry).isTrue()
        verifyPurchaseOrderAudit(AuditAction.PURCHASE_ORDER_CREATED, po, userId)
    }

    @Test
    fun `update replaces draft order details and lines while preserving supplied line IDs`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)
        val existingLineId = po.lines.first().id
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)

        val updated =
            service.updatePurchaseOrder(
                po.id,
                UpdatePurchaseOrderRequest(
                    vendorId = po.vendorId,
                    warehouseId = po.warehouseId,
                    orderDate = LocalDate.of(2026, 5, 2),
                    expectedDate = LocalDate.of(2026, 5, 20),
                    referenceNumber = "REQ-42",
                    currencyCode = "EUR",
                    lines =
                        listOf(
                            UpdatePurchaseOrderLineRequest(
                                id = existingLineId,
                                productId = po.lines.first().productId,
                                accountId = lineOverrideAccountId,
                                quantity = BigDecimal("4"),
                                unitCost = BigDecimal("7"),
                                description = "Updated line",
                            ),
                            UpdatePurchaseOrderLineRequest(
                                productId = po.lines.first().productId,
                                quantity = BigDecimal("2"),
                                unitCost = BigDecimal("3"),
                            ),
                        ),
                ),
                orgId,
                userId,
            )

        assertThat(updated.id).isEqualTo(po.id)
        assertThat(updated.poNumber).isEqualTo(po.poNumber)
        assertThat(updated.status).isEqualTo(PurchaseOrderStatus.DRAFT)
        assertThat(updated.orderDate).isEqualTo(LocalDate.of(2026, 5, 2))
        assertThat(updated.expectedDate).isEqualTo(LocalDate.of(2026, 5, 20))
        assertThat(updated.referenceNumber).isEqualTo("REQ-42")
        assertThat(updated.currencyCode).isEqualTo("EUR")
        assertThat(updated.lines).hasSize(2)
        assertThat(updated.lines.first().id).isEqualTo(existingLineId)
        assertThat(updated.lines.first().accountId).isEqualTo(lineOverrideAccountId)
        assertThat(updated.lines.first().lineTotal).isEqualByComparingTo("28")
        assertThat(updated.lines.first().purchaseOrder).isSameAs(updated)
        assertThat(updated.lines.last().lineNumber).isEqualTo(2)
        assertThat(updated.totalAmount).isEqualByComparingTo("34")
        verify(repository, times(2)).save(updated)
        verifyPurchaseOrderAudit(AuditAction.PURCHASE_ORDER_UPDATED, updated, userId)
    }

    @Test
    fun `update rejects a non-draft purchase order`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)

        assertThatThrownBy {
            service.updatePurchaseOrder(
                po.id,
                updateRequest(po),
                orgId,
                userId,
            )
        }.isInstanceOf(BusinessRuleException::class.java)
            .hasMessageContaining("Only draft purchase orders")
    }

    @Test
    fun `update rejects a line ID belonging to another purchase order`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)

        assertThatThrownBy {
            service.updatePurchaseOrder(
                po.id,
                updateRequest(po, lineId = java.util.UUID.randomUUID()),
                orgId,
                userId,
            )
        }.isInstanceOf(BusinessRuleException::class.java)
            .hasMessageContaining("does not belong to this purchase order")
    }

    @Test
    fun `PO line account override takes precedence over product and vendor defaults`() {
        val po = service.createPurchaseOrder(createRequest(accountId = lineOverrideAccountId), orgId, userId)

        assertThat(po.lines.first().accountId).isEqualTo(lineOverrideAccountId)
    }

    @Test
    fun `PO line falls back to vendor account when product has no purchase account`() {
        whenever(productService.getProduct(java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89"), orgId))
            .thenReturn(
                Product(
                    id = java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89"),
                    sku = "SKU-1",
                    name = "Widget",
                    listPrice = BigDecimal("9"),
                    priceCurrency = "USD",
                    organizationId = orgId,
                ),
            )

        val po = service.createPurchaseOrder(createRequest(), orgId, userId)

        assertThat(po.lines.first().accountId).isEqualTo(vendorDefaultAccountId)
    }

    @Test
    fun `create rejects PO line without a valid expense or asset account`() {
        whenever(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId))
            .thenReturn(
                Vendor(
                    id = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                    name = "Acme",
                    organizationId = orgId,
                    currencyCode = "PHP",
                ),
            )
        whenever(productService.getProduct(java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89"), orgId))
            .thenReturn(
                Product(
                    id = java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89"),
                    sku = "SKU-1",
                    name = "Widget",
                    listPrice = BigDecimal("9"),
                    priceCurrency = "USD",
                    organizationId = orgId,
                ),
            )

        assertThatThrownBy { service.createPurchaseOrder(createRequest(), orgId, userId) }
            .isInstanceOf(BusinessRuleException::class.java)
            .hasMessageContaining("Purchase account is required")
    }

    @Test
    fun `create rejects a PO line account that is not an asset or expense`() {
        whenever(accountRepository.findById(lineOverrideAccountId)).thenReturn(
            Optional.of(
                Account(
                    id = lineOverrideAccountId,
                    code = "2160",
                    name = "Purchase Order Encumbrances",
                    type = AccountType.LIABILITY,
                    organizationId = orgId,
                ),
            ),
        )

        assertThatThrownBy {
            service.createPurchaseOrder(createRequest(accountId = lineOverrideAccountId), orgId, userId)
        }.isInstanceOf(BusinessRuleException::class.java)
            .hasMessageContaining("must be an asset or expense account")
    }

    @Test
    fun `approval posts line account against purchase order encumbrances`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)

        service.approvePurchaseOrder(po.id, orgId, userId)

        val captor = argumentCaptor<com.aquinofroilan.tessera.domain.finance.dto.CreateJournalEntryRequest>()
        verify(journalEntryService).createJournalEntry(captor.capture(), eq(orgId), eq(userId))
        assertThat(captor.firstValue.lines).hasSize(2)
        assertThat(captor.firstValue.lines[0].accountId).isEqualTo(productAccountId)
        assertThat(captor.firstValue.lines[1].accountId).isEqualTo(encumbranceAccountId)
        verifyPurchaseOrderAudit(AuditAction.PURCHASE_ORDER_APPROVED, po, userId)
    }

    @Test
    fun `create uses requested currency over vendor default`() {
        val po = service.createPurchaseOrder(createRequest(currencyCode = " eur "), orgId, userId)

        assertThat(po.currencyCode).isEqualTo("EUR")
        verify(currencyService).getCurrency("EUR")
    }

    @Test
    fun `create defaults currency to organization when vendor currency is missing`() {
        whenever(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId))
            .thenReturn(
                Vendor(
                    id = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                    name = "Acme",
                    organizationId = orgId,
                ),
            )
        whenever(organizationRepository.findById(orgId)).thenReturn(
            Optional.of(
                Organizations(
                    uuid = orgId,
                    orgSlug = "test-org",
                    name = "Test Org",
                    legalName = "Test Organization",
                    tradeName = "Test Org",
                    baseCurrency = "USD",
                    fiscalYearStart = LocalDate.of(2026, 1, 1).atStartOfDay(),
                    timezone = "UTC",
                ),
            ),
        )

        val po = service.createPurchaseOrder(createRequest(), orgId, userId)

        assertThat(po.currencyCode).isEqualTo("USD")
    }

    @Test
    fun `create rejects inactive vendor`() {
        whenever(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId))
            .thenReturn(
                Vendor(
                    id = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                    name = "Acme",
                    organizationId = orgId,
                    status = VendorStatus.INACTIVE,
                ),
            )

        assertThatThrownBy { service.createPurchaseOrder(createRequest(), orgId, userId) }
            .isInstanceOf(BusinessRuleException::class.java)
    }

    @Test
    fun `receive posts a RECEIPT stock movement per line and marks RECEIVED`() {
        val approved = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        whenever(repository.findForUpdate(approved.id, orgId)).thenReturn(approved)

        val received = service.receivePurchaseOrder(approved.id, null, orgId, userId)

        assertThat(received.status).isEqualTo(PurchaseOrderStatus.RECEIVED)
        verifyPurchaseOrderAudit(AuditAction.PURCHASE_ORDER_RECEIVED, received, userId)
        verify(stockMovementService, times(1)).createMovement(
            argThat {
                type == StockMovementType.RECEIPT &&
                    lotNumber == null &&
                    warehouseId == java.util.UUID.fromString("c91d2c12-b2b4-3634-a3bb-d0ff561af4ff") &&
                    productId == java.util.UUID.fromString("c2cf5eda-4c7a-30a7-9e0b-be843869ca89")
            },
            eq(orgId),
            eq(userId),
        )
    }

    @Test
    fun `receive is rejected unless APPROVED`() {
        val draft = service.createPurchaseOrder(createRequest(), orgId, userId)
        whenever(repository.findForUpdate(draft.id, orgId)).thenReturn(draft)

        assertThatThrownBy { service.receivePurchaseOrder(draft.id, null, orgId, userId) }
            .isInstanceOf(BusinessRuleException::class.java)
        verify(stockMovementService, never()).createMovement(any(), any(), any())
    }

    @Test
    fun `partial receive leaves the order PARTIALLY_RECEIVED`() {
        val approved = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        val lineId = approved.lines.first().id
        whenever(repository.findForUpdate(approved.id, orgId)).thenReturn(approved)

        val result =
            service.receivePurchaseOrder(
                approved.id,
                ReceivePurchaseOrderRequest(listOf(ReceivePurchaseOrderLine(lineId, BigDecimal("4"), " LOT-1 "))),
                orgId,
                userId,
            )

        assertThat(result.status).isEqualTo(PurchaseOrderStatus.PARTIALLY_RECEIVED)
        assertThat(result.lines.first().receivedQuantity).isEqualByComparingTo("4")
        verify(stockMovementService).createMovement(argThat { lotNumber == "LOT-1" }, eq(orgId), eq(userId))
    }

    @Test
    fun `serialized receipt passes trimmed serials and expiry to inventory`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)
        val expiry = LocalDate.of(2030, 1, 1)
        val line = ReceivePurchaseOrderLine(po.lines.first().id, BigDecimal("2"), "LOT", listOf(" A ", "B"), expiry)

        service.receivePurchaseOrder(po.id, ReceivePurchaseOrderRequest(listOf(line)), orgId, userId)

        verify(stockMovementService).createMovement(
            argThat { lotNumber == "LOT" && serialNumbers == listOf("A", "B") && expiryDate == expiry },
            eq(orgId),
            eq(userId),
        )
    }

    @Test
    fun `existing lot expiry is returned and cannot be overwritten by a receipt`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        whenever(repository.findById(po.id)).thenReturn(Optional.of(po))
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)
        val line = po.lines.first()
        val expiry = LocalDate.of(2030, 1, 1)
        whenever(productLots.findByOrganizationIdAndProductIdAndLotNumber(orgId, line.productId, "LOT")).thenReturn(
            ProductLot(organizationId = orgId, productId = line.productId, lotNumber = "LOT", expiryDate = expiry),
        )
        assertThat(service.getReceiptExpiry(po.id, line.id, "LOT", orgId)).isEqualTo(expiry)
        val receipt = ReceivePurchaseOrderLine(line.id, BigDecimal.ONE, "LOT", expiryDate = expiry.plusDays(1))
        assertThatThrownBy { service.receivePurchaseOrder(po.id, ReceivePurchaseOrderRequest(listOf(receipt)), orgId, userId) }
            .isInstanceOf(BusinessRuleException::class.java)
            .hasMessageContaining("already has an expiry")
        verify(stockMovementService, never()).createMovement(any(), any(), any())
    }

    @Test
    fun `duplicate receipt lines cannot silently overwrite a lot`() {
        val approved = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        whenever(repository.findForUpdate(approved.id, orgId)).thenReturn(approved)
        val lines = listOf("A", "B").map { ReceivePurchaseOrderLine(approved.lines.first().id, BigDecimal.ONE, it) }

        assertThatThrownBy { service.receivePurchaseOrder(approved.id, ReceivePurchaseOrderRequest(lines), orgId, userId) }
            .isInstanceOf(BusinessRuleException::class.java)
            .hasMessageContaining("separate receipts")
        verify(stockMovementService, never()).createMovement(any(), any(), any())
    }

    @Test
    fun `receiving more than ordered is rejected`() {
        val approved = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        val lineId = approved.lines.first().id
        whenever(repository.findForUpdate(approved.id, orgId)).thenReturn(approved)

        assertThatThrownBy {
            service.receivePurchaseOrder(
                approved.id,
                ReceivePurchaseOrderRequest(listOf(ReceivePurchaseOrderLine(lineId, BigDecimal("11")))),
                orgId,
                userId,
            )
        }.isInstanceOf(BusinessRuleException::class.java)
    }

    @Test
    fun `generateBill carries the saved account product tax group and PO line ID`() {
        val received =
            service
                .createPurchaseOrder(createRequest(), orgId, userId)
                .let { po ->
                    po.apply {
                        status = PurchaseOrderStatus.RECEIVED
                        lines = lines.map { line -> line.apply { receivedQuantity = quantity } }.toMutableList()
                    }
                }
        whenever(repository.findForUpdate(received.id, orgId)).thenReturn(received)
        whenever(billService.createBill(any(), eq(orgId), any())).thenReturn(mock(Bill::class.java))
        val poLine = received.lines.single()
        val taxGroupId = java.util.UUID.randomUUID()
        productService.getProduct(poLine.productId, orgId).taxGroupId = taxGroupId

        service.generateBill(received.id, null, orgId, userId)

        val captor = argumentCaptor<CreateBillRequest>()
        verify(billService).createBill(captor.capture(), eq(orgId), any())
        val billReq = captor.firstValue
        assertThat(billReq.lines).hasSize(1)
        assertThat(billReq.lines.first().accountId).isEqualTo(productAccountId)
        assertThat(billReq.lines.first().amount).isEqualByComparingTo("50")
        assertThat(billReq.lines.single().taxGroupId).isEqualTo(taxGroupId)
        assertThat(billReq.lines.single().purchaseOrderLineId).isEqualTo(poLine.id)
        assertThat(billReq.currencyCode).isEqualTo("PHP")
        verifyPurchaseOrderAudit(AuditAction.PURCHASE_ORDER_BILL_GENERATED, received, userId)
    }

    @Test
    fun `close rejects incomplete receipts and incomplete billing without changing status`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)
        val line = po.lines.single()
        line.receivedQuantity = BigDecimal.ONE
        line.billedQuantity = BigDecimal.ONE
        po.status = PurchaseOrderStatus.PARTIALLY_RECEIVED
        assertThat(po.billingStatus).isEqualTo(PurchaseOrderBillingStatus.PARTIALLY_BILLED)
        assertThatThrownBy { service.closePurchaseOrder(po.id, orgId, userId) }.isInstanceOf(BusinessRuleException::class.java)
        po.status = PurchaseOrderStatus.RECEIVED
        line.billedQuantity = line.quantity
        assertThatThrownBy { service.closePurchaseOrder(po.id, orgId, userId) }.hasMessageContaining("fully received")
        line.receivedQuantity = line.quantity
        for (billed in listOf(BigDecimal.ZERO, BigDecimal.ONE, line.quantity + BigDecimal.ONE)) {
            line.billedQuantity = billed
            assertThatThrownBy { service.closePurchaseOrder(po.id, orgId, userId) }.hasMessageContaining("Bill all")
            assertThat(po.status).isEqualTo(PurchaseOrderStatus.RECEIVED)
        }
    }

    @Test
    fun `close records purchase order audit event`() {
        val received = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.RECEIVED }
        whenever(repository.findForUpdate(received.id, orgId)).thenReturn(received)
        received.lines.forEach {
            it.receivedQuantity = it.quantity
            it.billedQuantity = it.quantity.setScale(4)
        }

        val closed = service.closePurchaseOrder(received.id, orgId, userId)

        assertThat(closed.status).isEqualTo(PurchaseOrderStatus.CLOSED)
        assertThat(closed.billingStatus).isEqualTo(PurchaseOrderBillingStatus.FULLY_BILLED)
        assertThatThrownBy { service.closePurchaseOrder(received.id, orgId, userId) }.isInstanceOf(BusinessRuleException::class.java)
        verifyPurchaseOrderAudit(AuditAction.PURCHASE_ORDER_CLOSED, closed, userId)
    }

    @Test
    fun `generateBill rejects a unit cost beyond price tolerance`() {
        val received =
            service
                .createPurchaseOrder(createRequest(), orgId, userId)
                .let { po ->
                    po.apply {
                        status = PurchaseOrderStatus.RECEIVED
                        lines = lines.map { line -> line.apply { receivedQuantity = quantity } }.toMutableList()
                    }
                }
        val lineId = received.lines.first().id
        whenever(repository.findForUpdate(received.id, orgId)).thenReturn(received)
        // PO cost is 5; billing at 10 is a 100% variance, well beyond the 5% tolerance.
        assertThatThrownBy {
            service.generateBill(
                received.id,
                GenerateBillRequest(listOf(GenerateBillLine(lineId, BigDecimal("10"), BigDecimal("10")))),
                orgId,
                userId,
            )
        }.isInstanceOf(BusinessRuleException::class.java)
        verify(billService, never()).createBill(any(), any(), any())
    }

    @Test
    fun `cancel rejects received or terminal orders without reversing stock or releasing funds`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)
        val line = po.lines.first()
        for (status in PurchaseOrderStatus.entries - setOf(PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.APPROVED)) {
            po.status = status
            line.receivedQuantity = if (status == PurchaseOrderStatus.RECEIVED) line.quantity else BigDecimal.ONE
            val before = line.receivedQuantity
            assertThatThrownBy { service.cancelPurchaseOrder(po.id, orgId, userId) }.isInstanceOf(BusinessRuleException::class.java)
            assertThat(po.status).isEqualTo(status)
            assertThat(line.receivedQuantity).isEqualTo(before)
            assertThat(po.cancelledAt).isNull()
        }
        verify(stockMovementService, never()).reverseByReference(any(), any(), any())
        verify(journalEntryService, never()).releasePurchaseOrderEncumbrance(any(), any(), any())
    }

    @Test
    fun `receipts or bills block cancellation even with an eligible status`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)
        val line = po.lines.first()
        for (status in listOf(PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.APPROVED)) {
            po.status = status
            line.receivedQuantity = BigDecimal.ONE
            assertThatThrownBy { service.cancelPurchaseOrder(po.id, orgId, userId) }.isInstanceOf(BusinessRuleException::class.java)
            line.receivedQuantity = BigDecimal.ZERO
            line.billedQuantity = BigDecimal.ONE
            assertThatThrownBy { service.cancelPurchaseOrder(po.id, orgId, userId) }.isInstanceOf(BusinessRuleException::class.java)
            line.billedQuantity = BigDecimal.ZERO
            assertThat(po.status).isEqualTo(status)
        }
        verify(journalEntryService, never()).releasePurchaseOrderEncumbrance(any(), any(), any())
    }

    @Test
    fun `draft cancellation records an audit event without a release`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId)
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)
        val result = service.cancelPurchaseOrder(po.id, orgId, userId)
        assertThat(result.status).isEqualTo(PurchaseOrderStatus.CANCELLED)
        assertThat(result.cancelledAt).isNotNull()
        verifyPurchaseOrderAudit(AuditAction.PURCHASE_ORDER_CANCELLED, result, userId)
        verify(journalEntryService, never()).releasePurchaseOrderEncumbrance(any(), any(), any())
    }

    @Test
    fun `approved order releases only once and rejects a stale receipt`() {
        val po = service.createPurchaseOrder(createRequest(), orgId, userId).apply { status = PurchaseOrderStatus.APPROVED }
        whenever(repository.findForUpdate(po.id, orgId)).thenReturn(po)
        val result = service.cancelPurchaseOrder(po.id, orgId, userId)
        assertThat(result.status).isEqualTo(PurchaseOrderStatus.CANCELLED)
        assertThatThrownBy { service.cancelPurchaseOrder(po.id, orgId, userId) }.isInstanceOf(BusinessRuleException::class.java)
        assertThatThrownBy { service.receivePurchaseOrder(po.id, null, orgId, userId) }.isInstanceOf(BusinessRuleException::class.java)
        verify(journalEntryService).releasePurchaseOrderEncumbrance(po.id, orgId, userId)
        verify(stockMovementService, never()).createMovement(any(), any(), any())
    }

    @Test
    fun `match preview flags price variance and over-billing`() {
        val received =
            service
                .createPurchaseOrder(createRequest(), orgId, userId)
                .let { po ->
                    po.apply {
                        status = PurchaseOrderStatus.RECEIVED
                        lines = lines.map { line -> line.apply { receivedQuantity = quantity } }.toMutableList()
                    }
                }
        val lineId = received.lines.first().id
        whenever(repository.findById(received.id)).thenReturn(Optional.of(received))

        // PO: qty 10 @ 5, fully received. Vendor bills 12 @ 5.10 -> over-billed AND >5% price variance.
        val overBilled =
            service.previewBillMatch(
                received.id,
                BillMatchRequest(listOf(BillMatchLineRequest(lineId, BigDecimal("12"), BigDecimal("5.10")))),
                orgId,
            )
        assertThat(overBilled.matched).isFalse()
        assertThat(overBilled.lines.first().status).isEqualTo(MatchStatus.OVER_BILLED)
        assertThat(overBilled.lines.first().billableQuantity).isEqualByComparingTo("10")

        // Vendor bills 10 @ 5.10 -> within qty, but 2% price variance is within the 5% tolerance.
        val matched =
            service.previewBillMatch(
                received.id,
                BillMatchRequest(listOf(BillMatchLineRequest(lineId, BigDecimal("10"), BigDecimal("5.10")))),
                orgId,
            )
        assertThat(matched.matched).isTrue()
        assertThat(matched.lines.first().status).isEqualTo(MatchStatus.MATCHED)

        // Vendor bills 10 @ 6 -> 20% price variance, beyond tolerance.
        val priceVariance =
            service.previewBillMatch(
                received.id,
                BillMatchRequest(listOf(BillMatchLineRequest(lineId, BigDecimal("10"), BigDecimal("6")))),
                orgId,
            )
        assertThat(priceVariance.lines.first().status).isEqualTo(MatchStatus.PRICE_VARIANCE)
    }
}
