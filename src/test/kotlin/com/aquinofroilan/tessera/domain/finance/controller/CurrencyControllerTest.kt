package com.aquinofroilan.tessera.domain.finance.controller

import com.aquinofroilan.tessera.domain.finance.dto.CurrencyResponse
import com.aquinofroilan.tessera.domain.finance.model.Currency
import com.aquinofroilan.tessera.domain.finance.service.CurrencyService
import com.aquinofroilan.tessera.security.AuthenticationContext
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class CurrencyControllerTest {
    @Test
    fun `list currencies includes the currency code as its id`() {
        val currencyService = mock(CurrencyService::class.java)
        val authContext = mock(AuthenticationContext::class.java)
        whenever(authContext.organizationId()).thenReturn(UUID.fromString("6c2f6004-070c-3d2d-9893-030d9211c19d"))
        whenever(currencyService.listCurrencies()).thenReturn(
            listOf(Currency(code = "PHP", name = "Philippine Peso", symbol = "₱", decimalPlaces = 2)),
        )

        val response = CurrencyController(currencyService, authContext).listCurrencies()

        assertThat(response.body).isEqualTo(
            listOf(
                CurrencyResponse(
                    id = "PHP",
                    code = "PHP",
                    name = "Philippine Peso",
                    symbol = "₱",
                    decimalPlaces = 2,
                ),
            ),
        )
    }
}
