package com.aquinofroilan.tessera.domain.procurement.service

import com.aquinofroilan.tessera.domain.finance.dto.BillLineRequest
import com.aquinofroilan.tessera.domain.finance.dto.CreateBillRequest
import com.aquinofroilan.tessera.domain.finance.model.AccountType
import com.aquinofroilan.tessera.domain.finance.model.Bill
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.finance.service.BillService
import com.aquinofroilan.tessera.domain.finance.service.CurrencyService
import com.aquinofroilan.tessera.domain.inventory.dto.CreateStockMovementRequest
import com.aquinofroilan.tessera.domain.inventory.model.Product
import com.aquinofroilan.tessera.domain.inventory.model.StockMovementType
import com.aquinofroilan.tessera.domain.inventory.repository.ProductLotRepository
import com.aquinofroilan.tessera.domain.inventory.service.ProductService
import com.aquinofroilan.tessera.domain.inventory.service.StockMovementService
import com.aquinofroilan.tessera.domain.inventory.service.WarehouseService
import com.aquinofroilan.tessera.domain.organization.model.AuditAction
import com.aquinofroilan.tessera.domain.organization.model.AuditCategory
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.domain.organization.service.OrganizationAuditService
import com.aquinofroilan.tessera.domain.procurement.dto.BillMatchLineResult
import com.aquinofroilan.tessera.domain.procurement.dto.BillMatchRequest
import com.aquinofroilan.tessera.domain.procurement.dto.BillMatchResult
import com.aquinofroilan.tessera.domain.procurement.dto.CreatePurchaseOrderLineRequest
import com.aquinofroilan.tessera.domain.procurement.dto.CreatePurchaseOrderRequest
import com.aquinofroilan.tessera.domain.procurement.dto.GenerateBillRequest
import com.aquinofroilan.tessera.domain.procurement.dto.MatchStatus
import com.aquinofroilan.tessera.domain.procurement.dto.ReceivePurchaseOrderRequest
import com.aquinofroilan.tessera.domain.procurement.dto.UpdatePurchaseOrderRequest
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrder
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrderBillingStatus
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrderLine
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrderStatus
import com.aquinofroilan.tessera.domain.procurement.model.Vendor
import com.aquinofroilan.tessera.domain.procurement.model.VendorStatus
import com.aquinofroilan.tessera.domain.procurement.repository.PurchaseOrderRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import com.aquinofroilan.tessera.util.CurrencyCodeNormalizer
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@Service
class PurchaseOrderService(
    private val purchaseOrderRepository: PurchaseOrderRepository,
    private val vendorService: VendorService,
    private val warehouseService: WarehouseService,
    private val productService: ProductService,
    private val stockMovementService: StockMovementService,
    private val accountRepository: AccountRepository,
    private val billService: BillService,
    private val journalEntryService: com.aquinofroilan.tessera.domain.finance.service.JournalEntryService,
    private val organizationRepository: OrganizationRepository,
    private val currencyService: CurrencyService,
    private val auditService: OrganizationAuditService,
    private val productLots: ProductLotRepository,
) {
    @Transactional
    fun createPurchaseOrder(
        request: CreatePurchaseOrderRequest,
        organizationId: java.util.UUID,
        createdBy: java.util.UUID,
    ): PurchaseOrder {
        val vendor = vendorService.getVendor(request.vendorId, organizationId)
        if (vendor.status != VendorStatus.ACTIVE) {
            throw BusinessRuleException("Cannot create a purchase order for an inactive vendor")
        }
        val currencyCode =
            CurrencyCodeNormalizer.normalize(
                request.currencyCode ?: vendor.currencyCode ?: getOrganizationBaseCurrency(organizationId),
            )
        currencyService.getCurrency(currencyCode)

        val warehouse = warehouseService.getWarehouse(request.warehouseId, organizationId)
        if (!warehouse.isActive) {
            throw BusinessRuleException("Cannot create a purchase order for an inactive warehouse")
        }

        val lines =
            buildPurchaseOrderLines(
                request.lines,
                List(request.lines.size) { null },
                vendor,
                organizationId,
            )

        val total = lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.lineTotal) }

        val purchaseOrder =
            saveWithRetry(organizationId) { number ->
                PurchaseOrder(
                    poNumber = number,
                    vendorId = vendor.id,
                    vendorName = vendor.name,
                    warehouseId = warehouse.id,
                    orderDate = request.orderDate ?: throw BusinessRuleException("Order date is required"),
                    expectedDate = request.expectedDate,
                    referenceNumber = request.referenceNumber,
                    organizationId = organizationId,
                    lines = lines,
                    totalAmount = total,
                    createdBy = createdBy,
                    currencyCode = currencyCode,
                ).also { purchaseOrder ->
                    purchaseOrder.lines.forEach { it.purchaseOrder = purchaseOrder }
                }
            }
        auditPurchaseOrder(
            purchaseOrder = purchaseOrder,
            action = AuditAction.PURCHASE_ORDER_CREATED,
            oldValue = null,
            actorId = createdBy,
        )
        return purchaseOrder
    }

    fun getPurchaseOrder(
        id: java.util.UUID,
        organizationId: java.util.UUID,
    ): PurchaseOrder {
        val po =
            purchaseOrderRepository.findById(id).orElseThrow {
                ResourceNotFoundException("Purchase order not found")
            }
        if (po.organizationId != organizationId) {
            throw ResourceNotFoundException("Purchase order not found")
        }
        return po
    }

    private fun lockPurchaseOrder(
        id: java.util.UUID,
        organizationId: java.util.UUID,
    ): PurchaseOrder =
        purchaseOrderRepository.findForUpdate(id, organizationId)
            ?: throw ResourceNotFoundException("Purchase order not found")

    @Transactional
    fun updatePurchaseOrder(
        id: java.util.UUID,
        request: UpdatePurchaseOrderRequest,
        organizationId: java.util.UUID,
        updatedBy: java.util.UUID,
    ): PurchaseOrder {
        val po = lockPurchaseOrder(id, organizationId)
        if (po.status != PurchaseOrderStatus.DRAFT) {
            throw BusinessRuleException("Only draft purchase orders can be updated")
        }
        val oldValue = po.toAuditSnapshot()

        val vendor = vendorService.getVendor(request.vendorId, organizationId)
        if (vendor.status != VendorStatus.ACTIVE) {
            throw BusinessRuleException("Cannot update a purchase order with an inactive vendor")
        }
        val warehouse = warehouseService.getWarehouse(request.warehouseId, organizationId)
        if (!warehouse.isActive) {
            throw BusinessRuleException("Cannot update a purchase order with an inactive warehouse")
        }
        val currencyCode =
            CurrencyCodeNormalizer.normalize(
                request.currencyCode ?: vendor.currencyCode ?: getOrganizationBaseCurrency(organizationId),
            )
        currencyService.getCurrency(currencyCode)

        val requestedLineIds = request.lines.map { it.id }
        if (requestedLineIds.filterNotNull().toSet().size != requestedLineIds.count { it != null }) {
            throw BusinessRuleException("Purchase order line IDs must be unique")
        }
        val existingLines = po.lines.associateBy { it.id }
        val unknownLineIds = requestedLineIds.filterNotNull() - existingLines.keys
        if (unknownLineIds.isNotEmpty()) {
            throw BusinessRuleException("Purchase order line does not belong to this purchase order")
        }
        val lines =
            buildPurchaseOrderLines(
                request.lines.map { line ->
                    CreatePurchaseOrderLineRequest(
                        productId = line.productId,
                        accountId = line.accountId,
                        costCenterId = line.costCenterId,
                        quantity = line.quantity,
                        unitCost = line.unitCost,
                        description = line.description,
                    )
                },
                requestedLineIds,
                vendor,
                organizationId,
                existingLines,
            )

        po.apply {
            vendorId = vendor.id
            vendorName = vendor.name
            warehouseId = warehouse.id
            orderDate = request.orderDate
            expectedDate = request.expectedDate
            referenceNumber = request.referenceNumber
            this.currencyCode = currencyCode
            totalAmount = lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.lineTotal) }
            val retainedLineIds = lines.map { it.id }.toSet()
            this.lines.removeIf { it.id !in retainedLineIds }
            val newLines = lines.filterNot { requestedLine -> this.lines.any { it.id == requestedLine.id } }
            this.lines.addAll(newLines)
            lines.forEach { it.purchaseOrder = this }
        }
        val updated = purchaseOrderRepository.save(po)
        auditPurchaseOrder(updated, AuditAction.PURCHASE_ORDER_UPDATED, oldValue, updatedBy)
        return updated
    }

    fun listPurchaseOrders(
        organizationId: java.util.UUID,
        status: PurchaseOrderStatus? = null,
        vendorId: java.util.UUID? = null,
    ): List<PurchaseOrder> =
        when {
            status != null && vendorId != null ->
                purchaseOrderRepository.findByOrganizationIdAndStatusAndVendorId(organizationId, status, vendorId)
            status != null -> purchaseOrderRepository.findByOrganizationIdAndStatus(organizationId, status)
            vendorId != null -> purchaseOrderRepository.findByOrganizationIdAndVendorId(organizationId, vendorId)
            else -> purchaseOrderRepository.findByOrganizationId(organizationId)
        }

    @Transactional
    fun approvePurchaseOrder(
        id: java.util.UUID,
        organizationId: java.util.UUID,
        approvedBy: java.util.UUID,
    ): PurchaseOrder {
        val po = lockPurchaseOrder(id, organizationId)
        if (po.status != PurchaseOrderStatus.DRAFT) {
            throw BusinessRuleException("Only draft purchase orders can be approved")
        }
        val oldValue = po.toAuditSnapshot()
        po.status = PurchaseOrderStatus.APPROVED
        po.approvedAt = LocalDateTime.now(ZoneOffset.UTC)
        po.approvedBy = approvedBy

        // Encumber budget
        val vendor = vendorService.getVendor(po.vendorId, organizationId)
        val encumbranceAccountId = getEncumbranceAccountId(organizationId)

        val jeLines =
            po.lines.flatMap { line ->
                val expenseAccount = resolveStoredLinePurchaseAccount(line, vendor, organizationId)
                listOf(
                    com.aquinofroilan.tessera.domain.finance.dto.JournalEntryLineRequest(
                        accountId = expenseAccount,
                        costCenterId = line.costCenterId,
                        debit = line.lineTotal,
                        description = "Encumbrance for PO-${po.poNumber} line ${line.lineNumber}",
                    ),
                    com.aquinofroilan.tessera.domain.finance.dto.JournalEntryLineRequest(
                        accountId = encumbranceAccountId,
                        credit = line.lineTotal,
                        description = "Encumbrance reserve for PO-${po.poNumber} line ${line.lineNumber}",
                    ),
                )
            }

        val request =
            com.aquinofroilan.tessera.domain.finance.dto.CreateJournalEntryRequest(
                date = LocalDate.now(ZoneOffset.UTC),
                description = "Encumbrance for PO-${po.poNumber}",
                type = com.aquinofroilan.tessera.domain.finance.model.JournalEntryType.ENCUMBRANCE,
                lines = jeLines,
                sourceReference = "PO-ENC-${po.id}",
            )
        val je = journalEntryService.createJournalEntry(request, organizationId, approvedBy)
        journalEntryService.postJournalEntry(je.id, organizationId)

        val approved = purchaseOrderRepository.save(po)
        auditPurchaseOrder(approved, AuditAction.PURCHASE_ORDER_APPROVED, oldValue, approvedBy)
        return approved
    }

    @Transactional(readOnly = true)
    fun getReceiptExpiry(
        id: java.util.UUID,
        lineId: java.util.UUID,
        lotNumber: String,
        organizationId: java.util.UUID,
    ): LocalDate? {
        val line =
            getPurchaseOrder(id, organizationId).lines.find { it.id == lineId }
                ?: throw ResourceNotFoundException("Purchase order line not found")
        return productLots.findByOrganizationIdAndProductIdAndLotNumber(organizationId, line.productId, lotNumber.trim())?.expiryDate
    }

    @Transactional
    fun receivePurchaseOrder(
        id: java.util.UUID,
        request: ReceivePurchaseOrderRequest?,
        organizationId: java.util.UUID,
        userId: java.util.UUID,
    ): PurchaseOrder {
        val po = lockPurchaseOrder(id, organizationId)
        if (po.status != PurchaseOrderStatus.APPROVED && po.status != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw BusinessRuleException("Only approved or partially received purchase orders can be received")
        }
        val oldValue = po.toAuditSnapshot()

        val byId = po.lines.associateBy { it.id }
        val receiptLines = request?.lines.orEmpty().associateBy { it.lineId }
        if (receiptLines.size != request?.lines.orEmpty().size) {
            throw BusinessRuleException("Receive each purchase order line once per receipt. Use separate receipts for different lots.")
        }
        val requested =
            if (receiptLines.isEmpty()) {
                po.lines
                    .associate { it.id to it.quantity.subtract(it.receivedQuantity) }
                    .filterValues { it.signum() > 0 }
            } else {
                receiptLines.mapValues { it.value.quantity ?: throw BusinessRuleException("Quantity is required") }
            }
        requested.keys.forEach { if (it !in byId) throw BusinessRuleException("Unknown purchase order line '$it'") }
        if (requested.isEmpty()) {
            throw BusinessRuleException("Nothing left to receive on this purchase order")
        }

        val updatedLines =
            po.lines.map { line ->
                val qty = requested[line.id] ?: return@map line
                if (qty.signum() <= 0) throw BusinessRuleException("Receive quantity must be positive")
                val remaining = line.quantity.subtract(line.receivedQuantity)
                if (qty > remaining) {
                    throw BusinessRuleException("Cannot receive $qty of '${line.productSku}'; only $remaining remaining")
                }
                val receipt = receiptLines[line.id]
                val lot = receipt?.lotNumber?.trim()?.ifBlank { null }
                val serials = receipt?.serialNumbers?.map { it.trim() }
                if (serials.orEmpty().any { it.isBlank() || it.length > 100 }) {
                    throw BusinessRuleException("Serial numbers must contain 1 to 100 characters")
                }
                if (lot != null && (receipt.expiryDate != null || !serials.isNullOrEmpty()) && lot.length > 100) {
                    throw BusinessRuleException("Lot numbers for serialized or expiry-tracked items cannot exceed 100 characters")
                }
                if (lot != null && receipt.expiryDate != null) {
                    val existing = productLots.findByOrganizationIdAndProductIdAndLotNumber(organizationId, line.productId, lot)
                    if (existing?.expiryDate != null && existing.expiryDate != receipt.expiryDate) {
                        throw BusinessRuleException("Lot '$lot' already has an expiry date of ${existing.expiryDate}")
                    }
                }
                stockMovementService.createMovement(
                    CreateStockMovementRequest(
                        type = StockMovementType.RECEIPT,
                        lotNumber = lot,
                        serialNumbers = serials,
                        expiryDate = receipt?.expiryDate,
                        productId = line.productId,
                        warehouseId = po.warehouseId,
                        quantity = qty,
                        unitCost = line.unitCost,
                        reference = "PO-${po.poNumber}",
                    ),
                    organizationId,
                    userId,
                )
                line.apply { receivedQuantity = line.receivedQuantity.add(qty) }
            }

        val allReceived = updatedLines.all { it.receivedQuantity >= it.quantity }
        po.status = if (allReceived) PurchaseOrderStatus.RECEIVED else PurchaseOrderStatus.PARTIALLY_RECEIVED
        po.receivedAt = LocalDateTime.now(ZoneOffset.UTC)

        // Reverse encumbrance for received amount
        val vendor = vendorService.getVendor(po.vendorId, organizationId)
        val encumbranceAccountId = getEncumbranceAccountId(organizationId)

        val jeLines =
            updatedLines
                .mapNotNull { line ->
                    val qty = requested[line.id] ?: return@mapNotNull null
                    val encumbranceReliefAmount = qty.multiply(line.unitCost)
                    val expenseAccount = resolveStoredLinePurchaseAccount(line, vendor, organizationId)
                    listOf(
                        com.aquinofroilan.tessera.domain.finance.dto.JournalEntryLineRequest(
                            accountId = encumbranceAccountId,
                            debit = encumbranceReliefAmount,
                            description = "Relieve encumbrance reserve for PO-${po.poNumber} line ${line.lineNumber}",
                        ),
                        com.aquinofroilan.tessera.domain.finance.dto.JournalEntryLineRequest(
                            accountId = expenseAccount,
                            costCenterId = line.costCenterId,
                            credit = encumbranceReliefAmount,
                            description = "Relieve encumbrance for PO-${po.poNumber} line ${line.lineNumber}",
                        ),
                    )
                }.flatten()

        if (jeLines.isNotEmpty()) {
            val requestEncumbrance =
                com.aquinofroilan.tessera.domain.finance.dto.CreateJournalEntryRequest(
                    date = LocalDate.now(ZoneOffset.UTC),
                    description = "Relieve encumbrance for PO-${po.poNumber} receipt",
                    type = com.aquinofroilan.tessera.domain.finance.model.JournalEntryType.ENCUMBRANCE,
                    lines = jeLines,
                    sourceReference = "PO-ENC-RELIEF-${po.id}-${po.receivedAt?.toEpochSecond(ZoneOffset.UTC)}",
                )
            val je = journalEntryService.createJournalEntry(requestEncumbrance, organizationId, userId)
            journalEntryService.postJournalEntry(je.id, organizationId)
        }

        val received = purchaseOrderRepository.save(po)
        auditPurchaseOrder(received, AuditAction.PURCHASE_ORDER_RECEIVED, oldValue, userId)
        return received
    }

    @Transactional
    fun generateBill(
        id: java.util.UUID,
        request: GenerateBillRequest?,
        organizationId: java.util.UUID,
        createdBy: java.util.UUID,
    ): Bill {
        val po = lockPurchaseOrder(id, organizationId)
        if (po.status != PurchaseOrderStatus.PARTIALLY_RECEIVED && po.status != PurchaseOrderStatus.RECEIVED) {
            throw BusinessRuleException("Purchase order must have received goods before billing")
        }
        val oldValue = po.toAuditSnapshot()

        val byId = po.lines.associateBy { it.id }
        val requested =
            if (request?.lines.isNullOrEmpty()) {
                po.lines
                    .associate { it.id to (it.receivedQuantity.subtract(it.billedQuantity) to null as BigDecimal?) }
                    .filterValues { it.first.signum() > 0 }
            } else {
                request.lines.associate {
                    it.lineId to ((it.quantity ?: throw BusinessRuleException("Quantity is required")) to it.unitCost)
                }
            }
        requested.keys.forEach { if (it !in byId) throw BusinessRuleException("Unknown purchase order line '$it'") }
        if (requested.isEmpty()) {
            throw BusinessRuleException("Nothing left to bill on this purchase order")
        }

        val vendor = vendorService.getVendor(po.vendorId, organizationId)
        val billLines = mutableListOf<BillLineRequest>()
        val updatedLines =
            po.lines.map { line ->
                val entry = requested[line.id] ?: return@map line
                val (qty, overrideCost) = entry
                if (qty.signum() <= 0) throw BusinessRuleException("Bill quantity must be positive")
                val billable = line.receivedQuantity.subtract(line.billedQuantity)
                if (qty > billable) {
                    throw BusinessRuleException(
                        "Cannot bill $qty of '${line.productSku}'; only $billable received and unbilled",
                    )
                }
                val unitCost = overrideCost ?: line.unitCost
                validatePriceWithinTolerance(line, unitCost)
                val product = productService.getProduct(line.productId, organizationId)
                billLines.add(
                    BillLineRequest(
                        accountId = resolveStoredLinePurchaseAccount(line, vendor, organizationId, product),
                        amount = qty.multiply(unitCost),
                        description = "${line.productSku} - ${line.productName}",
                        taxGroupId = product.taxGroupId,
                        purchaseOrderLineId = line.id,
                    ),
                )
                line.apply { billedQuantity = line.billedQuantity.add(qty) }
            }

        val today = LocalDate.now(ZoneOffset.UTC)
        val bill =
            billService.createBill(
                CreateBillRequest(
                    vendorId = po.vendorId,
                    date = today,
                    dueDate = today.plusDays(DEFAULT_BILL_TERM_DAYS),
                    referenceNumber = "PO-${po.poNumber}",
                    supplierInvoiceNumber = request?.supplierInvoiceNumber,
                    currencyCode = po.currencyCode,
                    lines = billLines,
                ),
                organizationId,
                createdBy,
            )
        val updated = purchaseOrderRepository.save(po)
        auditPurchaseOrder(
            purchaseOrder = updated,
            action = AuditAction.PURCHASE_ORDER_BILL_GENERATED,
            oldValue = oldValue,
            actorId = createdBy,
            additionalNewValue = mapOf("billId" to bill.id, "billNumber" to bill.billNumber),
        )
        return bill
    }

    /**
     * Three-way match preview: compares a vendor-supplied bill against the PO and
     * its receipts without creating anything. Flags over-billed quantities and
     * unit-cost variances beyond tolerance.
     */
    fun previewBillMatch(
        id: java.util.UUID,
        request: BillMatchRequest,
        organizationId: java.util.UUID,
    ): BillMatchResult {
        val po = getPurchaseOrder(id, organizationId)
        val byId = po.lines.associateBy { it.id }
        val results =
            request.lines.map { reqLine ->
                val line =
                    byId[reqLine.lineId]
                        ?: throw BusinessRuleException("Unknown purchase order line '${reqLine.lineId}'")
                val vendorQty = reqLine.quantity ?: throw BusinessRuleException("Quantity is required")
                val vendorCost = reqLine.unitCost ?: throw BusinessRuleException("Unit cost is required")
                val billable = line.receivedQuantity.subtract(line.billedQuantity)
                val status =
                    when {
                        vendorQty > billable -> MatchStatus.OVER_BILLED
                        priceVariance(line.unitCost, vendorCost) > PRICE_TOLERANCE -> MatchStatus.PRICE_VARIANCE
                        else -> MatchStatus.MATCHED
                    }
                BillMatchLineResult(
                    lineId = line.id,
                    productSku = line.productSku,
                    orderedQuantity = line.quantity,
                    receivedQuantity = line.receivedQuantity,
                    billedQuantity = line.billedQuantity,
                    billableQuantity = billable,
                    poUnitCost = line.unitCost,
                    vendorUnitCost = vendorCost,
                    vendorQuantity = vendorQty,
                    status = status,
                )
            }
        return BillMatchResult(
            purchaseOrderId = po.id,
            poNumber = po.poNumber,
            matched = results.all { it.status == MatchStatus.MATCHED },
            lines = results,
        )
    }

    private fun priceVariance(
        poCost: BigDecimal,
        vendorCost: BigDecimal,
    ): BigDecimal {
        if (poCost.signum() <= 0) return BigDecimal.ZERO
        return vendorCost.subtract(poCost).abs().divide(poCost, 6, RoundingMode.HALF_UP)
    }

    private fun buildPurchaseOrderLines(
        requests: List<CreatePurchaseOrderLineRequest>,
        lineIds: List<java.util.UUID?>,
        vendor: Vendor,
        organizationId: java.util.UUID,
        existingLines: Map<java.util.UUID, PurchaseOrderLine> = emptyMap(),
    ): MutableList<PurchaseOrderLine> =
        requests
            .mapIndexed { index, lineRequest ->
                val quantity = lineRequest.quantity ?: throw BusinessRuleException("Quantity is required")
                val unitCost = lineRequest.unitCost ?: throw BusinessRuleException("Unit cost is required")
                if (quantity.signum() <= 0) {
                    throw BusinessRuleException("Line quantity must be positive")
                }
                if (unitCost.signum() < 0) {
                    throw BusinessRuleException("Line unit cost must not be negative")
                }
                val product = productService.getProduct(lineRequest.productId, organizationId)
                if (!product.isActive) {
                    throw BusinessRuleException("Product '${product.sku}' is inactive")
                }
                val line =
                    lineIds[index]?.let(existingLines::get)
                        ?: PurchaseOrderLine(
                            productId = product.id,
                            productSku = product.sku,
                            productName = product.name,
                            quantity = quantity,
                            unitCost = unitCost,
                            lineTotal = quantity.multiply(unitCost),
                        )
                line.apply {
                    lineNumber = index + 1
                    productId = product.id
                    productSku = product.sku
                    productName = product.name
                    accountId = resolveLinePurchaseAccount(lineRequest.accountId, product, vendor, organizationId)
                    costCenterId = lineRequest.costCenterId
                    this.quantity = quantity
                    this.unitCost = unitCost
                    lineTotal = quantity.multiply(unitCost)
                    description = lineRequest.description
                }
            }.toMutableList()

    private fun resolveLinePurchaseAccount(
        requestedAccountId: java.util.UUID?,
        product: Product?,
        vendor: Vendor,
        organizationId: java.util.UUID,
    ): java.util.UUID {
        val accountId =
            requestedAccountId ?: product?.defaultPurchaseAccountId ?: vendor.defaultExpenseAccountId
                ?: throw BusinessRuleException(
                    "Purchase account is required on the PO line, product, or vendor default",
                )
        val account =
            accountRepository.findById(accountId).orElseThrow {
                BusinessRuleException("Purchase account '$accountId' not found")
            }
        if (account.organizationId != organizationId) {
            throw BusinessRuleException("Purchase account '$accountId' does not belong to this organization")
        }
        if (!account.isActive) {
            throw BusinessRuleException("Purchase account '${account.code}' is inactive")
        }
        if (account.type != AccountType.ASSET && account.type != AccountType.EXPENSE) {
            throw BusinessRuleException("PO line account must be an asset or expense account")
        }
        return account.id
    }

    private fun resolveStoredLinePurchaseAccount(
        line: PurchaseOrderLine,
        vendor: Vendor,
        organizationId: java.util.UUID,
        product: Product? = null,
    ): java.util.UUID {
        val purchaseProduct = if (line.accountId == null) product ?: productService.getProduct(line.productId, organizationId) else null
        return resolveLinePurchaseAccount(line.accountId, purchaseProduct, vendor, organizationId)
            .also { line.accountId = it }
    }

    private fun getEncumbranceAccountId(organizationId: java.util.UUID): java.util.UUID {
        val account =
            accountRepository
                .findByOrganizationIdAndCode(organizationId, ENCUMBRANCE_ACCOUNT_CODE)
                .orElseThrow {
                    BusinessRuleException("Encumbrance account $ENCUMBRANCE_ACCOUNT_CODE not found")
                }
        if (!account.isActive || account.type != AccountType.LIABILITY) {
            throw BusinessRuleException("Encumbrance account $ENCUMBRANCE_ACCOUNT_CODE must be an active liability account")
        }
        return account.id
    }

    private fun validatePriceWithinTolerance(
        line: PurchaseOrderLine,
        unitCost: BigDecimal,
    ) {
        if (line.unitCost.signum() <= 0) return
        if (priceVariance(line.unitCost, unitCost) > PRICE_TOLERANCE) {
            throw BusinessRuleException(
                "Billed unit cost $unitCost for '${line.productSku}' exceeds PO cost ${line.unitCost} beyond tolerance",
            )
        }
    }

    @Transactional
    fun closePurchaseOrder(
        id: java.util.UUID,
        organizationId: java.util.UUID,
        closedBy: java.util.UUID,
    ): PurchaseOrder {
        val po = lockPurchaseOrder(id, organizationId)
        if (po.status != PurchaseOrderStatus.RECEIVED || po.lines.any { it.receivedQuantity.compareTo(it.quantity) != 0 }) {
            throw BusinessRuleException("Only fully received purchase orders can be closed")
        }
        if (po.billingStatus != PurchaseOrderBillingStatus.FULLY_BILLED) {
            throw BusinessRuleException("Bill all received quantities before closing this purchase order")
        }
        val oldValue = po.toAuditSnapshot()
        po.status = PurchaseOrderStatus.CLOSED
        val closed = purchaseOrderRepository.save(po)
        auditPurchaseOrder(closed, AuditAction.PURCHASE_ORDER_CLOSED, oldValue, closedBy)
        return closed
    }

    @Transactional
    fun cancelPurchaseOrder(
        id: java.util.UUID,
        organizationId: java.util.UUID,
        userId: java.util.UUID,
    ): PurchaseOrder {
        val po = lockPurchaseOrder(id, organizationId)
        if (po.status != PurchaseOrderStatus.DRAFT && po.status != PurchaseOrderStatus.APPROVED) {
            throw BusinessRuleException("Only draft or approved purchase orders can be cancelled")
        }
        if (po.receivedAt != null || po.lines.any { it.receivedQuantity.signum() != 0 || it.billedQuantity.signum() != 0 }) {
            throw BusinessRuleException("Cannot cancel a purchase order with receipts or billed quantities")
        }
        val oldValue = po.toAuditSnapshot()
        if (po.status == PurchaseOrderStatus.APPROVED) {
            journalEntryService.releasePurchaseOrderEncumbrance(po.id, organizationId, userId)
        }
        po.status = PurchaseOrderStatus.CANCELLED
        po.cancelledAt = LocalDateTime.now(ZoneOffset.UTC)
        val cancelled = purchaseOrderRepository.save(po)
        auditPurchaseOrder(cancelled, AuditAction.PURCHASE_ORDER_CANCELLED, oldValue, userId)
        return cancelled
    }

    private fun auditPurchaseOrder(
        purchaseOrder: PurchaseOrder,
        action: AuditAction,
        oldValue: Any?,
        actorId: java.util.UUID,
        additionalNewValue: Map<String, Any?> = emptyMap(),
    ) {
        val newValue = purchaseOrder.toAuditSnapshot() + additionalNewValue
        auditService.logEvent(
            organizationId = purchaseOrder.organizationId,
            action = action.name,
            category = AuditCategory.PROCUREMENT,
            entityType = "PURCHASE_ORDER",
            entityId = purchaseOrder.id.toString(),
            oldValue = oldValue,
            newValue = newValue,
            actorId = actorId,
        )
    }

    private fun PurchaseOrder.toAuditSnapshot(): Map<String, Any?> =
        mapOf(
            "id" to id,
            "poNumber" to poNumber,
            "vendorId" to vendorId,
            "vendorName" to vendorName,
            "warehouseId" to warehouseId,
            "orderDate" to orderDate,
            "expectedDate" to expectedDate,
            "referenceNumber" to referenceNumber,
            "organizationId" to organizationId,
            "status" to status,
            "currencyCode" to currencyCode,
            "totalAmount" to totalAmount,
            "createdBy" to createdBy,
            "approvedBy" to approvedBy,
            "approvedAt" to approvedAt,
            "receivedAt" to receivedAt,
            "cancelledAt" to cancelledAt,
            "createdAt" to createdAt,
            "updatedAt" to updatedAt,
            "lines" to
                lines.map { line ->
                    mapOf(
                        "id" to line.id,
                        "lineNumber" to line.lineNumber,
                        "productId" to line.productId,
                        "productSku" to line.productSku,
                        "productName" to line.productName,
                        "accountId" to line.accountId,
                        "costCenterId" to line.costCenterId,
                        "quantity" to line.quantity,
                        "unitCost" to line.unitCost,
                        "lineTotal" to line.lineTotal,
                        "receivedQuantity" to line.receivedQuantity,
                        "billedQuantity" to line.billedQuantity,
                        "description" to line.description,
                    )
                },
        )

    private fun saveWithRetry(
        organizationId: java.util.UUID,
        maxRetries: Int = 3,
        build: (String) -> PurchaseOrder,
    ): PurchaseOrder {
        repeat(maxRetries) { attempt ->
            val count = purchaseOrderRepository.countByOrganizationId(organizationId)
            val number = "PO-${(count + 1).toString().padStart(4, '0')}"
            try {
                return purchaseOrderRepository.save(build(number))
            } catch (e: DuplicateKeyException) {
                if (attempt == maxRetries - 1) {
                    throw IllegalStateException("Failed to generate unique PO number: $number", e)
                }
            }
        }
        throw IllegalStateException("Failed to generate unique PO number")
    }

    private fun getOrganizationBaseCurrency(organizationId: java.util.UUID): String =
        organizationRepository
            .findById(organizationId)
            .orElseThrow {
                ResourceNotFoundException("Organization not found")
            }.baseCurrency

    private companion object {
        const val ENCUMBRANCE_ACCOUNT_CODE = "2160"
        const val DEFAULT_BILL_TERM_DAYS = 30L
        val PRICE_TOLERANCE: BigDecimal = BigDecimal("0.05")
    }
}
