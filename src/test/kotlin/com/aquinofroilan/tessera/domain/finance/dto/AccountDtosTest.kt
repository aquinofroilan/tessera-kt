package com.aquinofroilan.tessera.domain.finance.dto

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import tools.jackson.databind.ObjectMapper
import java.util.UUID

class AccountDtosTest {
    @Test
    fun `account response preserves is-prefixed boolean property names`() {
        val response =
            AccountResponse(
                id = UUID.fromString("00000000-0000-0000-0000-000000000001"),
                code = "2160",
                name = "Purchase Order Encumbrances",
                description = null,
                type = "LIABILITY",
                parentId = null,
                organizationId = UUID.fromString("00000000-0000-0000-0000-000000000002"),
                isActive = true,
                isSystemAccount = true,
                createdAt = null,
                updatedAt = null,
            )

        val json = ObjectMapper().writeValueAsString(response)

        assertThat(json).contains("\"isActive\":true", "\"isSystemAccount\":true")
        assertThat(json).doesNotContain("\"active\":true", "\"systemAccount\":true")
    }
}
