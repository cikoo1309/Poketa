package com.poketa.app.ai

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ModelManagerSelectionTest {
    private lateinit var activityManager: ActivityManager
    private lateinit var manager: ModelManager

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        manager = ModelManager(context)
    }

    @After
    fun tearDown() {
        ModelCatalog.ALL.forEach { manager.delete(it) }
    }

    private fun setTotalRamGb(gb: Double) {
        val info = ActivityManager.MemoryInfo()
        info.totalMem = (gb * 1024.0 * 1024.0 * 1024.0).toLong()
        shadowOf(activityManager).setMemoryInfo(info)
    }

    private fun markInstalled(spec: ModelSpec) {
        val file = manager.fileFor(spec)
        file.parentFile?.mkdirs()
        RandomAccessFile(file, "rw").use { it.setLength(spec.sizeBytes) }
    }

    @Test
    fun totalRamGb_roundsNearestWholeGbWithFloorAndFallback() {
        setTotalRamGb(0.0)
        assertEquals(4, manager.totalRamGb())

        setTotalRamGb(0.2)
        assertEquals(1, manager.totalRamGb())

        setTotalRamGb(5.4)
        assertEquals(5, manager.totalRamGb())

        setTotalRamGb(5.5)
        assertEquals(6, manager.totalRamGb())

        setTotalRamGb(7.6)
        assertEquals(8, manager.totalRamGb())
    }

    @Test
    fun activeSpec_explicitModelRequiresExactSizeAndLocalNeverSelects() {
        assertEquals(0L, manager.fileFor(ModelCatalog.QWEN_06_INT4_4GB).length())
        assertEquals(0L, manager.fileFor(ModelCatalog.QWEN_06_INT8).length())
        assertNull(manager.activeSpec("local"))
        assertNull(manager.activeSpec(ModelCatalog.QWEN_06_INT4_4GB.id))
        assertNull(manager.activeSpec("missing"))

        markInstalled(ModelCatalog.QWEN_06_INT4_4GB)

        assertNull(manager.activeSpec("local"))
        assertNull(manager.activeSpec(ModelCatalog.QWEN_06_INT8.id))
        assertEquals(ModelCatalog.QWEN_06_INT4_4GB, manager.activeSpec(ModelCatalog.QWEN_06_INT4_4GB.id))

        markInstalled(ModelCatalog.QWEN_06_INT8)

        assertNull(manager.activeSpec("local"))
        assertNull(manager.activeSpec(ModelCatalog.QWEN_06_4BIT.id))
        assertEquals(ModelCatalog.QWEN_06_INT8, manager.activeSpec(ModelCatalog.QWEN_06_INT8.id))
    }

    @Test
    fun activeSpec_autoRespectsRoundedRamAndChoosesLowestScoreEligible() {
        markInstalled(ModelCatalog.QWEN_06_INT8)
        markInstalled(ModelCatalog.GEMMA_4_E2B)

        setTotalRamGb(7.0)
        assertNull(manager.activeSpec("auto"))

        setTotalRamGb(7.5)
        assertEquals(ModelCatalog.QWEN_06_INT8, manager.activeSpec("auto"))

        markInstalled(ModelCatalog.QWEN_06_4BIT)
        setTotalRamGb(5.4)
        assertNull(manager.activeSpec("auto"))

        setTotalRamGb(5.5)
        assertEquals(ModelCatalog.QWEN_06_4BIT, manager.activeSpec("auto"))

        setTotalRamGb(8.0)
        assertEquals(ModelCatalog.QWEN_06_4BIT, manager.activeSpec("auto"))

        markInstalled(ModelCatalog.QWEN_06_INT4_4GB)
        setTotalRamGb(3.4)
        assertNull(manager.activeSpec("auto"))

        setTotalRamGb(3.5)
        assertEquals(ModelCatalog.QWEN_06_INT4_4GB, manager.activeSpec("auto"))

        setTotalRamGb(5.4)
        assertEquals(ModelCatalog.QWEN_06_INT4_4GB, manager.activeSpec("auto"))

        setTotalRamGb(8.0)
        assertEquals(ModelCatalog.QWEN_06_INT4_4GB, manager.activeSpec("auto"))
    }
}
