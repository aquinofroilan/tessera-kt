package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.crm.dto.CreatePipelineStageRequest
import com.aquinofroilan.tessera.domain.crm.dto.UpdatePipelineStageRequest
import com.aquinofroilan.tessera.domain.crm.model.Pipeline
import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import com.aquinofroilan.tessera.domain.crm.repository.PipelineStageRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

@Service
class PipelineStageService(
    private val pipelineStageRepository: PipelineStageRepository,
    private val pipelines: PipelineService,
) {
    @Transactional
    fun createStage(
        request: CreatePipelineStageRequest,
        organizationId: UUID,
        pipelineId: UUID? = null,
    ): PipelineStage {
        val code = request.code.trim().uppercase()
        if (code.isBlank()) throw BusinessRuleException("Code cannot be blank")
        if (request.isWon && request.isLost) {
            throw BusinessRuleException("A stage cannot be both won and lost")
        }
        val pipeline = resolvePipeline(organizationId, pipelineId)
        if (!pipeline.isActive) throw BusinessRuleException("Pipeline '${pipeline.name}' is inactive")
        if (pipelineStageRepository.existsByPipelineIdAndCode(pipeline.id, code)) {
            throw BusinessRuleException("Pipeline stage with code '$code' already exists in this pipeline")
        }
        val nextSort =
            request.sortOrder
                ?: (
                    (
                        pipelineStageRepository
                            .findByPipelineIdOrderBySortOrderAscIdAsc(pipeline.id)
                            .maxOfOrNull { it.sortOrder } ?: 0
                    ) + 10
                )
        val stage =
            PipelineStage(
                organizationId = organizationId,
                pipeline = pipeline,
                code = code,
                name = request.name.trim(),
                description = request.description,
                sortOrder = nextSort,
                probabilityPct = request.probabilityPct ?: BigDecimal.ZERO,
                isWon = request.isWon,
                isLost = request.isLost,
            )
        return try {
            pipelineStageRepository.saveAndFlush(stage)
        } catch (e: DataIntegrityViolationException) {
            throw BusinessRuleException("Pipeline stage with code '$code' already exists in this pipeline")
        }
    }

    fun getStage(
        id: UUID,
        organizationId: UUID,
    ): PipelineStage {
        val s =
            pipelineStageRepository.findById(id).orElseThrow {
                ResourceNotFoundException("Pipeline stage not found: $id")
            }
        if (s.organizationId != organizationId) {
            throw ResourceNotFoundException("Pipeline stage not found: $id")
        }
        return s
    }

    fun listStages(
        organizationId: UUID,
        activeOnly: Boolean,
        pipelineId: UUID? = null,
    ): List<PipelineStage> {
        val pipeline = resolvePipeline(organizationId, pipelineId)
        if (activeOnly && !pipeline.isActive) return emptyList()
        return pipelineStageRepository
            .findByPipelineIdOrderBySortOrderAscIdAsc(pipeline.id)
            .filter { !activeOnly || it.isActive }
    }

    fun getScopedStage(
        id: UUID,
        organizationId: UUID,
        pipelineId: UUID?,
    ): PipelineStage {
        val pipeline = resolvePipeline(organizationId, pipelineId)
        val stage = getStage(id, organizationId)
        if (stage.pipeline.id != pipeline.id) {
            throw ResourceNotFoundException("Pipeline stage not found: $id")
        }
        return stage
    }

    fun resolvePipeline(
        organizationId: UUID,
        pipelineId: UUID?,
    ): Pipeline = pipelineId?.let { pipelines.get(it, organizationId) } ?: pipelines.defaultPipeline(organizationId)

    fun pipelinesByStage(
        organizationId: UUID,
        stageIds: Collection<UUID>,
    ): Map<UUID, Pipeline> =
        pipelineStageRepository.findByOrganizationIdAndIdIn(organizationId, stageIds).associate { it.id to it.pipeline }

    @Transactional
    fun updateStage(
        id: UUID,
        request: UpdatePipelineStageRequest,
        organizationId: UUID,
        pipelineId: UUID? = null,
    ): PipelineStage {
        val s = getScopedStage(id, organizationId, pipelineId)
        val nextWon = request.isWon ?: s.isWon
        val nextLost = request.isLost ?: s.isLost
        if (nextWon && nextLost) {
            throw BusinessRuleException("A stage cannot be both won and lost")
        }
        return pipelineStageRepository.save(
            s.copy(
                name = request.name?.trim() ?: s.name,
                description = request.description ?: s.description,
                sortOrder = request.sortOrder ?: s.sortOrder,
                probabilityPct = request.probabilityPct ?: s.probabilityPct,
                isWon = nextWon,
                isLost = nextLost,
                isActive = request.isActive ?: s.isActive,
            ),
        )
    }

    @Transactional
    fun deactivateStage(
        id: UUID,
        organizationId: UUID,
        pipelineId: UUID? = null,
    ): PipelineStage {
        val s = getScopedStage(id, organizationId, pipelineId)
        if (!s.isActive) {
            throw BusinessRuleException("Pipeline stage '${s.code}' is already inactive")
        }
        return pipelineStageRepository.save(s.copy(isActive = false))
    }
}
