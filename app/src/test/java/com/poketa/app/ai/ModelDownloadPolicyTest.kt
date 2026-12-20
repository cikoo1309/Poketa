package com.poketa.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelDownloadPolicyTest {

    @Test
    fun requiredBytes_addsSafetyMargin() {
        assertEquals(100L + ModelDownloadPolicy.FREE_SPACE_MARGIN_BYTES, ModelDownloadPolicy.requiredBytes(100L))
    }

    @Test
    fun hasEnoughSpace_requiresModelPlusMargin() {
        val model = 343_490_560L
        assertTrue(ModelDownloadPolicy.hasEnoughSpace(ModelDownloadPolicy.requiredBytes(model), model))
        assertTrue(ModelDownloadPolicy.hasEnoughSpace(ModelDownloadPolicy.requiredBytes(model) + 1, model))
        assertFalse(ModelDownloadPolicy.hasEnoughSpace(ModelDownloadPolicy.requiredBytes(model) - 1, model))
    }

    @Test
    fun hasEnoughSpace_doesNotBlockWhenSpaceUnknown() {
        assertTrue(ModelDownloadPolicy.hasEnoughSpace(0L, 1_000_000_000L))
        assertTrue(ModelDownloadPolicy.hasEnoughSpace(-1L, 1_000_000_000L))
    }
}
