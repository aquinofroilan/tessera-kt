package com.aquinofroilan.tessera.domain.finance.service

import com.aquinofroilan.tessera.domain.finance.dto.BillLineRequest
import com.aquinofroilan.tessera.domain.finance.dto.BillLineTaxGroupUpdate
import com.aquinofroilan.tessera.domain.finance.dto.CreateBillRequest
import com.aquinofroilan.tessera.domain.finance.dto.RecordPaymentRequest
import com.aquinofroilan.tessera.domain.finance.model.Account
import com.aquinofroilan.tessera.domain.finance.model.AccountType
import com.aquinofroilan.tessera.domain.finance.model.Bill
import com.aquinofroilan.tessera.domain.finance.model.BillLine
import com.aquinofroilan.tessera.domain.finance.model.BillPayment
import com.aquinofroilan.tessera.domain.finance.model.BillStatus
import com.aquinofroilan.tessera.domain.finance.model.Currency
import com.aquinofroilan.tessera.domain.finance.model.JournalEntry
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryLine
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryStatus
import com.aquinofroilan.tessera.domain.finance.model.PaymentMethod
import com.aquinofroilan.tessera.domain.finance.model.TaxGroup
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.finance.repository.BillPaymentRepository
import com.aquinofroilan.tessera.domain.finance.repository.BillRepository
import com.aquinofroilan.tessera.domain.organization.model.Organizations
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.domain.procurement.model.Vendor
import com.aquinofroilan.tessera.domain.procurement.model.VendorStatus
import com.aquinofroilan.tessera.domain.procurement.service.VendorService
import com.aquinofroilan.tessera.exception.BusinessRuleException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Optional
import java.util.UUID

class BillServiceTest {
    private lateinit var billService: BillService
    private lateinit var billRepository: BillRepository
    private lateinit var billPaymentRepository: BillPaymentRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var vendorService: VendorService
    private lateinit var journalEntryService: JournalEntryService
    private lateinit var taxGroupService: TaxGroupService
    private lateinit var organizationRepository: OrganizationRepository
    private lateinit var currencyService: CurrencyService
    private lateinit var exchangeRateService: ExchangeRateService

    private val orgId = java.util.UUID.fromString("6c2f6004-070c-3d2d-9893-030d9211c19d")
    private val userId = java.util.UUID.fromString("1db2395f-13ba-3d37-9d2b-f77d3eb3aa2e")

    @BeforeEach
    fun setup() {
        billRepository = mock(BillRepository::class.java)
        val billId = java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d")
        `when`(billRepository.lockBill(billId, orgId)).thenReturn(billId)
        billPaymentRepository = mock(BillPaymentRepository::class.java)
        accountRepository = mock(AccountRepository::class.java)
        vendorService = mock(VendorService::class.java)
        journalEntryService = mock(JournalEntryService::class.java)
        taxGroupService = mock(TaxGroupService::class.java)
        organizationRepository = mock(OrganizationRepository::class.java)
        currencyService = mock(CurrencyService::class.java)
        exchangeRateService = mock(ExchangeRateService::class.java)
        `when`(taxGroupService.calculateTaxAmount(anyOrNull(), any(), any()))
            .thenReturn(java.math.BigDecimal.ZERO)
        `when`(organizationRepository.findById(orgId)).thenReturn(
            Optional.of(
                Organizations(
                    uuid = orgId,
                    orgSlug = "test",
                    name = "Test",
                    legalName = "Test",
                    tradeName = "Test",
                    baseCurrency = "USD",
                    fiscalYearStart = LocalDateTime.of(2026, 1, 1, 0, 0),
                    timezone = "UTC",
                ),
            ),
        )
        `when`(currencyService.getCurrency("USD")).thenReturn(Currency("USD", "US Dollar", "\$", 2))
        `when`(currencyService.getCurrency("PHP")).thenReturn(Currency("PHP", "Philippine Peso", "₱", 2))
        `when`(currencyService.getCurrency("JPY")).thenReturn(Currency("JPY", "Japanese Yen", "¥", 0))
        billService =
            BillService(
                billRepository = billRepository,
                billPaymentRepository = billPaymentRepository,
                accountRepository = accountRepository,
                vendorService = vendorService,
                journalEntryService = journalEntryService,
                taxGroupService = taxGroupService,
                organizationRepository = organizationRepository,
                currencyService = currencyService,
                exchangeRateService = exchangeRateService,
            )
    }

    @Test
    fun `create should save bill as DRAFT with correct total`() {
        val vendor = createVendor()
        val expenseAccount =
            createAccount(java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"), "5000", "Office Supplies", AccountType.EXPENSE)

        `when`(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)).thenReturn(vendor)
        `when`(accountRepository.findAllById(listOf(java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"))))
            .thenReturn(listOf(expenseAccount))
        `when`(billRepository.countByOrganizationId(orgId)).thenReturn(0L)
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        val request =
            CreateBillRequest(
                vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                date = LocalDate.of(2026, 3, 1),
                dueDate = LocalDate.of(2026, 3, 31),
                lines =
                    listOf(
                        BillLineRequest(
                            accountId = java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"),
                            amount = BigDecimal("250.00"),
                        ),
                    ),
            )

        val result = billService.createBill(request, orgId, userId)

        assertThat(result.status).isEqualTo(BillStatus.DRAFT)
        assertThat(result.vendorName).isEqualTo("Acme Corp")
        assertThat(result.totalAmount).isEqualByComparingTo(BigDecimal("250.00"))
        assertThat(result.amountPaid).isEqualByComparingTo(BigDecimal.ZERO)
        assertThat(result.billNumber).isEqualTo("BILL-0001")
        assertThat(result.lines).hasSize(1)
        assertThat(result.lines[0].accountCode).isEqualTo("5000")
    }

    @Test
    fun `create should reject inactive vendor`() {
        val vendor = createVendor(status = VendorStatus.INACTIVE)
        `when`(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)).thenReturn(vendor)

        val request =
            CreateBillRequest(
                vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                date = LocalDate.of(2026, 3, 1),
                dueDate = LocalDate.of(2026, 3, 31),
                lines =
                    listOf(
                        BillLineRequest(
                            accountId = java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"),
                            amount = BigDecimal("100.00"),
                        ),
                    ),
            )

        val exception =
            assertThrows<BusinessRuleException> {
                billService.createBill(request, orgId, userId)
            }
        assertThat(exception.message).contains("inactive or blocked vendor")
    }

    @Test
    fun `create should reject blocked vendor`() {
        val vendor = createVendor(status = VendorStatus.BLOCKED)
        `when`(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)).thenReturn(vendor)

        val request =
            CreateBillRequest(
                vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                date = LocalDate.of(2026, 3, 1),
                dueDate = LocalDate.of(2026, 3, 31),
                lines =
                    listOf(
                        BillLineRequest(
                            accountId = java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"),
                            amount = BigDecimal("100.00"),
                        ),
                    ),
            )

        assertThrows<BusinessRuleException> {
            billService.createBill(request, orgId, userId)
        }
    }

    @Test
    fun `changing draft tax recalculates document and base currency totals`() {
        val bill = createBill(totalAmount = BigDecimal("100.00"), exchangeRate = BigDecimal("0.5"))
        val groupId = java.util.UUID.randomUUID()
        `when`(billRepository.findById(bill.id)).thenReturn(Optional.of(bill))
        `when`(taxGroupService.calculateTaxAmount(groupId, orgId, BigDecimal("100.00"))).thenReturn(BigDecimal("12.00"))

        val updated = billService.updateTaxGroup(bill.id, orgId, groupId)
        assertThat(updated.taxGroupId).isEqualTo(groupId)
        assertThat(updated.totalAmount).isEqualByComparingTo("112.00")
        assertThat(updated.baseCurrencyAmount).isEqualByComparingTo("56.00")
        assertThat(updated.baseCurrencyTaxAmount).isEqualByComparingTo("6.00")

        val cleared = billService.updateTaxGroup(bill.id, orgId, null)
        assertThat(cleared.taxGroupId).isNull()
        assertThat(cleared.taxAmount).isEqualByComparingTo("0.00")
        assertThat(cleared.totalAmount).isEqualByComparingTo("100.00")
    }

    @Test
    fun `bulk tax update allows a line override without repricing another line`() {
        val bill = createBill(totalAmount = BigDecimal("100.00"), exchangeRate = BigDecimal("0.5"))
        val first = bill.lines.single()
        first.amount = BigDecimal("40.00")
        val second =
            BillLine(
                lineNumber = 2,
                accountId = first.accountId,
                accountCode = first.accountCode,
                accountName = first.accountName,
                amount = BigDecimal("60.00"),
            )
        bill.lines += second
        val groupId = java.util.UUID.randomUUID()
        `when`(billRepository.findById(bill.id)).thenReturn(Optional.of(bill))
        `when`(taxGroupService.calculateTaxAmount(groupId, orgId, first.amount)).thenReturn(BigDecimal("4.80"))
        `when`(taxGroupService.calculateTaxAmount(groupId, orgId, second.amount)).thenReturn(BigDecimal("7.20"))

        billService.updateTaxGroup(bill.id, orgId, groupId)
        val updated = billService.updateLineTaxGroups(bill.id, orgId, listOf(BillLineTaxGroupUpdate(second.id, null)))

        assertThat(first.taxGroupId).isEqualTo(groupId)
        assertThat(first.taxAmount).isEqualByComparingTo("4.80")
        assertThat(second.taxGroupId).isNull()
        assertThat(updated.taxGroupId).isNull()
        assertThat(updated.totalAmount).isEqualByComparingTo("104.80")
        assertThat(updated.baseCurrencyTaxAmount).isEqualByComparingTo("2.40")
        verify(taxGroupService).calculateTaxAmount(groupId, orgId, first.amount)
    }

    @Test
    fun `changing tax on an approved bill is rejected`() {
        val bill = createBill(status = BillStatus.APPROVED)
        `when`(billRepository.findById(bill.id)).thenReturn(Optional.of(bill))

        assertThrows<BusinessRuleException> { billService.updateTaxGroup(bill.id, orgId, null) }
    }

    @Test
    fun `approve should post journal entry and update status`() {
        val bill = createBill()
        val apAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2000", "Accounts Payable", AccountType.LIABILITY)
        val mockEntry =
            JournalEntry(
                id = java.util.UUID.fromString("dea446cc-a162-314e-a549-c9aa550c0496"),
                entryNumber = "JE-0001",
                date = bill.date,
                description = "Bill BILL-0001 - Acme Corp",
                organizationId = orgId,
                status = JournalEntryStatus.POSTED,
                lines = emptyList(),
                createdBy = userId,
            )

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2000"))
            .thenReturn(Optional.of(apAccount))
        `when`(journalEntryService.createSystemEntry(any(), any(), any(), any(), any(), any()))
            .thenReturn(mockEntry)
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        val result = billService.approveBill(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), orgId, userId)

        assertThat(result.status).isEqualTo(BillStatus.APPROVED)
        assertThat(result.journalEntryId).isEqualTo(java.util.UUID.fromString("dea446cc-a162-314e-a549-c9aa550c0496"))
        assertThat(result.approvedBy).isEqualTo(userId)

        verify(journalEntryService).createSystemEntry(any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `approve should reject non-draft bill`() {
        val bill = createBill(status = BillStatus.APPROVED)
        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))

        val exception =
            assertThrows<BusinessRuleException> {
                billService.approveBill(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), orgId, userId)
            }
        assertThat(exception.message).contains("Only draft")
    }

    @Test
    fun `void should void journal entry for approved bill`() {
        val bill =
            createBill(status = BillStatus.APPROVED, journalEntryId = java.util.UUID.fromString("dea446cc-a162-314e-a549-c9aa550c0496"))
        val voidedEntry =
            JournalEntry(
                id = java.util.UUID.fromString("dea446cc-a162-314e-a549-c9aa550c0496"),
                entryNumber = "JE-0001",
                date = bill.date,
                description = "Bill BILL-0001",
                organizationId = orgId,
                status = JournalEntryStatus.VOIDED,
                lines = emptyList(),
                createdBy = userId,
            )

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(journalEntryService.voidJournalEntry(java.util.UUID.fromString("dea446cc-a162-314e-a549-c9aa550c0496"), orgId, "Duplicate"))
            .thenReturn(voidedEntry)
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        val result = billService.voidBill(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), orgId, "Duplicate", userId)

        assertThat(result.status).isEqualTo(BillStatus.VOID)
        assertThat(result.voidReason).isEqualTo("Duplicate")
        verify(journalEntryService).voidJournalEntry(java.util.UUID.fromString("dea446cc-a162-314e-a549-c9aa550c0496"), orgId, "Duplicate")
    }

    @Test
    fun `void should allow voiding draft without journal entry`() {
        val bill = createBill(status = BillStatus.DRAFT)
        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        val result = billService.voidBill(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), orgId, "Not needed", userId)

        assertThat(result.status).isEqualTo(BillStatus.VOID)
    }

    @Test
    fun `void should reject bill with payments`() {
        val bill =
            createBill(
                status = BillStatus.PARTIALLY_PAID,
                amountPaid = BigDecimal("100.00"),
            )
        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))

        val exception =
            assertThrows<BusinessRuleException> {
                billService.voidBill(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), orgId, "Test", userId)
            }
        assertThat(exception.message).contains("recorded payments")
    }

    @Test
    fun `recordPayment should create payment and update bill status`() {
        val bill = createBill(status = BillStatus.APPROVED)
        val apAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2000", "Accounts Payable", AccountType.LIABILITY)
        val cashAccount = createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "1000", "Cash", AccountType.ASSET)
        val mockEntry = createMockJournalEntry()

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2000"))
            .thenReturn(Optional.of(apAccount))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "1000"))
            .thenReturn(Optional.of(cashAccount))
        `when`(journalEntryService.createSystemEntry(any(), any(), any(), any(), any(), any()))
            .thenReturn(mockEntry)
        `when`(billPaymentRepository.save(any<BillPayment>())).thenAnswer { it.arguments[0] }
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        val request =
            RecordPaymentRequest(
                paymentDate = LocalDate.of(2026, 3, 15),
                amount = BigDecimal("200.00"),
                paymentMethod = PaymentMethod.BANK_TRANSFER,
            )

        val payment = billService.recordPayment(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), request, orgId, userId)

        assertThat(payment.amount).isEqualByComparingTo(BigDecimal("200.00"))
        assertThat(payment.paymentMethod).isEqualTo(PaymentMethod.BANK_TRANSFER)

        val billCaptor = argumentCaptor<Bill>()
        verify(billRepository).save(billCaptor.capture())
        assertThat(billCaptor.firstValue.status).isEqualTo(BillStatus.PARTIALLY_PAID)
        assertThat(billCaptor.firstValue.amountPaid).isEqualByComparingTo(BigDecimal("200.00"))
    }

    @Test
    fun `recordPayment should mark bill as PAID when fully paid`() {
        val bill = createBill(status = BillStatus.APPROVED)
        val apAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2000", "Accounts Payable", AccountType.LIABILITY)
        val cashAccount = createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "1000", "Cash", AccountType.ASSET)
        val mockEntry = createMockJournalEntry()

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2000"))
            .thenReturn(Optional.of(apAccount))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "1000"))
            .thenReturn(Optional.of(cashAccount))
        `when`(journalEntryService.createSystemEntry(any(), any(), any(), any(), any(), any()))
            .thenReturn(mockEntry)
        `when`(billPaymentRepository.save(any<BillPayment>())).thenAnswer { it.arguments[0] }
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        val request =
            RecordPaymentRequest(
                paymentDate = LocalDate.of(2026, 3, 15),
                amount = BigDecimal("500.00"),
                paymentMethod = PaymentMethod.CHECK,
            )

        billService.recordPayment(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), request, orgId, userId)

        val billCaptor = argumentCaptor<Bill>()
        verify(billRepository).save(billCaptor.capture())
        assertThat(billCaptor.firstValue.status).isEqualTo(BillStatus.PAID)
        assertThat(billCaptor.firstValue.paidAt).isNotNull()
    }

    @Test
    fun `recordPayment should reject overpayment`() {
        val bill = createBill(status = BillStatus.APPROVED)
        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))

        val request =
            RecordPaymentRequest(
                paymentDate = LocalDate.of(2026, 3, 15),
                amount = BigDecimal("999.00"),
                paymentMethod = PaymentMethod.CASH,
            )

        val exception =
            assertThrows<BusinessRuleException> {
                billService.recordPayment(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), request, orgId, userId)
            }
        assertThat(exception.message).contains("exceeds remaining balance")
    }

    @Test
    fun `recordPayment should reject draft bill`() {
        val bill = createBill(status = BillStatus.DRAFT)
        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))

        val request =
            RecordPaymentRequest(
                paymentDate = LocalDate.of(2026, 3, 15),
                amount = BigDecimal("100.00"),
                paymentMethod = PaymentMethod.CASH,
            )

        val exception =
            assertThrows<BusinessRuleException> {
                billService.recordPayment(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), request, orgId, userId)
            }
        assertThat(exception.message).contains("approved or partially paid")
    }

    @Test
    fun `aging report should bucket bills by overdue days`() {
        val asOfDate = LocalDate.of(2026, 5, 1)
        val bills =
            listOf(
                createBill(
                    id = java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"),
                    vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                    dueDate = LocalDate.of(2026, 5, 15),
                    totalAmount = BigDecimal("100.00"),
                    status = BillStatus.APPROVED,
                ),
                createBill(
                    id = java.util.UUID.fromString("988e65e5-9aa6-3a07-a0c7-2df5b617ee2c"),
                    vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                    dueDate = LocalDate.of(2026, 4, 15),
                    totalAmount = BigDecimal("200.00"),
                    status = BillStatus.APPROVED,
                ),
                createBill(
                    id = java.util.UUID.fromString("7730746c-3012-3b1f-8af8-6e5cac3aab33"),
                    vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                    dueDate = LocalDate.of(2026, 2, 1),
                    totalAmount = BigDecimal("300.00"),
                    status = BillStatus.PARTIALLY_PAID,
                    amountPaid = BigDecimal("50.00"),
                ),
            )

        val outstandingStatuses = listOf(BillStatus.APPROVED, BillStatus.PARTIALLY_PAID)
        `when`(billRepository.findByOrganizationIdAndStatusIn(orgId, outstandingStatuses))
            .thenReturn(bills)

        val report = billService.getAgingReport(orgId, asOfDate)

        assertThat(report.vendors).hasSize(1)
        val vendorAging = report.vendors[0]
        assertThat(vendorAging.vendorName).isEqualTo("Acme Corp")

        assertThat(vendorAging.aging.current).isEqualByComparingTo(BigDecimal("100.00"))
        assertThat(vendorAging.aging.days1to30).isEqualByComparingTo(BigDecimal("200.00"))
        assertThat(vendorAging.aging.days61to90).isEqualByComparingTo(BigDecimal("250.00"))

        assertThat(report.totals.total).isEqualByComparingTo(BigDecimal("550.00"))
    }

    @Test
    fun `creation resolves line bill and organization tax defaults with explicit opt out`() {
        val vendor = createVendor()
        val expenseAccount =
            createAccount(java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"), "5000", "Office Supplies", AccountType.EXPENSE)

        `when`(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)).thenReturn(vendor)
        `when`(accountRepository.findAllById(listOf(java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"))))
            .thenReturn(listOf(expenseAccount))
        `when`(billRepository.countByOrganizationId(orgId)).thenReturn(0L)
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }
        `when`(taxGroupService.calculateTaxAmount(any(), any(), any()))
            .thenReturn(BigDecimal("42.50"))

        val request =
            CreateBillRequest(
                vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                date = LocalDate.of(2026, 3, 1),
                dueDate = LocalDate.of(2026, 3, 31),
                lines =
                    listOf(
                        BillLineRequest(
                            accountId = java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"),
                            amount = BigDecimal("500.00"),
                        ),
                    ),
            )

        val groupId = java.util.UUID.fromString("7fc85de2-2162-3dcd-9d2d-78e80e0d10c6")
        request.taxGroupId = groupId
        val result = billService.createBill(request, orgId, userId)

        assertThat(result.taxGroupId).isEqualTo(groupId)
        assertThat(result.taxAmount).isEqualByComparingTo(BigDecimal("42.50"))
        assertThat(result.totalAmount).isEqualByComparingTo(BigDecimal("542.50"))

        val orgDefault = java.util.UUID.randomUUID()
        val organization = organizationRepository.findById(orgId).orElseThrow()
        organization.defaultTaxGroupId = orgDefault
        val defaultGroup =
            TaxGroup(
                id = orgDefault,
                name = "Input tax",
                code = "INPUT",
                taxRateIds = emptyList(),
                combinedRate = BigDecimal("8.5"),
                organizationId = orgId,
            )
        `when`(taxGroupService.getTaxGroup(orgDefault, orgId)).thenReturn(defaultGroup)

        val inherited = CreateBillRequest(request.vendorId, request.date, request.dueDate, lines = request.lines)
        assertThat(billService.createBill(inherited, orgId, userId).taxGroupId).isEqualTo(orgDefault)
        assertThat(billService.createBill(request, orgId, userId).taxGroupId).isEqualTo(groupId)
        defaultGroup.isActive = false
        assertThat(billService.createBill(inherited, orgId, userId).taxGroupId).isNull()
        defaultGroup.isActive = true
        inherited.taxGroupId = null
        assertThat(billService.createBill(inherited, orgId, userId).taxGroupId).isNull()

        val line = request.lines.single()
        line.taxGroupId = null
        assertThat(billService.createBill(request, orgId, userId).taxGroupId).isNull()
        line.taxGroupId = orgDefault
        assertThat(billService.createBill(request, orgId, userId).taxGroupId).isEqualTo(orgDefault)
    }

    @Test
    fun `approve with tax should include tax input debit and correct AP credit`() {
        val bill =
            createBill(
                status = BillStatus.DRAFT,
                totalAmount = BigDecimal("542.50"),
                taxAmount = BigDecimal("42.50"),
            )
        val apAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2000", "Accounts Payable", AccountType.LIABILITY)
        val taxInputAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2310", "Tax Input Credits", AccountType.ASSET)
        val mockEntry = createMockJournalEntry()

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2000"))
            .thenReturn(Optional.of(apAccount))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2310"))
            .thenReturn(Optional.of(taxInputAccount))
        `when`(journalEntryService.createSystemEntry(any(), any(), any(), any(), any(), any()))
            .thenReturn(mockEntry)
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        billService.approveBill(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), orgId, userId)

        val linesCaptor = argumentCaptor<List<JournalEntryLine>>()
        verify(journalEntryService).createSystemEntry(
            any(),
            any(),
            any(),
            linesCaptor.capture(),
            any(),
            any(),
        )
        val lines = linesCaptor.firstValue

        val expenseDebit = lines.find { it.accountCode == "5000" }
        assertThat(expenseDebit).isNotNull
        assertThat(expenseDebit!!.debit).isEqualByComparingTo(BigDecimal("500.00"))

        val taxDebit = lines.find { it.accountCode == "2310" }
        assertThat(taxDebit).isNotNull
        assertThat(taxDebit!!.debit).isEqualByComparingTo(BigDecimal("42.50"))

        val apCredit = lines.find { it.accountCode == "2000" }
        assertThat(apCredit).isNotNull
        assertThat(apCredit!!.credit).isEqualByComparingTo(BigDecimal("542.50"))
    }

    private fun createVendor(
        id: UUID = java.util.UUID.ofEpochMillis(System.currentTimeMillis()),
        status: VendorStatus = VendorStatus.ACTIVE,
    ) = Vendor(
        id = id,
        name = "Acme Corp",
        contactName = "John",
        paymentTermDays = 30,
        organizationId = orgId,
        status = status,
    )

    private fun createAccount(
        id: UUID = java.util.UUID.ofEpochMillis(System.currentTimeMillis()),
        code: String,
        name: String,
        type: AccountType,
    ) = Account(
        id = id,
        code = code,
        name = name,
        type = type,
        organizationId = orgId,
    )

    private fun createBill(
        id: UUID = java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"),
        vendorId: UUID = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
        status: BillStatus = BillStatus.DRAFT,
        totalAmount: BigDecimal = BigDecimal("500.00"),
        taxAmount: BigDecimal = BigDecimal.ZERO,
        amountPaid: BigDecimal = BigDecimal.ZERO,
        dueDate: LocalDate = LocalDate.of(2026, 3, 31),
        journalEntryId: UUID? = null,
        currencyCode: String = "USD",
        exchangeRate: BigDecimal = BigDecimal.ONE,
        baseCurrencyAmount: BigDecimal = totalAmount,
        baseCurrencyTaxAmount: BigDecimal = taxAmount,
        baseCurrencyAmountPaid: BigDecimal = amountPaid,
    ) = Bill(
        id = id,
        billNumber = "BILL-0001",
        vendorId = vendorId,
        vendorName = "Acme Corp",
        date = LocalDate.of(2026, 3, 1),
        dueDate = dueDate,
        organizationId = orgId,
        status = status,
        lines =
            listOf(
                BillLine(
                    accountId = java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"),
                    accountCode = "5000",
                    accountName = "Office Supplies",
                    amount = totalAmount.subtract(taxAmount),
                ),
            ),
        totalAmount = totalAmount,
        taxAmount = taxAmount,
        amountPaid = amountPaid,
        currencyCode = currencyCode,
        exchangeRate = exchangeRate,
        baseCurrencyAmount = baseCurrencyAmount,
        baseCurrencyTaxAmount = baseCurrencyTaxAmount,
        baseCurrencyAmountPaid = baseCurrencyAmountPaid,
        journalEntryId = journalEntryId,
        createdBy = userId,
    )

    private fun createMockJournalEntry() =
        JournalEntry(
            id = java.util.UUID.fromString("dea446cc-a162-314e-a549-c9aa550c0496"),
            entryNumber = "JE-0001",
            date = LocalDate.of(2026, 3, 1),
            description = "Mock entry",
            organizationId = orgId,
            status = JournalEntryStatus.POSTED,
            lines = emptyList(),
            createdBy = userId,
        )

    @Test
    fun `create in foreign currency should lock rate and compute baseCurrencyAmount`() {
        val vendor = createVendor()
        val expenseAccount =
            createAccount(java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"), "5000", "Office Supplies", AccountType.EXPENSE)

        `when`(vendorService.getVendor(java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"), orgId)).thenReturn(vendor)
        `when`(
            accountRepository.findAllById(listOf(java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"))),
        ).thenReturn(listOf(expenseAccount))
        `when`(billRepository.countByOrganizationId(orgId)).thenReturn(0L)
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }
        `when`(exchangeRateService.getRate(orgId, "PHP", "USD", LocalDate.of(2026, 3, 1)))
            .thenReturn(BigDecimal("0.018"))

        val request =
            CreateBillRequest(
                vendorId = java.util.UUID.fromString("718fa2b3-0eb7-3a9c-987f-a0cbe216ac6a"),
                date = LocalDate.of(2026, 3, 1),
                dueDate = LocalDate.of(2026, 3, 31),
                currencyCode = "PHP",
                lines =
                    listOf(
                        BillLineRequest(
                            accountId = java.util.UUID.fromString("6c9034de-2612-334f-98d8-57e3ec94932a"),
                            amount = BigDecimal("10000.00"),
                        ),
                    ),
            )

        val result = billService.createBill(request, orgId, userId)

        assertThat(result.currencyCode).isEqualTo("PHP")
        assertThat(result.totalAmount).isEqualByComparingTo(BigDecimal("10000.00"))
        assertThat(result.exchangeRate).isEqualByComparingTo(BigDecimal("0.018"))
        assertThat(result.baseCurrencyAmount).isEqualByComparingTo(BigDecimal("180.00"))
    }

    @Test
    fun `approve in foreign currency should post AP credit in base currency`() {
        val bill =
            createBill(
                status = BillStatus.DRAFT,
                totalAmount = BigDecimal("10000.00"),
                currencyCode = "PHP",
                exchangeRate = BigDecimal("0.018"),
                baseCurrencyAmount = BigDecimal("180.00"),
            )
        val apAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2000", "Accounts Payable", AccountType.LIABILITY)
        val mockEntry = createMockJournalEntry()

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2000"))
            .thenReturn(Optional.of(apAccount))
        `when`(journalEntryService.createSystemEntry(any(), any(), any(), any(), any(), any()))
            .thenReturn(mockEntry)
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        billService.approveBill(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"), orgId, userId)

        val linesCaptor = argumentCaptor<List<JournalEntryLine>>()
        verify(journalEntryService).createSystemEntry(any(), any(), any(), linesCaptor.capture(), any(), any())
        val apLine = linesCaptor.firstValue.first { it.accountCode == "2000" }
        assertThat(apLine.credit).isEqualByComparingTo(BigDecimal("180.00"))
    }

    @Test
    fun `final payment should clear baseCurrencyAmountPaid to bill baseCurrencyAmount exactly`() {
        val bill =
            createBill(
                status = BillStatus.APPROVED,
                totalAmount = BigDecimal("3000.00"),
                amountPaid = BigDecimal("2000.00"),
                currencyCode = "PHP",
                exchangeRate = BigDecimal("0.018"),
                baseCurrencyAmount = BigDecimal("54.00"),
                baseCurrencyAmountPaid = BigDecimal("36.01"),
            )
        val apAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2000", "Accounts Payable", AccountType.LIABILITY)
        val cashAccount = createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "1000", "Cash", AccountType.ASSET)
        val mockEntry = createMockJournalEntry()

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2000")).thenReturn(Optional.of(apAccount))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "1000")).thenReturn(Optional.of(cashAccount))
        `when`(journalEntryService.createSystemEntry(any(), any(), any(), any(), any(), any()))
            .thenReturn(mockEntry)
        `when`(billPaymentRepository.save(any<BillPayment>())).thenAnswer { it.arguments[0] }
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        billService.recordPayment(
            java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"),
            RecordPaymentRequest(
                paymentDate = LocalDate.of(2026, 3, 31),
                amount = BigDecimal("1000.00"),
                paymentMethod = PaymentMethod.BANK_TRANSFER,
            ),
            orgId,
            userId,
        )

        val billCaptor = argumentCaptor<Bill>()
        verify(billRepository).save(billCaptor.capture())
        assertThat(billCaptor.firstValue.status).isEqualTo(BillStatus.PAID)
        assertThat(billCaptor.firstValue.baseCurrencyAmountPaid).isEqualByComparingTo(BigDecimal("54.00"))
    }

    @Test
    fun `payment in foreign currency should post base amount via locked rate`() {
        val bill =
            createBill(
                status = BillStatus.APPROVED,
                totalAmount = BigDecimal("10000.00"),
                currencyCode = "PHP",
                exchangeRate = BigDecimal("0.018"),
                baseCurrencyAmount = BigDecimal("180.00"),
            )
        val apAccount =
            createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "2000", "Accounts Payable", AccountType.LIABILITY)
        val cashAccount = createAccount(java.util.UUID.ofEpochMillis(System.currentTimeMillis()), "1000", "Cash", AccountType.ASSET)
        val mockEntry = createMockJournalEntry()

        `when`(billRepository.findById(java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"))).thenReturn(Optional.of(bill))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "2000")).thenReturn(Optional.of(apAccount))
        `when`(accountRepository.findByOrganizationIdAndCode(orgId, "1000")).thenReturn(Optional.of(cashAccount))
        `when`(journalEntryService.createSystemEntry(any(), any(), any(), any(), any(), any()))
            .thenReturn(mockEntry)
        `when`(billPaymentRepository.save(any<BillPayment>())).thenAnswer { it.arguments[0] }
        `when`(billRepository.save(any<Bill>())).thenAnswer { it.arguments[0] }

        val payment =
            billService.recordPayment(
                java.util.UUID.fromString("479097cc-f290-3bdb-a7c2-238728591c3d"),
                RecordPaymentRequest(
                    paymentDate = LocalDate.of(2026, 3, 15),
                    amount = BigDecimal("5000.00"),
                    paymentMethod = PaymentMethod.BANK_TRANSFER,
                ),
                orgId,
                userId,
            )

        assertThat(payment.amount).isEqualByComparingTo(BigDecimal("5000.00"))
        assertThat(payment.baseCurrencyAmount).isEqualByComparingTo(BigDecimal("90.00"))
        val billCaptor = argumentCaptor<Bill>()
        verify(billRepository).save(billCaptor.capture())
        assertThat(billCaptor.firstValue.baseCurrencyAmountPaid).isEqualByComparingTo(BigDecimal("90.00"))
    }
}
