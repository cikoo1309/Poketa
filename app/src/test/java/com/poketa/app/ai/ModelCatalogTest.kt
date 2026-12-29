package com.poketa.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {

    private val sha256Pattern = Regex("^[0-9a-f]{64}$")

    @Test
    fun catalog_containsFourUniqueModels() {
        assertEquals(4, ModelCatalog.ALL.size)
        assertEquals(4, ModelCatalog.ALL.map { it.id }.distinct().size)
        assertEquals(4, ModelCatalog.ALL.map { it.fileName }.distinct().size)
        assertEquals(4, ModelCatalog.ALL.map { it.sha256 }.distinct().size)
    }

    @Test
    fun catalog_entriesHaveConsistentMetadata() {
        for (spec in ModelCatalog.ALL) {
            assertTrue(spec.id.isNotBlank())
            assertTrue(spec.displayName.isNotBlank())
            assertTrue(spec.fileName.endsWith(".litertlm"))
            assertTrue(spec.url.startsWith("https://huggingface.co/"))
            assertTrue(spec.url.endsWith("/${spec.fileName}"))
            assertTrue(spec.sizeBytes > 0L)
            assertTrue(spec.sha256.matches(sha256Pattern))
            assertTrue(spec.contextTokens > 0)
            assertTrue(spec.minRamGb >= 4)
            assertTrue(spec.recommendedFor.isNotBlank())
            assertTrue(spec.description.isNotBlank())
        }
    }

    @Test
    fun catalog_matchesVerifiedUpstreamMetadata() {
        val qwenInt4LowRam = ModelCatalog.QWEN_06_INT4_4GB
        assertEquals("qwen3-0.6b-int4-4gb", qwenInt4LowRam.id)
        assertEquals("qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm", qwenInt4LowRam.fileName)
        assertEquals(347_251_840L, qwenInt4LowRam.sizeBytes)
        assertEquals("2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139", qwenInt4LowRam.sha256)
        assertEquals(1280, qwenInt4LowRam.contextTokens)
        assertEquals(4, qwenInt4LowRam.minRamGb)
        assertTrue(qwenInt4LowRam.disableThinking)

        val qwen4Bit = ModelCatalog.QWEN_06_4BIT
        assertEquals("qwen3-0.6b-w4a32", qwen4Bit.id)
        assertEquals("Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm", qwen4Bit.fileName)
        assertEquals(343_490_560L, qwen4Bit.sizeBytes)
        assertEquals("bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0", qwen4Bit.sha256)
        assertEquals(6, qwen4Bit.minRamGb)
        assertTrue(qwen4Bit.disableThinking)

        val qwenInt8 = ModelCatalog.QWEN_06_INT8
        assertEquals("qwen3-0.6b-int8", qwenInt8.id)
        assertEquals("Qwen3-0.6B.litertlm", qwenInt8.fileName)
        assertEquals(613_722_264L, qwenInt8.sizeBytes)
        assertEquals("c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108", qwenInt8.sha256)
        assertEquals(8, qwenInt8.minRamGb)
        assertTrue(qwenInt8.disableThinking)

        val gemma = ModelCatalog.GEMMA_4_E2B
        assertEquals("gemma-4-e2b-it", gemma.id)
        assertEquals("gemma-4-E2B-it.litertlm", gemma.fileName)
        assertEquals(2_481_831_936L, gemma.sizeBytes)
        assertEquals("3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415", gemma.sha256)
        assertEquals(8, gemma.minRamGb)
        assertFalse(gemma.disableThinking)
    }

    @Test
    fun catalog_modelsDeclareVerifiedContextWindows() {
        assertEquals(1280, ModelCatalog.QWEN_06_INT4_4GB.contextTokens)
        assertEquals(4096, ModelCatalog.QWEN_06_4BIT.contextTokens)
        assertEquals(4096, ModelCatalog.QWEN_06_INT8.contextTokens)
        assertEquals(4096, ModelCatalog.GEMMA_4_E2B.contextTokens)
    }

    @Test
    fun byId_returnsMatchingModelOrNull() {
        assertEquals(ModelCatalog.QWEN_06_INT4_4GB, ModelCatalog.byId("qwen3-0.6b-int4-4gb"))
        assertEquals(ModelCatalog.QWEN_06_INT8, ModelCatalog.byId("qwen3-0.6b-int8"))
        assertNotNull(ModelCatalog.byId("gemma-4-e2b-it"))
        assertNull(ModelCatalog.byId("missing-model"))
        assertNull(ModelCatalog.byId(""))
    }
}
