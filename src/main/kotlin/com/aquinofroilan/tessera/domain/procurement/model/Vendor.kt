package com.aquinofroilan.tessera.domain.procurement.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.LocalDateTime
import java.util.UUID

enum class VendorStatus {
    ACTIVE,
    INACTIVE,
    BLOCKED,
}

enum class VendorPaymentMethod {
    BANK_TRANSFER,
    CHECK,
    CARD,
}

@Entity
@Table(name = "vendors")
@EntityListeners(AuditingEntityListener::class)
class Vendor(
    @Id
    @Column(columnDefinition = "uuid")
    var id: java.util.UUID = java.util.UUID.ofEpochMillis(System.currentTimeMillis()),
    var name: String,
    @Column(name = "contact_name")
    var contactName: String? = null,
    @Column(name = "contact_email")
    var contactEmail: String? = null,
    @Column(name = "contact_phone")
    var contactPhone: String? = null,
    @Column(name = "payment_term_days")
    var paymentTermDays: Int = 30,
    @Column(name = "default_expense_account_id", columnDefinition = "uuid")
    var defaultExpenseAccountId: java.util.UUID? = null,
    @Column(name = "organization_id", columnDefinition = "uuid")
    var organizationId: java.util.UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: VendorStatus = VendorStatus.ACTIVE,
    @Column(name = "currency_code", columnDefinition = "char(3)")
    var currencyCode: String? = null,
    @Column(name = "tax_id")
    var taxId: String? = null,
    @Column(name = "billing_street")
    var billingStreet: String? = null,
    @Column(name = "billing_city")
    var billingCity: String? = null,
    @Column(name = "billing_country")
    var billingCountry: String? = null,
    @Column(name = "billing_postal_code")
    var billingPostalCode: String? = null,
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method")
    var paymentMethod: VendorPaymentMethod? = null,
    @Column(name = "bank_name")
    var bankName: String? = null,
    @Column(name = "bank_account_name")
    var bankAccountName: String? = null,
    @Column(name = "bank_account_number")
    var bankAccountNumber: String? = null,
    @Column(name = "bank_iban")
    var bankIban: String? = null,
    @Column(name = "bank_swift_bic")
    var bankSwiftBic: String? = null,
    @CreatedDate
    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null,
    @LastModifiedDate
    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null,
)
