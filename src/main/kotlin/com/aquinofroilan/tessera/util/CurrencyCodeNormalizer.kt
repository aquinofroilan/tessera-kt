package com.aquinofroilan.tessera.util

import java.util.Locale

object CurrencyCodeNormalizer {
    fun normalize(code: String): String = code.trim().uppercase(Locale.ROOT)
}
