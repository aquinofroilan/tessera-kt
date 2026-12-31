package com.aquinofroilan.tessera.domain.crm.model

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.Immutable
import java.time.Instant
import java.util.UUID

@Entity
@Immutable
@Table(name = "crm_opportunity_stage_history")
class OpportunityStageEvent(
    val organizationId: UUID,
    val opportunityId: UUID,
    val fromStageId: UUID?,
    val fromStageName: String?,
    val toStageId: UUID,
    val toStageName: String,
    val changedBy: UUID,
    val changedAt: Instant = Instant.now(),
    @Id
    val id: UUID = UUID.ofEpochMillis(System.currentTimeMillis()),
)
