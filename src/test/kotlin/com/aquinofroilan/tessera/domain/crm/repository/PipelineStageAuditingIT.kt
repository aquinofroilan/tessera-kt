package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import com.aquinofroilan.tessera.domain.crm.service.PipelineService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PipelineStageAuditingIT {
    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var pipelineStageRepository: PipelineStageRepository

    @Autowired
    private lateinit var pipelines: PipelineService

    @Test
    fun `creating a stage sets its audit timestamps and editing preserves its creation time`() {
        val organizationId = UUID.randomUUID()
        jdbcTemplate.update(
            """
            INSERT INTO organizations
              (uuid, org_slug, name, legal_name, trade_name, base_currency,
               fiscal_year_start, timezone, status, inventory_costing_method,
               is_active, created_at)
            VALUES (?, ?, ?, ?, ?, 'USD', current_timestamp, 'UTC',
                    'ACTIVE', 'WEIGHTED_AVERAGE', true, current_timestamp)
            """.trimIndent(),
            organizationId,
            "pipeline-$organizationId",
            "Pipeline organization",
            "Pipeline organization",
            "Pipeline organization",
        )

        val stage =
            pipelineStageRepository.saveAndFlush(
                PipelineStage(
                    organizationId = organizationId,
                    pipeline = pipelines.defaultPipeline(organizationId),
                    code = "DISCOVERY",
                    name = "Discovery",
                ),
            )
        val createdAt =
            jdbcTemplate.queryForObject(
                "SELECT created_at FROM crm_pipeline_stages WHERE id = ?",
                LocalDateTime::class.java,
                stage.id,
            )
        assertThat(createdAt).isNotNull()
        assertThat(stage.updatedAt).isNotNull()

        pipelineStageRepository.saveAndFlush(stage.copy(name = "Customer discovery"))

        val createdAtAfterUpdate =
            jdbcTemplate.queryForObject(
                "SELECT created_at FROM crm_pipeline_stages WHERE id = ? AND name = ?",
                LocalDateTime::class.java,
                stage.id,
                "Customer discovery",
            )
        assertThat(createdAtAfterUpdate).isEqualTo(createdAt)
    }
}
