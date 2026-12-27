package com.aquinofroilan.tessera.domain.procurement.dto

import com.aquinofroilan.tessera.domain.procurement.model.VendorPaymentMethod
import com.aquinofroilan.tessera.domain.procurement.model.VendorStatus
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class CreateVendorRequest(
    @field:NotBlank(message = "Vendor name is required")
    val name: String,
    val contactName: String? = null,
    @field:Email(message = "Invalid email format")
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    @field:Min(value = 0, message = "Payment term days must be zero or positive")
    val paymentTermDays: Int = 30,
    val defaultExpenseAccountId: java.util.UUID? = null,
    val status: VendorStatus = VendorStatus.ACTIVE,
    @field:Pattern(regexp = "^\\s*[A-Za-z]{3}\\s*$", message = "Currency code must be a 3-letter ISO code")
    val currencyCode: String? = null,
    @field:Size(max = 64)
    val taxId: String? = null,
    @field:Size(max = 255)
    val billingStreet: String? = null,
    @field:Size(max = 128)
    val billingCity: String? = null,
    @field:Size(max = 128)
    val billingCountry: String? = null,
    @field:Size(max = 32)
    val billingPostalCode: String? = null,
    val paymentMethod: VendorPaymentMethod? = null,
    @field:Size(max = 128)
    val bankName: String? = null,
    @field:Size(max = 255)
    val bankAccountName: String? = null,
    @field:Size(max = 64)
    val bankAccountNumber: String? = null,
    @field:Size(max = 34)
    val bankIban: String? = null,
    @field:Size(max = 11)
    val bankSwiftBic: String? = null,
)

data class UpdateVendorRequest(
    val name: String? = null,
    val contactName: String? = null,
    @field:Email(message = "Invalid email format")
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    @field:Min(value = 0, message = "Payment term days must be zero or positive")
    val paymentTermDays: Int? = null,
    val defaultExpenseAccountId: java.util.UUID? = null,
    val status: VendorStatus? = null,
    @field:Pattern(regexp = "^\\s*[A-Za-z]{3}\\s*$", message = "Currency code must be a 3-letter ISO code")
    val currencyCode: String? = null,
    @field:Size(max = 64)
    val taxId: String? = null,
    @field:Size(max = 255)
    val billingStreet: String? = null,
    @field:Size(max = 128)
    val billingCity: String? = null,
    @field:Size(max = 128)
    val billingCountry: String? = null,
    @field:Size(max = 32)
    val billingPostalCode: String? = null,
    val paymentMethod: VendorPaymentMethod? = null,
    @field:Size(max = 128)
    val bankName: String? = null,
    @field:Size(max = 255)
    val bankAccountName: String? = null,
    @field:Size(max = 64)
    val bankAccountNumber: String? = null,
    @field:Size(max = 34)
    val bankIban: String? = null,
    @field:Size(max = 11)
    val bankSwiftBic: String? = null,
)

data class VendorResponse(
    val id: java.util.UUID,
    val name: String,
    val contactName: String?,
    val contactEmail: String?,
    val contactPhone: String?,
    val paymentTermDays: Int,
    val defaultExpenseAccountId: java.util.UUID?,
    val organizationId: java.util.UUID,
    val status: VendorStatus,
    val currencyCode: String?,
    val taxId: String?,
    val billingStreet: String?,
    val billingCity: String?,
    val billingCountry: String?,
    val billingPostalCode: String?,
    val paymentMethod: VendorPaymentMethod?,
    val bankName: String?,
    val bankAccountName: String?,
    val bankAccountNumber: String?,
    val bankIban: String?,
    val bankSwiftBic: String?,
    val createdAt: String?,
    val updatedAt: String?,
)
