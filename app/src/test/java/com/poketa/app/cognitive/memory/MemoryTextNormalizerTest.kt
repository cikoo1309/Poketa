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

    @Test
    fun dedupeKey_normalizesCommonParaphraseVariants() {
        assertEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna suka kopi"),
            MemoryTextNormalizer.dedupeKey("aku menyukai kopi")
        )
        assertEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna ingin dana darurat"),
            MemoryTextNormalizer.dedupeKey("saya mau dana darurat")
        )
        assertEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna tidak suka kopi"),
            MemoryTextNormalizer.dedupeKey("aku gak suka kopi")
        )
    }

    @Test
    fun dedupeKey_normalizesColloquialVariants() {
        assertEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna ingin menabung dana darurat"),
            MemoryTextNormalizer.dedupeKey("gue pingin nabung dana darurat")
        )
        assertEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna tidak ingin membeli motor"),
            MemoryTextNormalizer.dedupeKey("gw gamau beli motor")
        )
        assertEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna tidak bisa membayar cicilan"),
            MemoryTextNormalizer.dedupeKey("aku gakbisa bayar cicilan")
        )
        assertEquals("pengguna memakai gawai", MemoryTextNormalizer.dedupeKey("Pengguna memakai gawai"))
    }

    @Test
    fun dedupeKey_keepsNegationIntentAndAmountsDistinct() {
        assertNotEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna ingin membeli motor"),
            MemoryTextNormalizer.dedupeKey("Pengguna tidak ingin membeli motor")
        )
        assertNotEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna tidak bisa membayar cicilan Rp 500.000"),
            MemoryTextNormalizer.dedupeKey("Pengguna tidak bisa membayar cicilan Rp 1.000.000")
        )
    }

    @Test
    fun dedupeKey_doesNotMergeDistinctFacts() {
        assertNotEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna suka kopi"),
            MemoryTextNormalizer.dedupeKey("Pengguna suka teh")
        )
        assertNotEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna ingin dana darurat Rp 10.000.000"),
            MemoryTextNormalizer.dedupeKey("Pengguna ingin dana darurat Rp 20.000.000")
        )
        assertNotEquals(
            MemoryTextNormalizer.dedupeKey("Pengguna suka kopi"),
            MemoryTextNormalizer.dedupeKey("Pengguna tidak suka kopi")
        )
    }
}
