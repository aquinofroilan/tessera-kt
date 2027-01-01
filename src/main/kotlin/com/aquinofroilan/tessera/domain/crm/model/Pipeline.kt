package com.aquinofroilan.tessera.domain.crm.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "crm_pipelines")
class Pipeline(
    @Column(updatable = false)
    val organizationId: UUID,
    var name: String,
    @Column(updatable = false)
    val isDefault: Boolean = false,
    var isActive: Boolean = true,
    @Id
    val id: UUID = UUID.ofEpochMillis(System.currentTimeMillis()),
)
