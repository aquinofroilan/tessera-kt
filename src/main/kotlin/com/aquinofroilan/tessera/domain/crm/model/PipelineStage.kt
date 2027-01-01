package com.aquinofroilan.tessera.domain.crm.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(name = "crm_pipeline_stages")
@EntityListeners(AuditingEntityListener::class)
data class PipelineStage(
    @Id
    @Column(columnDefinition = "uuid")
    val id: UUID = UUID.ofEpochMillis(System.currentTimeMillis()),
    @Column(name = "organization_id", columnDefinition = "uuid")
    val organizationId: UUID,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pipeline_id", nullable = false, updatable = false)
    val pipeline: Pipeline,
    val code: String,
    val name: String,
    val description: String? = null,
    @Column(name = "sort_order")
    val sortOrder: Int = 0,
    @Column(name = "probability_pct")
    val probabilityPct: BigDecimal = BigDecimal.ZERO,
    @Column(name = "is_won")
    val isWon: Boolean = false,
    @Column(name = "is_lost")
    val isLost: Boolean = false,
    @Column(name = "is_active")
    val isActive: Boolean = true,
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime? = null,
    @LastModifiedDate
    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null,
)
