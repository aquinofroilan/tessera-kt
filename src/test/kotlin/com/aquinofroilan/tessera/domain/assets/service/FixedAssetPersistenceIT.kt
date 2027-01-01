package com.aquinofroilan.tessera.domain.assets.service

import com.aquinofroilan.tessera.domain.assets.dto.CreateFixedAssetRequest
import com.aquinofroilan.tessera.domain.assets.dto.UpdateFixedAssetRequest
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FixedAssetPersistenceIT {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var service: FixedAssetService

    @Autowired
    private lateinit var entityManager: EntityManager

    @Test
    fun `asset creation and update persist GL account UUIDs`() {
        val orgId = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO organizations
              (uuid, org_slug, name, legal_name, trade_name, base_currency, fiscal_year_start, timezone,
               status, inventory_costing_method, is_active, created_at)
            VALUES (?, ?, 'Test', 'Test', 'Test', 'USD', current_timestamp, 'UTC',
                    'ACTIVE', 'WEIGHTED_AVERAGE', true, current_timestamp)
            """.trimIndent(),
            orgId,
            "fixed-asset-$orgId",
        )
        val assetAccount = UUID.randomUUID()
        val accumulatedAccount = UUID.randomUUID()
        val expenseAccount = UUID.randomUUID()
        val replacementExpenseAccount = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO accounts (id, code, name, type, organization_id)
            VALUES (?, '1500', 'Fixed assets', 'ASSET', ?),
                   (?, '1590', 'Accumulated depreciation', 'ASSET', ?),
                   (?, '5500', 'Depreciation expense', 'EXPENSE', ?),
                   (?, '5510', 'Equipment depreciation expense', 'EXPENSE', ?)
            """.trimIndent(),
            assetAccount,
            orgId,
            accumulatedAccount,
            orgId,
            expenseAccount,
            orgId,
            replacementExpenseAccount,
            orgId,
        )
        val asset =
            service.createAsset(
                CreateFixedAssetRequest(
                    name = "Dry vacuum pump",
                    acquisitionDate = LocalDate.of(2026, 12, 18),
                    acquisitionCost = BigDecimal("34000.00"),
                    usefulLifeMonths = 60,
                    assetAccountId = assetAccount,
                    accumulatedDepreciationAccountId = accumulatedAccount,
                    depreciationExpenseAccountId = expenseAccount,
                ),
                orgId,
            )
        entityManager.flush()
        entityManager.clear()

        val created = service.getAsset(asset.id, orgId)
        assertThat(created.assetAccountId).isEqualTo(assetAccount)
        assertThat(created.accumulatedDepreciationAccountId).isEqualTo(accumulatedAccount)
        assertThat(created.depreciationExpenseAccountId).isEqualTo(expenseAccount)

        service.updateAsset(asset.id, UpdateFixedAssetRequest(depreciationExpenseAccountId = replacementExpenseAccount), orgId)
        entityManager.flush()
        entityManager.clear()

        val updated = service.getAsset(asset.id, orgId)
        assertThat(updated.assetAccountId).isEqualTo(assetAccount)
        assertThat(updated.accumulatedDepreciationAccountId).isEqualTo(accumulatedAccount)
        assertThat(updated.depreciationExpenseAccountId).isEqualTo(replacementExpenseAccount)
    }
}
