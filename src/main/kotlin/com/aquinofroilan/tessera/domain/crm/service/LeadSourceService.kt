package com.aquinofroilan.tessera.domain.crm.service

import com.aquinofroilan.tessera.domain.crm.model.LeadSource
import com.aquinofroilan.tessera.domain.crm.repository.LeadSourceRepository
import com.aquinofroilan.tessera.exception.ResourceNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class LeadSourceService(
    private val repository: LeadSourceRepository,
) {
    @Transactional(readOnly = true)
    fun list(
        organizationId: UUID,
        activeOnly: Boolean,
    ): List<LeadSource> =
        if (activeOnly) {
            repository.findByOrganizationIdAndIsActiveTrueOrderByName(organizationId)
        } else {
            repository.findByOrganizationIdOrderByName(organizationId)
        }

    @Transactional
    fun create(
        organizationId: UUID,
        name: String,
    ): LeadSource = repository.save(LeadSource(organizationId = organizationId, name = name.trim()))

    @Transactional
    fun rename(
        organizationId: UUID,
        id: UUID,
        name: String,
    ): LeadSource = getForUpdate(organizationId, id).apply { this.name = name.trim() }

    @Transactional
    fun deactivate(
        organizationId: UUID,
        id: UUID,
    ): LeadSource = getForUpdate(organizationId, id).apply { isActive = false }

    @Transactional(propagation = Propagation.MANDATORY)
    fun getForUpdate(
        organizationId: UUID,
        id: UUID,
    ): LeadSource =
        repository.findByIdAndOrganizationId(id, organizationId)
            ?: throw ResourceNotFoundException("Lead source not found: $id")
}
