package com.aquinofroilan.tessera.domain.crm.model

import com.aquinofroilan.tessera.domain.auth.model.User
import com.aquinofroilan.tessera.domain.organization.model.Organizations
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.Immutable
import java.time.Instant
import java.util.UUID

@Entity
@Immutable
@Table(name = "crm_opportunity_stage_history")
class OpportunityStageEvent(
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    val organization: Organizations,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "opportunity_id", nullable = false, updatable = false)
    val opportunity: Opportunity,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_stage_id", updatable = false)
    val fromStage: PipelineStage?,
    val fromStageName: String?,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_stage_id", nullable = false, updatable = false)
    val toStage: PipelineStage,
    val toStageName: String,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "changed_by", nullable = false, updatable = false)
    val changedBy: User,
    val changedAt: Instant = Instant.now(),
    @Id
    val id: UUID = UUID.ofEpochMillis(System.currentTimeMillis()),
)
