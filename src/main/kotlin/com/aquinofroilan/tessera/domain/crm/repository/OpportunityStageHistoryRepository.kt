package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.OpportunityStageEvent
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface OpportunityStageHistoryRepository : JpaRepository<OpportunityStageEvent, UUID> {
    fun findByOrganizationUuidAndOpportunityIdOrderByChangedAtDescIdDesc(
        organizationId: UUID,
        opportunityId: UUID,
        pageable: Pageable,
    ): Page<OpportunityStageEvent>
}
