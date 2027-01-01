package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.crm.model.Pipeline
import com.aquinofroilan.tessera.domain.crm.repository.PipelineRepository
import com.aquinofroilan.tessera.domain.organization.repository.OrganizationRepository
import com.aquinofroilan.tessera.exception.BusinessRuleException
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class PipelineService(
    private val pipelines: PipelineRepository,
    private val organizations: OrganizationRepository,
) {
    @Transactional
    fun defaultPipeline(organizationId: UUID): Pipeline {
        pipelines.findByOrganizationUuidAndIsDefaultTrue(organizationId)?.let { return it }
        pipelines.insertDefault(organizationId)
        return checkNotNull(pipelines.findByOrganizationUuidAndIsDefaultTrue(organizationId))
    }

    @Transactional
    fun list(
        organizationId: UUID,
        activeOnly: Boolean,
    ): List<Pipeline> {
        defaultPipeline(organizationId)
        return pipelines
            .findByOrganizationUuidOrderByIsDefaultDescNameAsc(organizationId)
            .filter { !activeOnly || it.isActive }
    }

    fun get(
        id: UUID,
        organizationId: UUID,
    ): Pipeline =
        pipelines.findByIdAndOrganizationUuid(id, organizationId)
            ?: throw ResourceNotFoundException("Pipeline not found: $id")

    @Transactional
    fun create(
        organizationId: UUID,
        name: String,
    ): Pipeline {
        defaultPipeline(organizationId)
        return save(Pipeline(organization = organizations.getReferenceById(organizationId), name = cleanName(name)))
    }

    @Transactional
    fun update(
        id: UUID,
        organizationId: UUID,
        name: String?,
        active: Boolean?,
    ): Pipeline {
        val pipeline = get(id, organizationId)
        if (pipeline.isDefault && active == false) throw BusinessRuleException("The default pipeline cannot be deactivated")
        if (name != null) pipeline.name = cleanName(name)
        if (active != null) pipeline.isActive = active
        return save(pipeline)
    }

    private fun cleanName(name: String): String = name.trim().ifBlank { throw BusinessRuleException("Pipeline name cannot be blank") }

    private fun save(pipeline: Pipeline): Pipeline =
        try {
            pipelines.saveAndFlush(pipeline)
        } catch (e: DataIntegrityViolationException) {
            throw BusinessRuleException("Pipeline name '${pipeline.name}' already exists in this organization", e)
        }
}
