package com.aquinofroilan.tessera.domain.finance.dto

import jakarta.validation.Validation
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

class ReconciliationDtosTest {
    @Test
    fun `manual match request accepts a journal entry UUID`() {
        Validation.buildDefaultValidatorFactory().use { factory ->
            val violations = factory.validator.validate(ManualMatchRequest(UUID.randomUUID()))
            assertThat(violations).isEmpty()
        }
    }
}
