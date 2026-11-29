package com.aquinofroilan.tessera.exception

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.mock.web.MockHttpServletRequest
import java.sql.SQLException

class GlobalExceptionHandlerTest {
    private val handler = GlobalExceptionHandler()

    @Test
    fun `unique constraint violations return conflict details`() {
        val request = MockHttpServletRequest("POST", "/api/v1/inventory/movements")
        val exception =
            DataIntegrityViolationException(
                "could not execute statement",
                SQLException("duplicate key", "23505"),
            )

        val response = handler.handleDataIntegrityViolation(exception, request)

        assertThat(response.statusCode).isEqualTo(HttpStatus.CONFLICT)
        val problem = response.body as ProblemDetail
        assertThat(problem.properties?.get("code")).isEqualTo("DATA_INTEGRITY_VIOLATION")
        assertThat(problem.detail).contains("same unique value")
    }

    @Test
    fun `foreign key violations explain the reference conflict`() {
        val request = MockHttpServletRequest("POST", "/api/v1/inventory/movements")
        val exception =
            DataIntegrityViolationException(
                "could not execute statement",
                SQLException("foreign key violation", "23503"),
            )

        val response = handler.handleDataIntegrityViolation(exception, request)

        assertThat(response.statusCode).isEqualTo(HttpStatus.CONFLICT)
        val problem = response.body as ProblemDetail
        assertThat(problem.properties?.get("code")).isEqualTo("DATA_INTEGRITY_VIOLATION")
        assertThat(problem.detail).contains("referenced record")
    }
}
