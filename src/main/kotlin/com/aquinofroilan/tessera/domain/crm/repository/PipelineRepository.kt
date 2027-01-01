package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.Pipeline
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface PipelineRepository : JpaRepository<Pipeline, UUID> {
    fun findByIdAndOrganizationUuid(
        id: UUID,
        organizationId: UUID,
    ): Pipeline?

    fun findByOrganizationUuidAndIsDefaultTrue(organizationId: UUID): Pipeline?

    fun findByOrganizationUuidOrderByIsDefaultDescNameAsc(organizationId: UUID): List<Pipeline>

    @Modifying
    @Query(
        value = """
            INSERT INTO crm_pipelines (organization_id, name, is_default)
            VALUES (:organizationId, 'Default', true)
            ON CONFLICT (organization_id) WHERE is_default DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertDefault(organizationId: UUID): Int
}
