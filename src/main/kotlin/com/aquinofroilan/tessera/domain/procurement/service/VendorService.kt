package com.aquinofroilan.tessera.domain.procurement.service

import com.aquinofroilan.tessera.domain.finance.model.AccountType
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.finance.service.CurrencyService
import com.aquinofroilan.tessera.domain.procurement.dto.CreateVendorRequest
import com.aquinofroilan.tessera.domain.procurement.dto.UpdateVendorRequest
import com.aquinofroilan.tessera.domain.procurement.model.Vendor
import com.aquinofroilan.tessera.domain.procurement.model.VendorStatus
import com.aquinofroilan.tessera.domain.procurement.repository.VendorRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import com.aquinofroilan.tessera.util.CurrencyCodeNormalizer
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class VendorService(
    private val vendorRepository: VendorRepository,
    private val currencyService: CurrencyService,
    private val accountRepository: AccountRepository,
) {
    @Transactional
    fun createVendor(
        request: CreateVendorRequest,
        organizationId: java.util.UUID,
    ): Vendor {
        request.defaultExpenseAccountId?.let { validateDefaultExpenseAccount(it, organizationId) }
        val vendor =
            Vendor(
                name = request.name,
                contactName = request.contactName,
                contactEmail = request.contactEmail,
                contactPhone = request.contactPhone,
                paymentTermDays = request.paymentTermDays,
                defaultExpenseAccountId = request.defaultExpenseAccountId,
                organizationId = organizationId,
                status = request.status,
                currencyCode = validateCurrencyCode(request.currencyCode),
                taxId = request.taxId,
                billingStreet = request.billingStreet,
                billingCity = request.billingCity,
                billingCountry = request.billingCountry,
                billingPostalCode = request.billingPostalCode,
                paymentMethod = request.paymentMethod,
                bankName = request.bankName,
                bankAccountName = request.bankAccountName,
                bankAccountNumber = request.bankAccountNumber,
                bankIban = request.bankIban,
                bankSwiftBic = request.bankSwiftBic,
            )

        return try {
            vendorRepository.save(vendor)
        } catch (e: DuplicateKeyException) {
            throw BusinessRuleException(
                "Vendor '${request.name}' already exists in this organization",
                e,
            )
        }
    }

    fun getVendor(
        vendorId: java.util.UUID,
        organizationId: java.util.UUID,
    ): Vendor {
        val vendor =
            vendorRepository.findById(vendorId).orElseThrow {
                ResourceNotFoundException("Vendor not found")
            }
        if (vendor.organizationId != organizationId) {
            throw ResourceNotFoundException("Vendor not found")
        }
        return vendor
    }

    fun listVendors(organizationId: java.util.UUID): List<Vendor> =
        vendorRepository.findByOrganizationIdAndStatus(organizationId, VendorStatus.ACTIVE)

    @Transactional
    fun updateVendor(
        vendorId: java.util.UUID,
        request: UpdateVendorRequest,
        organizationId: java.util.UUID,
    ): Vendor {
        val vendor = getVendor(vendorId, organizationId)

        if (vendor.status == VendorStatus.INACTIVE && request.status == null) {
            throw BusinessRuleException("Cannot update inactive vendor")
        }
        if (vendor.status == VendorStatus.BLOCKED && request.status == null) {
            throw BusinessRuleException("Cannot update blocked vendor")
        }

        if (request.name != null && request.name.isBlank()) {
            throw BusinessRuleException("Vendor name cannot be blank")
        }
        request.defaultExpenseAccountId?.let { validateDefaultExpenseAccount(it, organizationId) }

        vendor.apply {
            name = request.name ?: vendor.name
            contactName = request.contactName ?: vendor.contactName
            contactEmail = request.contactEmail ?: vendor.contactEmail
            contactPhone = request.contactPhone ?: vendor.contactPhone
            paymentTermDays = request.paymentTermDays ?: vendor.paymentTermDays
            defaultExpenseAccountId = request.defaultExpenseAccountId ?: vendor.defaultExpenseAccountId
            status = request.status ?: vendor.status
            currencyCode = validateCurrencyCode(request.currencyCode) ?: vendor.currencyCode
            taxId = request.taxId ?: vendor.taxId
            billingStreet = request.billingStreet ?: vendor.billingStreet
            billingCity = request.billingCity ?: vendor.billingCity
            billingCountry = request.billingCountry ?: vendor.billingCountry
            billingPostalCode = request.billingPostalCode ?: vendor.billingPostalCode
            paymentMethod = request.paymentMethod ?: vendor.paymentMethod
            bankName = request.bankName ?: vendor.bankName
            bankAccountName = request.bankAccountName ?: vendor.bankAccountName
            bankAccountNumber = request.bankAccountNumber ?: vendor.bankAccountNumber
            bankIban = request.bankIban ?: vendor.bankIban
            bankSwiftBic = request.bankSwiftBic ?: vendor.bankSwiftBic
        }
        return try {
            vendorRepository.save(vendor)
        } catch (e: DuplicateKeyException) {
            throw BusinessRuleException(
                "Vendor '${vendor.name}' already exists in this organization",
                e,
            )
        }
    }

    @Transactional
    fun deleteVendor(
        vendorId: java.util.UUID,
        organizationId: java.util.UUID,
    ): Vendor {
        val vendor = getVendor(vendorId, organizationId)

        if (vendor.status == VendorStatus.INACTIVE) {
            throw BusinessRuleException("Vendor is already inactive")
        }

        vendor.status = VendorStatus.INACTIVE
        return vendorRepository.save(vendor)
    }

    private fun validateCurrencyCode(currencyCode: String?): String? =
        currencyCode
            ?.let(CurrencyCodeNormalizer::normalize)
            ?.also { currencyService.getCurrency(it) }

    private fun validateDefaultExpenseAccount(
        accountId: java.util.UUID,
        organizationId: java.util.UUID,
    ) {
        val account =
            accountRepository.findById(accountId).orElseThrow {
                ResourceNotFoundException("Default expense account not found")
            }
        if (account.organizationId != organizationId) {
            throw ResourceNotFoundException("Default expense account not found")
        }
        if (!account.isActive) {
            throw BusinessRuleException("Default expense account '${account.code}' is inactive")
        }
        if (account.type != AccountType.ASSET && account.type != AccountType.EXPENSE) {
            throw BusinessRuleException("Default expense account must be an asset or expense account")
        }
    }
}
