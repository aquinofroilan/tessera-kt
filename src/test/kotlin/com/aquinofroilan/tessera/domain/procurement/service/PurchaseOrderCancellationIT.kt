package com.aquinofroilan.tessera.domain.procurement.service

import com.aquinofroilan.tessera.domain.finance.dto.CreateBillRequest
import com.aquinofroilan.tessera.domain.finance.dto.CreateJournalEntryRequest
import com.aquinofroilan.tessera.domain.finance.dto.JournalEntryLineRequest
import com.aquinofroilan.tessera.domain.finance.dto.RecordPaymentRequest
import com.aquinofroilan.tessera.domain.finance.model.BillStatus
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryType
import com.aquinofroilan.tessera.domain.finance.model.PaymentMethod
import com.aquinofroilan.tessera.domain.finance.service.BillService
import com.aquinofroilan.tessera.domain.finance.service.JournalEntryService
import com.aquinofroilan.tessera.domain.procurement.model.PurchaseOrderStatus
import com.aquinofroilan.tessera.exception.BusinessRuleException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@SpringBootTest
@ActiveProfiles("test")
class PurchaseOrderCancellationIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var orders: PurchaseOrderService

    @Autowired
    private lateinit var bills: BillService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var entries: JournalEntryService

    @Autowired
    private lateinit var tx: TransactionTemplate

    private val org = UUID.randomUUID()
    private val user = UUID.randomUUID()
    private val id = UUID.randomUUID()

    @BeforeEach
    fun setup() {
        val expense = UUID.randomUUID()
        val reserve = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO organizations (uuid, org_slug, name, legal_name, trade_name, base_currency,
                fiscal_year_start, timezone, status, inventory_costing_method)
            VALUES (?, ?, ?, 'Test', 'Test', 'USD', current_timestamp, 'UTC', 'ACTIVE', 'WEIGHTED_AVERAGE')
            """.trimIndent(),
            org,
            "test-$org",
            "Org $org",
        )
        jdbc.update(
            """
            INSERT INTO users (uuid, username, email, first_name, last_name, password_hash, organization_id)
            VALUES (?, ?, ?, 'Test', 'User', 'unused', ?)
            """.trimIndent(),
            user,
            user.toString(),
            "$user@example.com",
            org,
        )
        jdbc.update(
            """
            INSERT INTO accounts (id, code, name, type, organization_id)
            VALUES (?, '6120', 'Parts', 'EXPENSE', ?), (?, '2900', 'Reserve', 'LIABILITY', ?)
            """.trimIndent(),
            expense,
            org,
            reserve,
            org,
        )
        val warehouse = UUID.randomUUID()
        val vendor = UUID.randomUUID()
        jdbc.update("INSERT INTO vendors (id, name, organization_id) VALUES (?, 'Vendor', ?)", vendor, org)
        jdbc.update("INSERT INTO warehouses (id, code, name, organization_id) VALUES (?, 'MAIN', 'Main', ?)", warehouse, org)
        jdbc.update(
            """
            INSERT INTO purchase_orders (id, po_number, vendor_id, vendor_name, warehouse_id, order_date,
              organization_id, status, total_amount, created_by, currency_code)
            VALUES (?, 'PO-1', ?, 'Vendor', ?, current_date, ?, 'APPROVED', 50, ?, 'USD')
            """.trimIndent(),
            id,
            vendor,
            warehouse,
            org,
            user,
        )
        val product = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO products (id, sku, name, list_price, price_currency, organization_id) VALUES (?, 'SKU', 'Parts', 50, 'USD', ?)",
            product,
            org,
        )
        jdbc.update(
            """
            INSERT INTO purchase_order_lines (id, purchase_order_id, line_number, product_id, product_sku,
              product_name, quantity, unit_cost, line_total, account_id)
            VALUES (?, ?, 1, ?, 'SKU', 'Parts', 1, 50, 50, ?)
            """.trimIndent(),
            UUID.randomUUID(),
            id,
            product,
            expense,
        )
        val commitment =
            entries.createJournalEntry(
                CreateJournalEntryRequest(
                    date = LocalDate.now(),
                    description = "PO commitment",
                    type = JournalEntryType.ENCUMBRANCE,
                    sourceReference = "PO-ENC-$id",
                    lines =
                        listOf(
                            JournalEntryLineRequest(expense, debit = BigDecimal("50")),
                            JournalEntryLineRequest(reserve, credit = BigDecimal("50")),
                        ),
                ),
                org,
                user,
            )
        entries.postJournalEntry(commitment.id, org)
    }

    @Test
    fun `rollback restores approval and a retry releases the original commitment exactly once`() {
        tx.executeWithoutResult { transaction ->
            orders.cancelPurchaseOrder(id, org, user)
            assertThat(entries.listJournalEntries(org)).hasSize(2)
            transaction.setRollbackOnly()
        }
        assertThat(orders.getPurchaseOrder(id, org).status).isEqualTo(PurchaseOrderStatus.APPROVED)
        assertThat(entries.listJournalEntries(org)).hasSize(1)

        orders.cancelPurchaseOrder(id, org, user)
        assertThatThrownBy { orders.cancelPurchaseOrder(id, org, user) }.isInstanceOf(BusinessRuleException::class.java)
        val posted = entries.listJournalEntries(org)
        assertThat(posted).hasSize(2)
        assertThat(posted.all { it.status.name == "POSTED" && it.type == JournalEntryType.ENCUMBRANCE }).isTrue()
        val original = posted.single { it.sourceReference == "PO-ENC-$id" }
        val release = posted.single { it.sourceReference == "PO-ENC-CANCEL-$id" }
        assertThat(release.lines.map { Triple(it.accountId, it.credit, it.debit) })
            .isEqualTo(original.lines.map { Triple(it.accountId, it.debit, it.credit) })
    }

    @Test
    fun `received order stays open until all quantities are billed and closing adds no journal`() {
        jdbc.update("UPDATE purchase_orders SET status = 'RECEIVED', received_at = current_timestamp WHERE id = ?", id)
        jdbc.update("UPDATE purchase_order_lines SET received_quantity = quantity WHERE purchase_order_id = ?", id)
        assertThatThrownBy { orders.closePurchaseOrder(id, org, user) }.isInstanceOf(BusinessRuleException::class.java)
        assertThat(orders.getPurchaseOrder(id, org).billingStatus.name).isEqualTo("UNBILLED")

        orders.generateBill(id, null, org, user)
        assertThat(orders.getPurchaseOrder(id, org).billingStatus.name).isEqualTo("FULLY_BILLED")
        val before = entries.listJournalEntries(org).map { it.id }
        orders.closePurchaseOrder(id, org, user)
        val closed = orders.getPurchaseOrder(id, org)
        assertThat(closed.status).isEqualTo(PurchaseOrderStatus.CLOSED)
        assertThat(closed.lines.single().receivedQuantity).isEqualByComparingTo("1")
        assertThat(entries.listJournalEntries(org).map { it.id }).isEqualTo(before)
    }

    @Test
    fun `generated bill saves product tax and approval posts the saved amount`() {
        val group = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO tax_groups (id, name, code, combined_rate, organization_id) VALUES (?, 'Input tax', 'INPUT', 12, ?)",
            group,
            org,
        )
        jdbc.update("UPDATE products SET tax_group_id = ? WHERE organization_id = ?", group, org)
        jdbc.update(
            """
            INSERT INTO accounts (id, code, name, type, organization_id)
            VALUES (?, '2000', 'Accounts Payable', 'LIABILITY', ?), (?, '2310', 'Input Tax', 'ASSET', ?)
            """.trimIndent(),
            UUID.randomUUID(),
            org,
            UUID.randomUUID(),
            org,
        )
        jdbc.update("UPDATE purchase_orders SET status = 'RECEIVED', received_at = current_timestamp WHERE id = ?", id)
        jdbc.update("UPDATE purchase_order_lines SET received_quantity = quantity WHERE purchase_order_id = ?", id)

        val generated = orders.generateBill(id, null, org, user)
        val saved = bills.getBill(generated.id, org)
        val line = saved.lines.single()
        val purchaseOrder = orders.getPurchaseOrder(id, org)
        val sourceLineId = purchaseOrder.lines.single().id
        assertThat(line.purchaseOrderLineId).isEqualTo(sourceLineId)
        assertThat(line.taxGroupId).isEqualTo(group)
        assertThat(line.taxAmount).isEqualByComparingTo("6.00")

        jdbc.update("UPDATE tax_groups SET combined_rate = 15 WHERE id = ?", group)
        val approved = bills.approveBill(saved.id, org, user)
        assertThat(approved.totalAmount).isEqualByComparingTo("56.00")
        val journal = entries.listJournalEntries(org).single { it.id == approved.journalEntryId }
        assertThat(journal.lines.single { it.accountCode == "2310" }.debit).isEqualByComparingTo("6.00")
        assertThat(journal.lines.single { it.accountCode == "2000" }.credit).isEqualByComparingTo("56.00")
    }

    @Test
    fun `partial payment posts distinct journal lines and updates the saved bill`() {
        val fundingAccountId = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO accounts (id, code, name, type, organization_id)
            VALUES (?, '2000', 'Accounts Payable', 'LIABILITY', ?), (?, '1010', 'Bank', 'ASSET', ?)
            """.trimIndent(),
            UUID.randomUUID(),
            org,
            fundingAccountId,
            org,
        )
        jdbc.update("UPDATE purchase_orders SET status = 'RECEIVED', received_at = current_timestamp WHERE id = ?", id)
        jdbc.update("UPDATE purchase_order_lines SET received_quantity = quantity WHERE purchase_order_id = ?", id)
        val generated = orders.generateBill(id, null, org, user)
        bills.approveBill(generated.id, org, user)

        val payment =
            bills.recordPayment(
                generated.id,
                RecordPaymentRequest(
                    paymentDate = LocalDate.now(),
                    amount = BigDecimal("20.00"),
                    paymentMethod = PaymentMethod.BANK_TRANSFER,
                    referenceNumber = "TEST-TRANSFER",
                    fundingAccountId = fundingAccountId,
                ),
                org,
                user,
            )

        val refreshed = bills.getBill(generated.id, org)
        assertThat(refreshed.status).isEqualTo(BillStatus.PARTIALLY_PAID)
        assertThat(refreshed.amountPaid).isEqualByComparingTo("20.00")
        assertThat(bills.getPayments(generated.id, org).single().referenceNumber).isEqualTo("TEST-TRANSFER")
        val journal = entries.listJournalEntries(org).single { it.id == payment.journalEntryId }
        val debit = journal.lines.single { it.lineNumber == 1 }
        val credit = journal.lines.single { it.lineNumber == 2 }
        assertThat(debit.accountCode).isEqualTo("2000")
        assertThat(debit.debit).isEqualByComparingTo("20.00")
        assertThat(credit.accountId).isEqualTo(fundingAccountId)
        assertThat(credit.credit).isEqualByComparingTo("20.00")
    }

    @Test
    fun `generated bill inherits the organization default when the product has no tax group`() {
        val group = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO tax_groups (id, name, code, combined_rate, organization_id) VALUES (?, 'Input tax', 'INPUT', 12, ?)",
            group,
            org,
        )
        jdbc.update("UPDATE organizations SET default_tax_group_id = ? WHERE uuid = ?", group, org)
        jdbc.update("UPDATE purchase_orders SET status = 'RECEIVED', received_at = current_timestamp WHERE id = ?", id)
        jdbc.update("UPDATE purchase_order_lines SET received_quantity = quantity WHERE purchase_order_id = ?", id)

        val bill = orders.generateBill(id, null, org, user)

        assertThat(bill.lines.single().taxGroupId).isEqualTo(group)
        assertThat(bill.totalAmount).isEqualByComparingTo("56.00")
    }

    @Test
    fun `bill request JSON distinguishes omission from explicit null at each level`() {
        val accountId = UUID.randomUUID()
        val vendorId = UUID.randomUUID()
        val request =
            objectMapper.readValue(
                """
                {
                  "vendorId": "$vendorId", "date": "2026-01-01", "dueDate": "2026-01-02",
                  "taxGroupId": null,
                  "lines": [
                    {"accountId": "$accountId", "amount": 10},
                    {"accountId": "$accountId", "amount": 20, "taxGroupId": null}
                  ]
                }
                """.trimIndent(),
                CreateBillRequest::class.java,
            )

        assertThat(request.hasTaxGroupId).isTrue()
        assertThat(request.taxGroupId).isNull()
        assertThat(request.lines.first().hasTaxGroupId).isFalse()
        assertThat(request.lines.last().hasTaxGroupId).isTrue()
        assertThat(request.lines.last().taxGroupId).isNull()
    }

    @Test
    fun `receipt waits for cancellation and observes the committed status`() {
        val started = CountDownLatch(1)
        val receipt =
            tx.execute {
                orders.cancelPurchaseOrder(id, org, user)
                val attempt =
                    CompletableFuture.runAsync {
                        started.countDown()
                        orders.receivePurchaseOrder(id, null, org, user)
                    }
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue()
                assertThatThrownBy { attempt.get(300, TimeUnit.MILLISECONDS) }
                    .isInstanceOf(java.util.concurrent.TimeoutException::class.java)
                attempt
            }!!
        assertThatThrownBy { receipt.get(10, TimeUnit.SECONDS) }.hasCauseInstanceOf(BusinessRuleException::class.java)
        val cancelled = orders.getPurchaseOrder(id, org)
        assertThat(cancelled.status).isEqualTo(PurchaseOrderStatus.CANCELLED)
        assertThat(cancelled.lines.single().receivedQuantity).isEqualByComparingTo("0")
        assertThat(entries.listJournalEntries(org)).hasSize(2)
    }
}
