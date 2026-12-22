package com.poketa.app.cognitive.memory

import java.util.Locale

object MemoryTextNormalizer {
    private val indonesian: Locale = Locale.forLanguageTag("id-ID")
    private val whitespace = Regex("\\s+")
    private val trailingPunctuation = Regex("[.!?,;:\\s]+$")
    private val variantWords = Regex("\\b(?:aku|saya|gue|gw|menyukai|sukanya|mau|pengen|pengin|pingin|pgn|gamau|gakmau|nggakmau|gak|ga|nggak|ngga|enggak|engga|tak|gk|kagak|membeli|menabung|nabung|membayar|gabisa|gakbisa|nggakbisa)\\b")
    private val variants = mapOf(
        "aku" to "pengguna",
        "saya" to "pengguna",
        "gue" to "pengguna",
        "gw" to "pengguna",
        "menyukai" to "suka",
        "sukanya" to "suka",
        "mau" to "ingin",
        "pengen" to "ingin",
        "pengin" to "ingin",
        "pingin" to "ingin",
        "pgn" to "ingin",
        "gamau" to "tidak ingin",
        "gakmau" to "tidak ingin",
        "nggakmau" to "tidak ingin",
        "gak" to "tidak",
        "ga" to "tidak",
        "nggak" to "tidak",
        "ngga" to "tidak",
        "enggak" to "tidak",
        "engga" to "tidak",
        "tak" to "tidak",
        "gk" to "tidak",
        "kagak" to "tidak",
        "gabisa" to "tidak bisa",
        "gakbisa" to "tidak bisa",
        "nggakbisa" to "tidak bisa",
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
