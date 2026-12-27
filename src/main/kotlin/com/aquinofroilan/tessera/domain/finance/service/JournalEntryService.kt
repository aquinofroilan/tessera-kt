package com.aquinofroilan.tessera.domain.finance.service

import com.aquinofroilan.tessera.domain.finance.dto.AccountBalanceResponse
import com.aquinofroilan.tessera.domain.finance.dto.CreateJournalEntryRequest
import com.aquinofroilan.tessera.domain.finance.dto.JournalEntryLineRequest
import com.aquinofroilan.tessera.domain.finance.dto.TrialBalanceResponse
import com.aquinofroilan.tessera.domain.finance.model.JournalEntry
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryLine
import com.aquinofroilan.tessera.domain.finance.model.JournalEntrySource
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryStatus
import com.aquinofroilan.tessera.domain.finance.model.JournalEntryType
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.finance.repository.AccountTotals
import com.aquinofroilan.tessera.domain.finance.repository.JournalEntryRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@Service
class JournalEntryService(
    private val journalEntryRepository: JournalEntryRepository,
    private val accountRepository: AccountRepository,
    private val fiscalYearService: FiscalYearService,
    private val entryNumberGenerator: JournalEntryNumberGenerator,
) {
    @Transactional
    fun createJournalEntry(
        request: CreateJournalEntryRequest,
        organizationId: java.util.UUID,
        createdBy: java.util.UUID,
    ): JournalEntry {
        if (request.lines.size < 2) {
            throw BusinessRuleException("Journal entry must have at least 2 line items")
        }

        request.lines.forEach { line ->
            if (line.debit.compareTo(BigDecimal.ZERO) < 0 || line.credit.compareTo(BigDecimal.ZERO) < 0) {
                throw BusinessRuleException("Debit and credit amounts must not be negative")
            }
            val hasDebit = line.debit.compareTo(BigDecimal.ZERO) > 0
            val hasCredit = line.credit.compareTo(BigDecimal.ZERO) > 0
            if (hasDebit && hasCredit) {
                throw BusinessRuleException("A line item cannot have both debit and credit")
            }
            if (!hasDebit && !hasCredit) {
                throw BusinessRuleException("A line item must have either a debit or credit amount")
            }
        }

        val totalDebits = request.lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.debit) }
        val totalCredits = request.lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.credit) }
        if (totalDebits.compareTo(totalCredits) != 0) {
            throw BusinessRuleException(
                "Journal entry must balance: debits ($totalDebits) != credits ($totalCredits)",
            )
        }

        val accountIds = request.lines.map { it.accountId }.distinct()
        val accounts = accountRepository.findAllById(accountIds).associateBy { it.id }

        val lines =
            request.lines.mapIndexed { index, lineReq ->
                val account =
                    accounts[lineReq.accountId]
                        ?: throw BusinessRuleException("Account '${lineReq.accountId}' not found")
                if (account.organizationId != organizationId) {
                    throw BusinessRuleException("Account '${lineReq.accountId}' not found")
                }
                if (!account.isActive) {
                    throw BusinessRuleException("Account '${account.code}' is inactive")
                }

                JournalEntryLine(
                    lineNumber = index + 1,
                    accountId = account.id,
                    accountCode = account.code,
                    accountName = account.name,
                    costCenterId = lineReq.costCenterId,
                    debit = lineReq.debit,
                    credit = lineReq.credit,
                    description = lineReq.description,
                )
            }

        validateFiscalPeriodOpen(organizationId, request.date)

        return entryNumberGenerator.saveWithRetry(organizationId) { entryNumber ->
            JournalEntry(
                entryNumber = entryNumber,
                date = request.date,
                description = request.description,
                type = request.type ?: com.aquinofroilan.tessera.domain.finance.model.JournalEntryType.ACTUAL,
                organizationId = organizationId,
                status = JournalEntryStatus.DRAFT,
                lines = lines,
                createdBy = createdBy,
                sourceReference = request.sourceReference,
            )
        }
    }

    @Transactional
    fun createSystemEntry(
        date: LocalDate,
        description: String,
        organizationId: java.util.UUID,
        lines: List<JournalEntryLine>,
        sourceReference: String,
        createdBy: java.util.UUID,
    ): JournalEntry {
        if (lines.isEmpty()) {
            throw BusinessRuleException("System journal entry must have at least one line item")
        }

        lines.forEach { line ->
            if (line.debit.compareTo(BigDecimal.ZERO) < 0 || line.credit.compareTo(BigDecimal.ZERO) < 0) {
                throw BusinessRuleException("Debit and credit amounts must not be negative")
            }
            val hasDebit = line.debit.compareTo(BigDecimal.ZERO) > 0
            val hasCredit = line.credit.compareTo(BigDecimal.ZERO) > 0
            if (hasDebit && hasCredit) {
                throw BusinessRuleException("A line item cannot have both debit and credit")
            }
            if (!hasDebit && !hasCredit) {
                throw BusinessRuleException("A line item must have either a debit or credit amount")
            }
        }

        val totalDebits = lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.debit) }
        val totalCredits = lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.credit) }
        if (totalDebits.compareTo(totalCredits) != 0) {
            throw BusinessRuleException("System journal entry is not balanced")
        }

        validateFiscalPeriodOpen(organizationId, date)

        val now = LocalDateTime.now(ZoneOffset.UTC)
        return entryNumberGenerator.saveWithRetry(organizationId) { entryNumber ->
            JournalEntry(
                entryNumber = entryNumber,
                date = date,
                description = description,
                organizationId = organizationId,
                status = JournalEntryStatus.POSTED,
                source = JournalEntrySource.SYSTEM,
                sourceReference = sourceReference,
                lines = lines,
                createdBy = createdBy,
                postedAt = now,
            )
        }
    }

    // The caller holds the PO row lock until both the release and cancellation commit.
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    fun releasePurchaseOrderEncumbrance(
        orderId: java.util.UUID,
        organizationId: java.util.UUID,
        userId: java.util.UUID,
    ) {
        val original =
            journalEntryRepository
                .findByOrganizationIdAndSourceReference(organizationId, "PO-ENC-$orderId")
                .singleOrNull { it.status == JournalEntryStatus.POSTED && it.type == JournalEntryType.ENCUMBRANCE }
                ?: throw BusinessRuleException("Cannot identify a unique posted commitment for this purchase order")
        val reference = "PO-ENC-CANCEL-$orderId"
        if (journalEntryRepository.existsByOrganizationIdAndSourceReference(organizationId, reference)) {
            throw BusinessRuleException("A cancellation entry already exists for this purchase order")
        }
        val request =
            CreateJournalEntryRequest(
                date = LocalDate.now(ZoneOffset.UTC),
                description = "Release ${original.entryNumber} on purchase order cancellation",
                type = JournalEntryType.ENCUMBRANCE,
                sourceReference = reference,
                lines =
                    original.lines.map { line ->
                        JournalEntryLineRequest(
                            accountId = line.accountId,
                            costCenterId = line.costCenterId,
                            debit = line.credit,
                            credit = line.debit,
                            description = "Reverse ${original.entryNumber} line ${line.lineNumber}",
                        )
                    },
            )
        val release = createJournalEntry(request, organizationId, userId)
        postJournalEntry(release.id, organizationId)
    }

    @Transactional
    fun postJournalEntry(
        entryId: java.util.UUID,
        organizationId: java.util.UUID,
    ): JournalEntry {
        val entry = findEntry(entryId, organizationId)
        if (entry.status != JournalEntryStatus.DRAFT) {
            throw BusinessRuleException("Only draft entries can be posted")
        }

        val totalDebits = entry.lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.debit) }
        val totalCredits = entry.lines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.credit) }
        if (totalDebits.compareTo(totalCredits) != 0) {
            throw BusinessRuleException("Journal entry is not balanced")
        }

        validateFiscalPeriodOpen(organizationId, entry.date)

        entry.status = JournalEntryStatus.POSTED
        entry.postedAt = LocalDateTime.now(ZoneOffset.UTC)
        return journalEntryRepository.save(entry)
    }

    @Transactional
    fun voidJournalEntry(
        entryId: java.util.UUID,
        organizationId: java.util.UUID,
        reason: String,
    ): JournalEntry {
        val entry = findEntry(entryId, organizationId)
        if (entry.status != JournalEntryStatus.POSTED) {
            throw BusinessRuleException("Only posted entries can be voided")
        }

        val reversalDate = LocalDate.now(ZoneOffset.UTC)
        validateFiscalPeriodOpen(organizationId, reversalDate)

        val now = LocalDateTime.now(ZoneOffset.UTC)
        entry.status = JournalEntryStatus.VOIDED
        entry.voidedAt = now
        entry.voidReason = reason
        val voidedEntry = journalEntryRepository.save(entry)

        val reversedLines =
            entry.lines.map { line ->
                val originalDebit = line.debit
                val originalCredit = line.credit
                line.apply {
                    debit = originalCredit
                    credit = originalDebit
                }
            }

        entryNumberGenerator.saveWithRetry(organizationId) { reversingNumber ->
            JournalEntry(
                entryNumber = reversingNumber,
                date = reversalDate,
                description = "Reversal of ${entry.entryNumber}: $reason",
                organizationId = organizationId,
                status = JournalEntryStatus.POSTED,
                source = JournalEntrySource.SYSTEM,
                sourceReference = "VOID-${entry.id}",
                lines = reversedLines,
                createdBy = entry.createdBy,
                postedAt = now,
            )
        }

        return voidedEntry
    }

    fun getJournalEntry(
        entryId: java.util.UUID,
        organizationId: java.util.UUID,
    ): JournalEntry = findEntry(entryId, organizationId)

    fun listJournalEntries(
        organizationId: java.util.UUID,
        status: JournalEntryStatus? = null,
        startDate: LocalDate? = null,
        endDate: LocalDate? = null,
    ): List<JournalEntry> =
        when {
            status != null && startDate != null && endDate != null ->
                journalEntryRepository.findByOrganizationIdAndStatusAndDateBetween(organizationId, status, startDate, endDate)
            status != null && startDate != null ->
                journalEntryRepository.findByOrganizationIdAndStatusAndDateGreaterThanEqual(organizationId, status, startDate)
            status != null && endDate != null ->
                journalEntryRepository.findByOrganizationIdAndStatusAndDateLessThanEqual(organizationId, status, endDate)
            status != null ->
                journalEntryRepository.findByOrganizationIdAndStatus(organizationId, status)
            startDate != null && endDate != null ->
                journalEntryRepository.findByOrganizationIdAndDateBetween(organizationId, startDate, endDate)
            startDate != null ->
                journalEntryRepository.findByOrganizationIdAndDateGreaterThanEqual(organizationId, startDate)
            endDate != null ->
                journalEntryRepository.findByOrganizationIdAndDateLessThanEqual(organizationId, endDate)
            else ->
                journalEntryRepository.findByOrganizationId(organizationId)
        }

    fun getAccountBalance(
        accountId: java.util.UUID,
        organizationId: java.util.UUID,
        asOfDate: LocalDate? = null,
    ): AccountBalanceResponse {
        val account =
            accountRepository.findById(accountId).orElseThrow {
                ResourceNotFoundException("Account not found")
            }
        if (account.organizationId != organizationId) {
            throw ResourceNotFoundException("Account not found")
        }

        val totals =
            journalEntryRepository
                .aggregateAccountTotals(organizationId, listOf(accountId), null, asOfDate)
                .getOrDefault(accountId, AccountTotals(BigDecimal.ZERO, BigDecimal.ZERO))

        return AccountBalanceResponse(
            accountId = account.id,
            accountCode = account.code,
            accountName = account.name,
            accountType = account.type.name,
            totalDebits = totals.totalDebits,
            totalCredits = totals.totalCredits,
            balance = account.type.signedBalance(totals.totalDebits, totals.totalCredits),
        )
    }

    fun getTrialBalance(
        organizationId: java.util.UUID,
        asOfDate: LocalDate? = null,
    ): TrialBalanceResponse {
        val allAccounts = accountRepository.findByOrganizationIdAndIsActive(organizationId, true)
        if (allAccounts.isEmpty()) {
            return TrialBalanceResponse(
                accounts = emptyList(),
                totalDebits = BigDecimal.ZERO,
                totalCredits = BigDecimal.ZERO,
                asOfDate = asOfDate?.toString(),
            )
        }
        val totals =
            journalEntryRepository.aggregateAccountTotals(
                organizationId = organizationId,
                accountIds = allAccounts.map { it.id },
                startDate = null,
                endDate = asOfDate,
            )

        val accountBalances =
            allAccounts
                .map { account ->
                    val t = totals.getOrDefault(account.id, AccountTotals(BigDecimal.ZERO, BigDecimal.ZERO))
                    AccountBalanceResponse(
                        accountId = account.id,
                        accountCode = account.code,
                        accountName = account.name,
                        accountType = account.type.name,
                        totalDebits = t.totalDebits,
                        totalCredits = t.totalCredits,
                        balance = account.type.signedBalance(t.totalDebits, t.totalCredits),
                    )
                }.sortedBy { it.accountCode }

        val grandTotalDebits = accountBalances.fold(BigDecimal.ZERO) { sum, ab -> sum.add(ab.totalDebits) }
        val grandTotalCredits = accountBalances.fold(BigDecimal.ZERO) { sum, ab -> sum.add(ab.totalCredits) }

        return TrialBalanceResponse(
            accounts = accountBalances,
            totalDebits = grandTotalDebits,
            totalCredits = grandTotalCredits,
            asOfDate = asOfDate?.toString(),
        )
    }

    private fun findEntry(
        entryId: java.util.UUID,
        organizationId: java.util.UUID,
    ): JournalEntry {
        val entry =
            journalEntryRepository.findById(entryId).orElseThrow {
                ResourceNotFoundException("Journal entry not found")
            }
        if (entry.organizationId != organizationId) {
            throw ResourceNotFoundException("Journal entry not found")
        }
        return entry
    }

    private fun validateFiscalPeriodOpen(
        organizationId: java.util.UUID,
        date: LocalDate,
    ) = fiscalYearService.validatePeriodOpen(organizationId, date)
}
