package com.aquinofroilan.tessera.domain.crm.dto

import com.aquinofroilan.tessera.domain.crm.model.PipelineStage
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

class PipelineStageDtosTest {
    @Test
    fun `stage response includes the is prefix for boolean properties`() {
        val response =
            PipelineStageResponse.from(
                PipelineStage(
                    organizationId = UUID.randomUUID(),
                    code = "WON",
                    name = "Closed won",
                    isWon = true,
                ),
            )

        val json = ObjectMapper().valueToTree<JsonNode>(response)

        assertThat(json.get("isActive").booleanValue()).isTrue()
        assertThat(json.get("isWon").booleanValue()).isTrue()
        assertThat(json.get("isLost").booleanValue()).isFalse()
        assertThat(json.has("active")).isFalse()
        assertThat(json.has("won")).isFalse()
        assertThat(json.has("lost")).isFalse()
    }

    @Test
    fun `stage update accepts explicit boolean values from the frontend`() {
        val request =
            ObjectMapper().readValue(
                """{"isActive":false,"isWon":false,"isLost":true}""",
                UpdatePipelineStageRequest::class.java,
            )

        assertThat(request.isActive).isFalse()
        assertThat(request.isWon).isFalse()
        assertThat(request.isLost).isTrue()
    }
}
