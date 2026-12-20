package com.poketa.app.cognitive.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MemoryTextNormalizerTest {

    @Test
    fun canonicalKey_trimsCollapsesWhitespaceAndLowercases() {
        assertEquals("pengguna suka kopi", MemoryTextNormalizer.canonicalKey("  Pengguna   SUKA kopi  "))
    }

    @Test
    fun canonicalKey_ignoresTrailingPunctuation() {
        assertEquals("gaji cair tanggal 25", MemoryTextNormalizer.canonicalKey("Gaji cair tanggal 25!!!"))
    }

    @Test
    fun canonicalKey_keepsInternalPunctuation() {
        assertEquals(
            "tagihan rp 1.500.000 jatuh tempo",
            MemoryTextNormalizer.canonicalKey("Tagihan Rp 1.500.000 jatuh tempo.")
        )
    }

    @Test
    fun canonicalKey_equivalentVariantsMatch() {
        val a = MemoryTextNormalizer.canonicalKey("Pengguna selalu minum kopi pagi.")
        val b = MemoryTextNormalizer.canonicalKey("  pengguna selalu   minum kopi pagi ")
        assertEquals(a, b)
    }

    @Test
    fun canonicalKey_blankInputsYieldEmptyKey() {
        assertEquals("", MemoryTextNormalizer.canonicalKey(""))
        assertEquals("", MemoryTextNormalizer.canonicalKey("   "))
        assertEquals("", MemoryTextNormalizer.canonicalKey("..."))
    }

    @Test
    fun canonicalKey_doesNotMergeDifferentFacts() {
        assertNotEquals(
            MemoryTextNormalizer.canonicalKey("Pengguna suka kopi"),
            MemoryTextNormalizer.canonicalKey("Pengguna tidak suka kopi")
        )
    }
}
