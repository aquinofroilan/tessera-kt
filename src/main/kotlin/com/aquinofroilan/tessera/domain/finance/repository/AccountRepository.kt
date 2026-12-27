package com.aquinofroilan.tessera.domain.finance.repository

import com.aquinofroilan.tessera.domain.finance.model.Account
import com.aquinofroilan.tessera.domain.finance.model.AccountType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.Optional

@Repository
interface AccountRepository : JpaRepository<Account, java.util.UUID> {
    @Query(
        """
        SELECT a FROM Account a
        WHERE a.organizationId = :organizationId
          AND a.isActive = true
          AND a.type = :assetType
          AND (a.code IN ('1000', '1010') OR EXISTS (
              SELECT b.id FROM BankAccount b
              WHERE b.organizationId = a.organizationId
                AND b.glAccountId = a.id
                AND b.isActive = true
          ))
        ORDER BY a.code
        """,
    )
    fun findBillFundingAccounts(
        organizationId: java.util.UUID,
        assetType: AccountType,
    ): List<Account>

    fun findByOrganizationId(organizationId: java.util.UUID): List<Account>

    fun findByOrganizationIdAndType(
        organizationId: java.util.UUID,
        type: AccountType,
    ): List<Account>

    fun findByOrganizationIdAndParentId(
        organizationId: java.util.UUID,
        parentId: java.util.UUID,
    ): List<Account>

    fun findByOrganizationIdAndTypeAndParentId(
        organizationId: java.util.UUID,
        type: AccountType,
        parentId: java.util.UUID,
    ): List<Account>

    fun findByOrganizationIdAndIsActive(
        organizationId: java.util.UUID,
        isActive: Boolean,
    ): List<Account>

    fun findByOrganizationIdAndTypeAndIsActive(
        organizationId: java.util.UUID,
        type: AccountType,
        isActive: Boolean,
    ): List<Account>

    fun findByOrganizationIdAndParentIdAndIsActive(
        organizationId: java.util.UUID,
        parentId: java.util.UUID,
        isActive: Boolean,
    ): List<Account>

    fun findByOrganizationIdAndTypeAndParentIdAndIsActive(
        organizationId: java.util.UUID,
        type: AccountType,
        parentId: java.util.UUID,
        isActive: Boolean,
    ): List<Account>

    fun findByOrganizationIdAndCode(
        organizationId: java.util.UUID,
        code: String,
    ): Optional<Account>

    fun existsByOrganizationIdAndCode(
        organizationId: java.util.UUID,
        code: String,
    ): Boolean

    fun existsByOrganizationIdAndParentId(
        organizationId: java.util.UUID,
        parentId: java.util.UUID,
    ): Boolean

    fun existsByOrganizationIdAndParentIdAndIsActive(
        organizationId: java.util.UUID,
        parentId: java.util.UUID,
        isActive: Boolean,
    ): Boolean
}
