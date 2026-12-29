package com.aquinofroilan.tessera.domain.crm.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "crm_lead_sources")
data class LeadSource(
    @Id
    val id: UUID = UUID.ofEpochMillis(System.currentTimeMillis()),
    @Column(name = "organization_id", nullable = false, updatable = false)
    val organizationId: UUID,
    @Column(nullable = false, length = 120)
    var name: String,
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
)
