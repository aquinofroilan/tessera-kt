package com.aquinofroilan.tessera.domain.finance.dto

import com.aquinofroilan.tessera.domain.finance.model.PaymentMethod
import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate

class BillLineRequest(
    @field:NotNull(message = "Account ID is required")
    val accountId: java.util.UUID,
    @field:Positive(message = "Amount must be positive")
    val amount: BigDecimal,
    val description: String? = null,
    @get:JsonIgnore
    val purchaseOrderLineId: java.util.UUID? = null,
) {
    @get:JsonIgnore
    var hasTaxGroupId: Boolean = false
        private set

    var taxGroupId: java.util.UUID? = null
        set(value) {
            field = value
            hasTaxGroupId = true
        }
}

class CreateBillRequest(
    @field:NotNull(message = "Vendor ID is required")
    val vendorId: java.util.UUID,
    val date: LocalDate,
    val dueDate: LocalDate,
    val referenceNumber: String? = null,
    val currencyCode: String? = null,
    @field:NotEmpty(message = "At least one line item is required")
    @field:Valid
    val lines: List<BillLineRequest>,
    @field:Size(max = 255)
    val supplierInvoiceNumber: String? = null,
) {
    @get:JsonIgnore
    var hasTaxGroupId: Boolean = false
        private set

    var taxGroupId: java.util.UUID? = null
        set(value) {
            field = value
            hasTaxGroupId = true
        }
}

data class UpdateSupplierInvoiceNumberRequest(
    @param:JsonProperty(value = "supplierInvoiceNumber", required = true)
    @field:Size(max = 255)
    val supplierInvoiceNumber: String?,
)

data class UpdateBillTaxGroupRequest(
    @param:JsonProperty(value = "taxGroupId", required = true)
    val taxGroupId: java.util.UUID?,
)

data class BillLineTaxGroupUpdate(
    val lineId: java.util.UUID,
    @param:JsonProperty(value = "taxGroupId", required = true)
    val taxGroupId: java.util.UUID?,
)

data class UpdateBillLineTaxGroupsRequest(
    @field:NotEmpty
    val lines: List<@Valid BillLineTaxGroupUpdate>,
)

data class VoidBillRequest(
    @field:NotBlank(message = "Void reason is required")
    val reason: String,
)

data class RecordPaymentRequest(
    val paymentDate: LocalDate,
    @field:Positive(message = "Payment amount must be positive")
    val amount: BigDecimal,
    val paymentMethod: PaymentMethod,
    val referenceNumber: String? = null,
    val fundingAccountId: java.util.UUID? = null,
)

data class BillFundingAccountResponse(
    val id: java.util.UUID,
    val code: String,
    val name: String,
)

data class BillLineResponse(
    val id: java.util.UUID,
    val lineNumber: Int,
    val taxGroupId: java.util.UUID?,
    val taxAmount: BigDecimal?,
    val purchaseOrderLineId: java.util.UUID?,
    val accountId: java.util.UUID,
    val accountCode: String,
    val accountName: String,
    val amount: BigDecimal,
    val description: String?,
)

data class BillResponse(
    val id: java.util.UUID,
    val billNumber: String,
    val vendorId: java.util.UUID,
    val vendorName: String,
    val date: String,
    val dueDate: String,
    val referenceNumber: String?,
    val taxGroupId: java.util.UUID?,
    val organizationId: java.util.UUID,
    val status: String,
    val lines: List<BillLineResponse>,
    val totalAmount: BigDecimal,
    val taxAmount: BigDecimal,
    val amountPaid: BigDecimal,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val baseCurrencyAmount: BigDecimal,
    val baseCurrencyTaxAmount: BigDecimal,
    val baseCurrencyAmountPaid: BigDecimal,
    val journalEntryId: java.util.UUID?,
    val createdBy: java.util.UUID,
    val approvedAt: String?,
    val approvedBy: java.util.UUID?,
    val paidAt: String?,
    val voidedAt: String?,
    val voidedBy: java.util.UUID?,
    val voidReason: String?,
    val createdAt: String?,
    val updatedAt: String?,
    val supplierInvoiceNumber: String? = null,
)

data class BillSummaryResponse(
    val id: java.util.UUID,
    val billNumber: String,
    val vendorName: String,
    val date: String,
    val dueDate: String,
    val status: String,
    val totalAmount: BigDecimal,
    val taxAmount: BigDecimal,
    val amountPaid: BigDecimal,
    val currencyCode: String,
    val supplierInvoiceNumber: String? = null,
)

data class BillPaymentResponse(
    val id: java.util.UUID,
    val billId: java.util.UUID,
    val paymentDate: String,
    val amount: BigDecimal,
    val baseCurrencyAmount: BigDecimal,
    val exchangeRate: BigDecimal,
    val paymentMethod: String,
    val referenceNumber: String?,
    val journalEntryId: java.util.UUID?,
    val createdBy: java.util.UUID,
    val createdAt: String?,
    val fundingAccountId: java.util.UUID? = null,
)

data class AgingBucket(
    val current: BigDecimal,
    val days1to30: BigDecimal,
    val days31to60: BigDecimal,
    val days61to90: BigDecimal,
    val days90plus: BigDecimal,
    val total: BigDecimal,
)

data class VendorAgingResponse(
    val vendorId: java.util.UUID,
    val vendorName: String,
    val aging: AgingBucket,
)

data class ApAgingReportResponse(
    val asOfDate: String,
    val vendors: List<VendorAgingResponse>,
    val totals: AgingBucket,
)
