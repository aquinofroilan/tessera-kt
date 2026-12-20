package com.aquinofroilan.tessera.domain.procurement.service

import com.aquinofroilan.tessera.domain.finance.model.Account
import com.aquinofroilan.tessera.domain.finance.model.AccountType
import com.aquinofroilan.tessera.domain.finance.model.Currency
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.finance.service.CurrencyService
import com.aquinofroilan.tessera.domain.procurement.dto.CreateVendorRequest
import com.aquinofroilan.tessera.domain.procurement.dto.UpdateVendorRequest
import com.aquinofroilan.tessera.domain.procurement.model.Vendor
import com.aquinofroilan.tessera.domain.procurement.model.VendorPaymentMethod
import com.aquinofroilan.tessera.domain.procurement.model.VendorStatus
import com.aquinofroilan.tessera.domain.procurement.repository.VendorRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import jakarta.validation.Validation
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import java.util.Optional
import java.util.UUID

class VendorServiceTest {
    private lateinit var vendorService: VendorService
    private lateinit var vendorRepository: VendorRepository
    private lateinit var currencyService: CurrencyService
    private lateinit var accountRepository: AccountRepository

    private val orgId = java.util.UUID.fromString("6c2f6004-070c-3d2d-9893-030d9211c19d")

    @BeforeEach
    fun setup() {
        vendorRepository = mock(VendorRepository::class.java)
        currencyService = mock(CurrencyService::class.java)
        accountRepository = mock(AccountRepository::class.java)
        vendorService = VendorService(vendorRepository, currencyService, accountRepository)
    }

    @Test
    fun `create should save vendor with correct fields`() {
        `when`(vendorRepository.save(any<Vendor>())).thenAnswer { it.arguments[0] }

        val request =
            CreateVendorRequest(
                name = "Acme Corp",
                contactName = "John Doe",
                contactEmail = "john@acme.com",
                paymentTermDays = 45,
            )

        val result = vendorService.createVendor(request, orgId)

        assertThat(result.name).isEqualTo("Acme Corp")
        assertThat(result.contactName).isEqualTo("John Doe")
        assertThat(result.contactEmail).isEqualTo("john@acme.com")
        assertThat(result.paymentTermDays).isEqualTo(45)
        assertThat(result.organizationId).isEqualTo(orgId)
        assertThat(result.status).isEqualTo(VendorStatus.ACTIVE)
    }

    @Test
    fun `create should accept active purchase account from same organization`() {
        val accountId = UUID.fromString("8a53263c-b64b-4daf-a8a0-811e400df3d4")
        `when`(accountRepository.findById(accountId)).thenReturn(Optional.of(createAccount(accountId)))
        `when`(vendorRepository.save(any<Vendor>())).thenAnswer { it.arguments[0] }

        val result =
            vendorService.createVendor(
                CreateVendorRequest(name = "Acme Corp", defaultExpenseAccountId = accountId),
                orgId,
            )

        assertThat(result.defaultExpenseAccountId).isEqualTo(accountId)
    }

    @Test
    fun `create should reject missing default account`() {
        val accountId = UUID.fromString("8a53263c-b64b-4daf-a8a0-811e400df3d4")
        `when`(accountRepository.findById(accountId)).thenReturn(Optional.empty())

        val exception =
            assertThrows<ResourceNotFoundException> {
                vendorService.createVendor(
                    CreateVendorRequest(name = "Acme Corp", defaultExpenseAccountId = accountId),
                    orgId,
                )
            }

        assertThat(exception.message).contains("Default expense account not found")
    }

    @Test
    fun `create should reject default account from another organization`() {
        val accountId = UUID.fromString("8a53263c-b64b-4daf-a8a0-811e400df3d4")
        val account = createAccount(accountId, organizationId = UUID.fromString("fbede99a-0bef-3bf9-ba0b-8d28f050479d"))
        `when`(accountRepository.findById(accountId)).thenReturn(Optional.of(account))

        val exception =
            assertThrows<ResourceNotFoundException> {
                vendorService.createVendor(
                    CreateVendorRequest(name = "Acme Corp", defaultExpenseAccountId = accountId),
                    orgId,
                )
            }

        assertThat(exception.message).contains("Default expense account not found")
    }

    @Test
    fun `create should reject inactive default account`() {
        val accountId = UUID.fromString("8a53263c-b64b-4daf-a8a0-811e400df3d4")
        `when`(accountRepository.findById(accountId)).thenReturn(Optional.of(createAccount(accountId, isActive = false)))

        val exception =
            assertThrows<BusinessRuleException> {
                vendorService.createVendor(
                    CreateVendorRequest(name = "Acme Corp", defaultExpenseAccountId = accountId),
                    orgId,
                )
            }

        assertThat(exception.message).contains("inactive")
    }

    @Test
    fun `create should reject default account with unsupported type`() {
        val accountId = UUID.fromString("8a53263c-b64b-4daf-a8a0-811e400df3d4")
        `when`(accountRepository.findById(accountId))
            .thenReturn(Optional.of(createAccount(accountId, type = AccountType.LIABILITY)))

        val exception =
            assertThrows<BusinessRuleException> {
                vendorService.createVendor(
                    CreateVendorRequest(name = "Acme Corp", defaultExpenseAccountId = accountId),
                    orgId,
                )
            }

        assertThat(exception.message).contains("asset or expense")
    }

    @Test
    fun `create should validate currency and save vendor management fields`() {
        `when`(vendorRepository.save(any<Vendor>())).thenAnswer { it.arguments[0] }
        `when`(currencyService.getCurrency("EUR")).thenReturn(Currency("EUR", "Euro", "EUR", 2))

        val result =
            vendorService.createVendor(
                CreateVendorRequest(
                    name = "Acme Corp",
                    status = VendorStatus.BLOCKED,
                    currencyCode = " eur ",
                    taxId = "TIN-123",
                    billingStreet = "1 Main Street",
                    billingCity = "Manila",
                    billingCountry = "Philippines",
                    billingPostalCode = "1000",
                    paymentMethod = VendorPaymentMethod.BANK_TRANSFER,
                    bankName = "Example Bank",
                    bankAccountName = "Acme Corp",
                    bankAccountNumber = "123456789",
                    bankIban = "PH123456789",
                    bankSwiftBic = "EXAMPLEXXX",
                ),
                orgId,
            )

        assertThat(result.status).isEqualTo(VendorStatus.BLOCKED)
        assertThat(result.currencyCode).isEqualTo("EUR")
        assertThat(result.taxId).isEqualTo("TIN-123")
        assertThat(result.billingStreet).isEqualTo("1 Main Street")
        assertThat(result.billingCity).isEqualTo("Manila")
        assertThat(result.billingCountry).isEqualTo("Philippines")
        assertThat(result.billingPostalCode).isEqualTo("1000")
        assertThat(result.paymentMethod).isEqualTo(VendorPaymentMethod.BANK_TRANSFER)
        assertThat(result.bankName).isEqualTo("Example Bank")
        assertThat(result.bankAccountName).isEqualTo("Acme Corp")
        assertThat(result.bankAccountNumber).isEqualTo("123456789")
        assertThat(result.bankIban).isEqualTo("PH123456789")
        assertThat(result.bankSwiftBic).isEqualTo("EXAMPLEXXX")
        verify(currencyService).getCurrency("EUR")
    }

    @Test
    fun `vendor currency validation accepts surrounding whitespace for normalization`() {
        val validatorFactory = Validation.buildDefaultValidatorFactory()
        val violations =
            try {
                validatorFactory.validator.validate(CreateVendorRequest(name = "Acme Corp", currencyCode = " eur "))
            } finally {
                validatorFactory.close()
            }

        assertThat(violations).isEmpty()
    }

    @Test
    fun `get should return vendor for correct org`() {
        val vendor = createVendor(id = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))
        `when`(vendorRepository.findById(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))).thenReturn(Optional.of(vendor))

        val result = vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)
        assertThat(result.id).isEqualTo(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))
    }

    @Test
    fun `get should throw when vendor belongs to different org`() {
        val vendor = createVendor(orgId = java.util.UUID.fromString("fbede99a-0bef-3bf9-ba0b-8d28f050479d"))
        `when`(vendorRepository.findById(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))).thenReturn(Optional.of(vendor))

        val exception =
            assertThrows<ResourceNotFoundException> {
                vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)
            }
        assertThat(exception.message).contains("Vendor not found")
    }

    @Test
    fun `list should return active vendors`() {
        val vendors = listOf(createVendor(), createVendor(id = java.util.UUID.ofEpochMillis(System.currentTimeMillis())))
        `when`(vendorRepository.findByOrganizationIdAndStatus(orgId, VendorStatus.ACTIVE)).thenReturn(vendors)

        val result = vendorService.listVendors(orgId)
        assertThat(result).hasSize(2)
    }

    @Test
    fun `update should apply partial changes`() {
        val vendor = createVendor()
        `when`(vendorRepository.findById(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))).thenReturn(Optional.of(vendor))
        `when`(vendorRepository.save(any<Vendor>())).thenAnswer { it.arguments[0] }

        val request = UpdateVendorRequest(name = "Updated Corp")
        val result = vendorService.updateVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), request, orgId)

        assertThat(result.name).isEqualTo("Updated Corp")
        assertThat(result.contactName).isEqualTo("John Doe")
    }

    @Test
    fun `update should validate assigned default expense account`() {
        val vendor = createVendor()
        val accountId = UUID.fromString("8a53263c-b64b-4daf-a8a0-811e400df3d4")
        `when`(vendorRepository.findById(vendor.id)).thenReturn(Optional.of(vendor))
        `when`(accountRepository.findById(accountId)).thenReturn(Optional.of(createAccount(accountId)))
        `when`(vendorRepository.save(any<Vendor>())).thenAnswer { it.arguments[0] }

        val result =
            vendorService.updateVendor(
                vendor.id,
                UpdateVendorRequest(defaultExpenseAccountId = accountId),
                orgId,
            )

        assertThat(result.defaultExpenseAccountId).isEqualTo(accountId)
    }

    @Test
    fun `update status can reactivate an inactive vendor`() {
        val vendor = createVendor(status = VendorStatus.INACTIVE)
        `when`(vendorRepository.findById(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))).thenReturn(Optional.of(vendor))
        `when`(vendorRepository.save(any<Vendor>())).thenAnswer { it.arguments[0] }

        val result =
            vendorService.updateVendor(
                java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                UpdateVendorRequest(status = VendorStatus.ACTIVE),
                orgId,
            )

        assertThat(result.status).isEqualTo(VendorStatus.ACTIVE)
    }

    @Test
    fun `update should reject inactive vendor`() {
        val vendor = createVendor(status = VendorStatus.INACTIVE)
        `when`(vendorRepository.findById(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))).thenReturn(Optional.of(vendor))

        val exception =
            assertThrows<BusinessRuleException> {
                vendorService.updateVendor(
                    java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                    UpdateVendorRequest(name = "New"),
                    orgId,
                )
            }
        assertThat(exception.message).contains("inactive")
    }

    @Test
    fun `delete should soft delete vendor`() {
        val vendor = createVendor()
        `when`(vendorRepository.findById(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))).thenReturn(Optional.of(vendor))
        `when`(vendorRepository.save(any<Vendor>())).thenAnswer { it.arguments[0] }

        val result = vendorService.deleteVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)

        assertThat(result.status).isEqualTo(VendorStatus.INACTIVE)
        val captor = argumentCaptor<Vendor>()
        verify(vendorRepository).save(captor.capture())
        assertThat(captor.firstValue.status).isEqualTo(VendorStatus.INACTIVE)
    }

    @Test
    fun `delete should reject already inactive vendor`() {
        val vendor = createVendor(status = VendorStatus.INACTIVE)
        `when`(vendorRepository.findById(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"))).thenReturn(Optional.of(vendor))

        val exception =
            assertThrows<BusinessRuleException> {
                vendorService.deleteVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)
            }
        assertThat(exception.message).contains("already inactive")
    }

    private fun createVendor(
        id: java.util.UUID = java.util.UUID.ofEpochMillis(System.currentTimeMillis()),
        name: String = "Acme Corp",
        orgId: java.util.UUID = this.orgId,
        status: VendorStatus = VendorStatus.ACTIVE,
    ) = Vendor(
        id = id,
        name = name,
        contactName = "John Doe",
        contactEmail = "john@acme.com",
        paymentTermDays = 30,
        organizationId = orgId,
        status = status,
    )

    private fun createAccount(
        id: UUID,
        organizationId: UUID = orgId,
        isActive: Boolean = true,
        type: AccountType = AccountType.EXPENSE,
    ) = Account(
        id = id,
        code = "6000",
        name = "General Expenses",
        type = type,
        organizationId = organizationId,
        isActive = isActive,
    )
}
