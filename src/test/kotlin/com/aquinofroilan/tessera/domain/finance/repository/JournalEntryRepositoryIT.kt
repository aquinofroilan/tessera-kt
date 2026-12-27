package com.aquinofroilan.tessera.domain.finance.repository

import com.aquinofroilan.tessera.domain.finance.model.JournalEntry
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryLine
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryType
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
class JournalEntryRepositoryIT
    @Autowired
    constructor(
        private val repository: JournalEntryRepository,
        private val jdbc: JdbcTemplate,
        private val entityManager: EntityManager,
    ) {
        @Test
        fun `saving an encumbrance links both lines to the journal entry on insert`() {
            val org = UUID.randomUUID()
            val user = UUID.randomUUID()
            val expense = UUID.randomUUID()
            val reserve = UUID.randomUUID()
            jdbc.update(
                """
                INSERT INTO organizations (uuid, org_slug, name, legal_name, trade_name, base_currency,
                    fiscal_year_start, timezone, status, inventory_costing_method)
                VALUES (?, ?, 'Test', 'Test', 'Test', 'USD', current_timestamp, 'UTC', 'ACTIVE', 'WEIGHTED_AVERAGE')
                """.trimIndent(),
                org,
                "test-$org",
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
            val amount = BigDecimal("17000")
            val lines =
                listOf(
                    JournalEntryLine(lineNumber = 1, accountId = expense, accountCode = "6120", accountName = "Parts", debit = amount),
                    JournalEntryLine(lineNumber = 2, accountId = reserve, accountCode = "2900", accountName = "Reserve", credit = amount),
                )
            val entry =
                JournalEntry(
                    entryNumber = "JE-1",
                    date = LocalDate.now(),
                    description = "Purchase order encumbrance",
                    organizationId = org,
                    type = JournalEntryType.ENCUMBRANCE,
                    lines = lines,
                    createdBy = user,
                )

            repository.saveAndFlush(entry)
            entityManager.clear()

            val reloaded = repository.findById(entry.id).orElseThrow()
            assertThat(reloaded.lines.map { it.id }).containsExactlyElementsOf(lines.map { it.id })
        }
    }
