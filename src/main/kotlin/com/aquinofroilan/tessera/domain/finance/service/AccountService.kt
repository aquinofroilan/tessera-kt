package com.aquinofroilan.tessera.domain.finance.service

import com.aquinofroilan.tessera.domain.finance.dto.CreateAccountRequest
import com.aquinofroilan.tessera.domain.finance.dto.UpdateAccountRequest
import com.aquinofroilan.tessera.domain.finance.model.Account
import com.aquinofroilan.tessera.domain.finance.model.AccountType
import com.aquinofroilan.tessera.domain.finance.repository.AccountRepository
import com.aquinofroilan.tessera.domain.organization.model.AuditAction
import com.aquinofroilan.tessera.domain.organization.model.AuditCategory
import com.aquinofroilan.tessera.domain.organization.service.OrganizationAuditService
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.slf4j.LoggerFactory
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.Locale

@Service
class AccountService(
    private val accountRepository: AccountRepository,
    private val auditService: OrganizationAuditService,
) {
    private val log = LoggerFactory.getLogger(AccountService::class.java)

    @Transactional
    fun createAccount(
        request: CreateAccountRequest,
        organizationId: java.util.UUID,
    ): Account {
        val type =
            try {
                AccountType.valueOf(request.type.uppercase(Locale.ROOT))
            } catch (e: IllegalArgumentException) {
                throw BusinessRuleException(
                    "Invalid account type '${request.type}'. Must be one of: ${AccountType.entries.joinToString()}",
                )
            }

        if (request.parentId != null) {
            val parent =
                accountRepository.findById(request.parentId).orElseThrow {
                    BusinessRuleException("Parent account not found")
                }
            if (parent.organizationId != organizationId) {
                throw BusinessRuleException("Parent account not found")
            }
            if (parent.type != type) {
                throw BusinessRuleException("Parent account must be the same type")
            }
        }

        val account =
            Account(
                code = request.code,
                name = request.name,
                description = request.description,
                type = type,
                parentId = request.parentId,
                organizationId = organizationId,
            )
        val created =
            try {
                accountRepository.save(account)
            } catch (e: DuplicateKeyException) {
                throw BusinessRuleException("Account code '${request.code}' already exists in this organization", e)
            }
        auditAccount(created, AuditAction.ACCOUNT_CREATED, oldValue = null)
        return created
    }

    @Transactional
    fun updateAccount(
        accountId: java.util.UUID,
        request: UpdateAccountRequest,
        organizationId: java.util.UUID,
    ): Account {
        val account =
            accountRepository.findById(accountId).orElseThrow {
                ResourceNotFoundException("Account not found")
            }
        if (account.organizationId != organizationId) {
            throw ResourceNotFoundException("Account not found")
        }
        if (request.name != null && request.name.isBlank()) {
            throw BusinessRuleException("Account name must not be blank")
        }

        val oldValue = account.toAuditSnapshot()
        account.apply {
            name = request.name ?: account.name
            description = request.description ?: account.description
        }
        val updated = accountRepository.save(account)
        auditAccount(updated, AuditAction.ACCOUNT_UPDATED, oldValue)
        return updated
    }

    fun getAccount(
        accountId: java.util.UUID,
        organizationId: java.util.UUID,
    ): Account {
        val account =
            accountRepository.findById(accountId).orElseThrow {
                ResourceNotFoundException("Account not found")
            }
        if (account.organizationId != organizationId) {
            throw ResourceNotFoundException("Account not found")
        }
        return account
    }

    fun listAccounts(
        organizationId: java.util.UUID,
        type: AccountType? = null,
        parentId: java.util.UUID? = null,
        activeOnly: Boolean = false,
    ): List<Account> =
        when {
            type != null && parentId != null && activeOnly ->
                accountRepository.findByOrganizationIdAndTypeAndParentIdAndIsActive(organizationId, type, parentId, true)
            type != null && parentId != null -> accountRepository.findByOrganizationIdAndTypeAndParentId(organizationId, type, parentId)
            type != null && activeOnly -> accountRepository.findByOrganizationIdAndTypeAndIsActive(organizationId, type, true)
            type != null -> accountRepository.findByOrganizationIdAndType(organizationId, type)
            parentId != null && activeOnly -> accountRepository.findByOrganizationIdAndParentIdAndIsActive(organizationId, parentId, true)
            parentId != null -> accountRepository.findByOrganizationIdAndParentId(organizationId, parentId)
            activeOnly -> accountRepository.findByOrganizationIdAndIsActive(organizationId, true)
            else -> accountRepository.findByOrganizationId(organizationId)
        }

    @Transactional
    fun activateAccount(
        accountId: java.util.UUID,
        organizationId: java.util.UUID,
    ): Account {
        val account =
            accountRepository.findById(accountId).orElseThrow {
                ResourceNotFoundException("Account not found")
            }
        if (account.organizationId != organizationId) {
            throw ResourceNotFoundException("Account not found")
        }
        val oldValue = account.toAuditSnapshot()
        account.isActive = true
        val activated = accountRepository.save(account)
        auditAccount(activated, AuditAction.ACCOUNT_ACTIVATED, oldValue)
        return activated
    }

    @Transactional
    fun deleteAccount(
        accountId: java.util.UUID,
        organizationId: java.util.UUID,
    ) {
        val account =
            accountRepository.findById(accountId).orElseThrow {
                ResourceNotFoundException("Account not found")
            }
        if (account.organizationId != organizationId) {
            throw ResourceNotFoundException("Account not found")
        }
        if (account.isSystemAccount) {
            throw BusinessRuleException("System accounts cannot be deleted")
        }
        if (accountRepository.existsByOrganizationIdAndParentIdAndIsActive(organizationId, accountId, true)) {
            throw BusinessRuleException("Cannot delete account with child accounts")
        }
        val oldValue = account.toAuditSnapshot()
        account.isActive = false
        val deactivated = accountRepository.save(account)
        auditAccount(deactivated, AuditAction.ACCOUNT_DEACTIVATED, oldValue)
    }

    @Transactional
    fun seedDefaultAccounts(organizationId: java.util.UUID) {
        val defaults =
            listOf(
                Account(code = "1000", name = "Cash", type = AccountType.ASSET, organizationId = organizationId, isSystemAccount = true),
                Account(
                    code = "1100",
                    name = "Accounts Receivable",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "1200",
                    name = "Inventory",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "1250",
                    name = "Work-in-Process Inventory",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "1300",
                    name = "Prepaid Expenses",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "1500",
                    name = "Fixed Assets",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2000",
                    name = "Accounts Payable",
                    type = AccountType.LIABILITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2100",
                    name = "Accrued Expenses",
                    type = AccountType.LIABILITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2200",
                    name = "Short-term Loans",
                    type = AccountType.LIABILITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2300",
                    name = "Sales Tax Payable",
                    type = AccountType.LIABILITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2310",
                    name = "Tax Input Credits",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2500",
                    name = "Long-term Debt",
                    type = AccountType.LIABILITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "3000",
                    name = "Owner's Equity",
                    type = AccountType.EQUITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "3100",
                    name = "Retained Earnings",
                    type = AccountType.EQUITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "4000",
                    name = "Sales Revenue",
                    type = AccountType.REVENUE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "4100",
                    name = "Service Revenue",
                    type = AccountType.REVENUE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "4200",
                    name = "Other Income",
                    type = AccountType.REVENUE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "5000",
                    name = "Cost of Goods Sold",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "5100",
                    name = "Salaries & Wages",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "5200",
                    name = "Rent Expense",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "5300",
                    name = "Utilities",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "5400",
                    name = "Office Supplies",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "5500",
                    name = "Depreciation",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "1010",
                    name = "Cash on Hand / Cash in Bank",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "1400",
                    name = "Input VAT / Tax Receivable",
                    type = AccountType.ASSET,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2150",
                    name = "Inventory Received Not Invoiced (GR/IR)",
                    type = AccountType.LIABILITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "2160",
                    name = "Purchase Order Encumbrances",
                    type = AccountType.LIABILITY,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "6000",
                    name = "General & Operating Expenses",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
                Account(
                    code = "6100",
                    name = "Equipment & Maintenance Expense",
                    type = AccountType.EXPENSE,
                    organizationId = organizationId,
                    isSystemAccount = true,
                ),
            )
        val missing =
            defaults.filterNot { account ->
                accountRepository.existsByOrganizationIdAndCode(organizationId, account.code)
            }
        if (missing.isNotEmpty()) {
            accountRepository.saveAll(missing)
            log.info("Seeded {} missing default accounts for org: {}", missing.size, organizationId)
        }
    }

    private fun auditAccount(
        account: Account,
        action: AuditAction,
        oldValue: Any?,
    ) {
        auditService.logEvent(
            organizationId = account.organizationId,
            action = action.name,
            category = AuditCategory.FINANCE,
            entityType = "ACCOUNT",
            entityId = account.id.toString(),
            oldValue = oldValue,
            newValue = account.toAuditSnapshot(),
        )
    }

    private fun Account.toAuditSnapshot(): Map<String, Any?> =
        mapOf(
            "id" to id,
            "code" to code,
            "name" to name,
            "description" to description,
            "type" to type.name,
            "parentId" to parentId,
            "organizationId" to organizationId,
            "isActive" to isActive,
            "isSystemAccount" to isSystemAccount,
        )
}
