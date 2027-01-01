package com.aquinofroilan.tessera.domain.procurement.service

import com.aquinofroilan.tessera.domain.procurement.dto.CreatePurchaseRequestLineRequest
import com.aquinofroilan.tessera.domain.procurement.dto.CreatePurchaseRequestRequest
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PurchaseRequestPersistenceIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var service: PurchaseRequestService

    @Autowired
    private lateinit var entityManager: EntityManager

    @Test
    fun `creating a draft inserts every line with its request foreign key`() {
        val orgId = UUID.randomUUID()
        val userId = UUID.randomUUID()
        val productId = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO organizations
              (uuid, org_slug, name, legal_name, trade_name, base_currency, fiscal_year_start, timezone,
               status, inventory_costing_method, is_active, created_at)
            VALUES (?, ?, 'Test', 'Test', 'Test', 'USD', current_timestamp, 'UTC',
                    'ACTIVE', 'WEIGHTED_AVERAGE', true, current_timestamp)
            """.trimIndent(),
            orgId,
            "purchase-request-$orgId",
        )
        jdbc.update(
            """
            INSERT INTO users (uuid, username, email, first_name, last_name, password_hash, organization_id)
            VALUES (?, ?, ?, 'Test', 'User', 'unused', ?)
            """.trimIndent(),
            userId,
            userId.toString(),
            "$userId@example.com",
            orgId,
        )
        jdbc.update(
            "INSERT INTO products (id, sku, name, list_price, price_currency, organization_id) VALUES (?, 'FILTER', 'Filter', 50, 'USD', ?)",
            productId,
            orgId,
        )
        val request =
            service.createPurchaseRequest(
                CreatePurchaseRequestRequest(
                    lines =
                        listOf(
                            CreatePurchaseRequestLineRequest(productId, BigDecimal.ONE),
                            CreatePurchaseRequestLineRequest(productId, BigDecimal.TWO),
                        ),
                ),
                orgId,
                userId,
            )
        entityManager.flush()
        entityManager.clear()

        val saved = service.getPurchaseRequest(request.id, orgId)
        assertThat(saved.lines.map { it.lineNumber }).containsExactly(1, 2)
        assertThat(saved.lines.map { it.purchaseRequest.id }).containsExactly(request.id, request.id)
    }
}
