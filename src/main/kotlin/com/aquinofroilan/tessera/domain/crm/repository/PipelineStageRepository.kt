package com.aquinofroilan.tessera.domain.crm.repository

import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.Optional
import java.util.UUID

@Repository
interface PipelineStageRepository : JpaRepository<PipelineStage, UUID> {
    @EntityGraph(attributePaths = ["pipeline"])
    override fun findById(id: UUID): Optional<PipelineStage>

    @EntityGraph(attributePaths = ["pipeline"])
    fun findByPipelineIdOrderBySortOrderAscIdAsc(pipelineId: UUID): List<PipelineStage>

    fun existsByPipelineIdAndCode(
        pipelineId: UUID,
        code: String,
    ): Boolean

    @EntityGraph(attributePaths = ["pipeline"])
    fun findByOrganizationIdAndIdIn(
        organizationId: UUID,
        ids: Collection<UUID>,
    ): List<PipelineStage>
}
