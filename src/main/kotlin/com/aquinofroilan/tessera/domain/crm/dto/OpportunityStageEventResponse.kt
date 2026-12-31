package com.aquinofroilan.tessera.domain.crm.dto

import java.time.Instant
import java.util.UUID

data class OpportunityStageEventResponse(
    val id: UUID,
    val opportunityId: UUID,
    val fromStage: Stage?,
    val toStage: Stage,
    val changedAt: Instant,
    val changedBy: Actor,
) {
    data class Stage(
        val id: UUID,
        val name: String,
    )

    data class Actor(
        val id: UUID,
        val displayName: String?,
    )
}
