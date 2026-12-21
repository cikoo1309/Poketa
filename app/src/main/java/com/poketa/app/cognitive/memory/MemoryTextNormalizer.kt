package com.poketa.app.cognitive.memory

import java.util.Locale

object MemoryTextNormalizer {
    private val indonesian: Locale = Locale.forLanguageTag("id-ID")
    private val whitespace = Regex("\\s+")
    private val trailingPunctuation = Regex("[.!?,;:\\s]+$")
    private val variantWords = Regex("\\b(?:aku|saya|menyukai|sukanya|mau|pengen|pengin|gak|ga|nggak|enggak|engga|tak|membeli|menabung|nabung|membayar)\\b")
    private val variants = mapOf(
        "aku" to "pengguna",
        "saya" to "pengguna",
        "menyukai" to "suka",
        "sukanya" to "suka",
        "mau" to "ingin",
        "pengen" to "ingin",
        "pengin" to "ingin",
        "gak" to "tidak",
        "ga" to "tidak",
        "nggak" to "tidak",
        "enggak" to "tidak",
        "engga" to "tidak",
        "tak" to "tidak",
        "membeli" to "beli",
        "menabung" to "tabung",
        "nabung" to "tabung",
        "membayar" to "bayar"
    )

    fun canonicalKey(content: String): String {
        val collapsed = content.trim().replace(whitespace, " ")
        val stripped = collapsed.replace(trailingPunctuation, "").trim()
        return stripped.lowercase(indonesian)
    }

    fun dedupeKey(content: String): String {
        val canonical = canonicalKey(content)
        if (canonical.isEmpty()) return canonical
        return variantWords.replace(canonical) { match -> variants[match.value] ?: match.value }
    }
}
