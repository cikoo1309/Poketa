package com.poketa.app.cognitive.memory

import java.util.Locale

object MemoryTextNormalizer {
    private val indonesian: Locale = Locale.forLanguageTag("id-ID")
    private val whitespace = Regex("\\s+")
    private val trailingPunctuation = Regex("[.!?,;:\\s]+$")

    fun canonicalKey(content: String): String {
        val collapsed = content.trim().replace(whitespace, " ")
        val stripped = collapsed.replace(trailingPunctuation, "").trim()
        return stripped.lowercase(indonesian)
    }
}
