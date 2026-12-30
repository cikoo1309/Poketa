package com.poketa.app.ai

import android.app.Application
import android.content.Context
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ModelManagerTest {
    private lateinit var context: Context
    private lateinit var manager: ModelManager
    private lateinit var server: HttpServer
    private lateinit var serverExecutor: ExecutorService
    private lateinit var scope: CoroutineScope
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        manager = ModelManager(context)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        serverExecutor = Executors.newCachedThreadPool()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = serverExecutor
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.stop(0)
        serverExecutor.shutdownNow()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun spec(
        url: String,
        sizeBytes: Long,
        sha256: String,
        fileName: String = "test-model.litertlm",
        id: String = "test-model"
    ): ModelSpec = ModelSpec(
        id = id,
        displayName = "Test Model",
        fileName = fileName,
        url = url,
        sizeBytes = sizeBytes,
        sha256 = sha256,
        contextTokens = 512,
        minRamGb = 1,
        recommendedFor = "Test",
        description = "Test model"
    )

    private fun partFile(spec: ModelSpec): File =
        File(manager.fileFor(spec).parentFile, spec.fileName + ".part")

    private fun HttpExchange.respond(code: Int, body: ByteArray) {
        sendResponseHeaders(code, body.size.toLong())
        responseBody.use { it.write(body) }
    }

    @Test
    fun download_streamsWithProgressVerifiesChecksumAndIgnoresSecondStart() = runBlocking {
        val payload = ByteArray(300_000) { (it % 251).toByte() }
        val chunkSent = CountDownLatch(1)
        val release = CountDownLatch(1)
        val method = AtomicReference<String>()
        val userAgent = AtomicReference<String>()
        val accept = AtomicReference<String>()
        server.createContext("/model") { exchange ->
            method.set(exchange.requestMethod)
            userAgent.set(exchange.requestHeaders.getFirst("User-Agent"))
            accept.set(exchange.requestHeaders.getFirst("Accept"))
            try {
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { out ->
                    out.write(payload, 0, 64 * 1024)
                    out.flush()
                    chunkSent.countDown()
                    release.await(5, TimeUnit.SECONDS)
                    out.write(payload, 64 * 1024, payload.size - 64 * 1024)
                    out.flush()
                }
            } catch (_: IOException) {
            }
        }
        val secondRequests = AtomicInteger(0)
        server.createContext("/second") { exchange ->
            secondRequests.incrementAndGet()
            exchange.respond(200, payload)
        }
        val model = spec(
            url = baseUrl + "/model",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload)
        )
        val second = spec(
            url = baseUrl + "/second",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "second-model.litertlm",
            id = "second-model"
        )

        try {
            manager.startDownload(model, scope)
            assertTrue(chunkSent.await(5, TimeUnit.SECONDS))
            val progressState = withTimeout(5_000) {
                manager.downloadState.first { it.active && it.bytesDownloaded > 0L }
            }
            assertTrue(progressState.bytesDownloaded in 1 until payload.size.toLong())
            assertEquals(payload.size.toLong(), progressState.totalBytes)
            assertTrue(progressState.progress > 0f && progressState.progress < 1f)
            assertEquals("Mengunduh model...", progressState.message)
            assertEquals(model.id, progressState.modelId)
            assertTrue(partFile(model).exists())

            manager.startDownload(second, scope)
        } finally {
            release.countDown()
        }

        val finalState = withTimeout(10_000) {
            manager.downloadState.first { !it.active && (it.message == "Model siap digunakan" || it.error != null) }
        }
        assertEquals("Model siap digunakan", finalState.message)
        assertNull(finalState.error)
        assertEquals(1f, finalState.progress)
        assertEquals(model.id, finalState.modelId)
        assertEquals("GET", method.get())
        assertEquals("Poketa/0.1 (Android)", userAgent.get())
        assertEquals("*/*", accept.get())
        val target = manager.fileFor(model)
        assertTrue(target.isFile)
        assertArrayEquals(payload, target.readBytes())
        assertFalse(partFile(model).exists())
        assertTrue(manager.statusOf(model).installed)
        assertEquals(0, secondRequests.get())
        assertFalse(manager.fileFor(second).exists())
    }

    @Test
    fun download_followsRedirectAndInstallsFinalPayload() = runBlocking {
        val payload = ByteArray(8192) { (it % 197).toByte() }
        val redirectRequests = AtomicInteger(0)
        val finalRequests = AtomicInteger(0)
        server.createContext("/redirect") { exchange ->
            redirectRequests.incrementAndGet()
            exchange.responseHeaders.add("Location", baseUrl + "/redirected-final")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/redirected-final") { exchange ->
            finalRequests.incrementAndGet()
            exchange.respond(200, payload)
        }
        val model = spec(
            url = baseUrl + "/redirect",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "redirected.litertlm"
        )

        manager.startDownload(model, scope)

        val state = withTimeout(10_000) {
            manager.downloadState.first { !it.active && (it.message == "Model siap digunakan" || it.error != null) }
        }
        assertEquals("Model siap digunakan", state.message)
        assertNull(state.error)
        assertEquals(1, redirectRequests.get())
        assertEquals(1, finalRequests.get())
        assertArrayEquals(payload, manager.fileFor(model).readBytes())
        assertFalse(partFile(model).exists())
        assertTrue(manager.statusOf(model).installed)
    }

    @Test
    fun download_midStreamNetworkFailureDeletesPartialFileAndReportsError() = runBlocking {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val model = spec(
            url = "http://127.0.0.1:${listener.localPort}/broken",
            sizeBytes = 200_000,
            sha256 = "0".repeat(64),
            fileName = "broken.litertlm"
        )
        val serverTask = serverExecutor.submit {
            listener.accept().use { socket ->
                val reader = socket.getInputStream().bufferedReader()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val out = socket.getOutputStream()
                out.write("HTTP/1.1 200 OK\r\nContent-Length: 200000\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(ByteArray(4096) { 3 })
                out.flush()
            }
        }

        try {
            manager.startDownload(model, scope)
            val state = withTimeout(10_000) { manager.downloadState.first { it.error != null } }
            assertFalse(state.active)
            assertNull(state.message)
            assertEquals(model.id, state.modelId)
            val error = requireNotNull(state.error)
            assertFalse(error.startsWith("Unduhan gagal: "))
            assertTrue(error.endsWith(". Periksa koneksi internet lalu coba lagi."))
            assertFalse(manager.fileFor(model).exists())
            assertFalse(partFile(model).exists())
            assertFalse(manager.statusOf(model).installed)
        } finally {
            listener.close()
            serverTask.get(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun download_chunkedResponseWithoutContentLengthUsesSpecSizeForProgress() = runBlocking {
        val payload = ByteArray(200_000) { (it % 223).toByte() }
        val chunkSent = CountDownLatch(1)
        val release = CountDownLatch(1)
        server.createContext("/chunked") { exchange ->
            try {
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.use { out ->
                    out.write(payload, 0, 64 * 1024)
                    out.flush()
                    chunkSent.countDown()
                    release.await(5, TimeUnit.SECONDS)
                    out.write(payload, 64 * 1024, payload.size - 64 * 1024)
                    out.flush()
                }
            } catch (_: IOException) {
            }
        }
        val model = spec(
            url = baseUrl + "/chunked",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "chunked.litertlm"
        )

        try {
            manager.startDownload(model, scope)
            assertTrue(chunkSent.await(5, TimeUnit.SECONDS))
            val progress = withTimeout(5_000) {
                manager.downloadState.first { it.active && it.bytesDownloaded > 0L }
            }
            assertEquals(payload.size.toLong(), progress.totalBytes)
            assertTrue(progress.bytesDownloaded in 1 until payload.size.toLong())
            assertTrue(progress.progress > 0f && progress.progress < 1f)
            assertEquals("Mengunduh model...", progress.message)
            release.countDown()
        } finally {
            release.countDown()
        }

        val finalState = withTimeout(10_000) {
            manager.downloadState.first { !it.active && (it.message == "Model siap digunakan" || it.error != null) }
        }
        assertEquals("Model siap digunakan", finalState.message)
        assertNull(finalState.error)
        assertArrayEquals(payload, manager.fileFor(model).readBytes())
        assertFalse(partFile(model).exists())
        assertTrue(manager.statusOf(model).installed)
    }

    @Test
    fun download_checksumMismatchDeletesPartAndReportsError() = runBlocking {
        val payload = ByteArray(2048) { it.toByte() }
        server.createContext("/bad-hash") { exchange -> exchange.respond(200, payload) }
        val model = spec(
            url = baseUrl + "/bad-hash",
            sizeBytes = payload.size.toLong(),
            sha256 = "0".repeat(64),
            fileName = "bad-hash.litertlm"
        )

        manager.startDownload(model, scope)

        val state = withTimeout(10_000) { manager.downloadState.first { it.error != null } }
        assertFalse(state.active)
        assertEquals("Checksum model tidak cocok. Unduhan dihapus, silakan coba lagi.", state.error)
        assertFalse(manager.fileFor(model).exists())
        assertFalse(partFile(model).exists())
        assertFalse(manager.statusOf(model).installed)
    }

    @Test
    fun download_httpErrorReportsStatusCodeWithoutInstalling() = runBlocking {
        server.createContext("/missing") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        val model = spec(
            url = baseUrl + "/missing",
            sizeBytes = 1024,
            sha256 = "0".repeat(64),
            fileName = "missing.litertlm"
        )

        manager.startDownload(model, scope)

        val state = withTimeout(10_000) { manager.downloadState.first { it.error != null } }
        assertFalse(state.active)
        assertEquals("Server model mengembalikan kode 404. Coba lagi nanti.", state.error)
        assertFalse(manager.fileFor(model).exists())
        assertFalse(partFile(model).exists())
    }

    @Test
    fun download_insufficientSpaceReportsErrorWithoutNetwork() = runBlocking {
        val requests = AtomicInteger(0)
        server.createContext("/never") { exchange ->
            requests.incrementAndGet()
            exchange.respond(200, ByteArray(1))
        }
        val model = spec(
            url = baseUrl + "/never",
            sizeBytes = 1L shl 50,
            sha256 = "0".repeat(64),
            fileName = "too-big.litertlm"
        )

        manager.startDownload(model, scope)

        val state = withTimeout(10_000) { manager.downloadState.first { it.error != null } }
        assertFalse(state.active)
        assertEquals(
            "Ruang penyimpanan tidak cukup untuk mengunduh model ini. Kosongkan beberapa ruang lalu coba lagi.",
            state.error
        )
        assertEquals(0, requests.get())
        assertFalse(manager.fileFor(model).exists())
        assertFalse(partFile(model).exists())
    }

    @Test
    fun download_skipsNetworkWhenValidInstalledFileExists() = runBlocking {
        val payload = ByteArray(4096) { (it * 3).toByte() }
        val requests = AtomicInteger(0)
        server.createContext("/skip") { exchange ->
            requests.incrementAndGet()
            exchange.respond(200, payload)
        }
        val model = spec(
            url = baseUrl + "/skip",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "installed.litertlm"
        )
        val target = manager.fileFor(model)
        target.writeBytes(payload)

        manager.startDownload(model, scope)

        val state = withTimeout(10_000) { manager.downloadState.first { it.message == "Model sudah terpasang" } }
        assertFalse(state.active)
        assertNull(state.error)
        assertEquals(0, requests.get())
        assertArrayEquals(payload, target.readBytes())
        assertFalse(partFile(model).exists())
        assertTrue(manager.statusOf(model).installed)
    }

    @Test
    fun download_replacesExistingFileWithWrongHash() = runBlocking {
        val payload = ByteArray(4096) { (it * 7).toByte() }
        server.createContext("/replace") { exchange -> exchange.respond(200, payload) }
        val model = spec(
            url = baseUrl + "/replace",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "replace.litertlm"
        )
        val target = manager.fileFor(model)
        target.writeBytes(ByteArray(payload.size) { 1 })

        manager.startDownload(model, scope)

        val state = withTimeout(10_000) {
            manager.downloadState.first { !it.active && (it.message == "Model siap digunakan" || it.error != null) }
        }
        assertEquals("Model siap digunakan", state.message)
        assertNull(state.error)
        assertArrayEquals(payload, target.readBytes())
        assertFalse(partFile(model).exists())
        assertTrue(manager.statusOf(model).installed)
    }

    @Test
    fun cancelDownload_stopsJobCleansPartAndReportsCancellation() = runBlocking {
        val payload = ByteArray(300_000) { (it % 239).toByte() }
        val chunkSent = CountDownLatch(1)
        val release = CountDownLatch(1)
        server.createContext("/cancel") { exchange ->
            try {
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { out ->
                    out.write(payload, 0, 64 * 1024)
                    out.flush()
                    chunkSent.countDown()
                    release.await(5, TimeUnit.SECONDS)
                    out.write(payload, 64 * 1024, payload.size - 64 * 1024)
                    out.flush()
                }
            } catch (_: IOException) {
            }
        }
        val model = spec(
            url = baseUrl + "/cancel",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "cancel.litertlm"
        )

        try {
            manager.startDownload(model, scope)
            assertTrue(chunkSent.await(5, TimeUnit.SECONDS))
            withTimeout(5_000) { manager.downloadState.first { it.active && it.bytesDownloaded > 0L } }
            assertTrue(partFile(model).exists())
            val downloadJob = scope.coroutineContext[Job]!!.children.single()

            manager.cancelDownload()

            assertFalse(manager.downloadState.value.active)
            assertEquals("Unduhan dibatalkan", manager.downloadState.value.message)
            release.countDown()
            withTimeout(5_000) { downloadJob.join() }
        } finally {
            release.countDown()
        }

        val state = manager.downloadState.value
        assertFalse(state.active)
        assertNull(state.error)
        assertEquals("Unduhan dibatalkan", state.message)
        assertFalse(partFile(model).exists())
        assertFalse(manager.fileFor(model).exists())
        assertFalse(manager.statusOf(model).installed)
    }

    @Test
    fun cancelDownloadThenImmediateRestart_staleJobCannotCleanPartOrOverwriteState() = runBlocking {
        val payload = ByteArray(300_000) { (it % 229).toByte() }
        val firstChunkSent = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val secondChunkSent = CountDownLatch(1)
        val releaseSecond = CountDownLatch(1)
        val requestCount = AtomicInteger(0)
        server.createContext("/restart") { exchange ->
            val request = requestCount.incrementAndGet()
            try {
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { out ->
                    out.write(payload, 0, 64 * 1024)
                    out.flush()
                    if (request == 1) {
                        firstChunkSent.countDown()
                        releaseFirst.await(5, TimeUnit.SECONDS)
                    } else {
                        secondChunkSent.countDown()
                        releaseSecond.await(5, TimeUnit.SECONDS)
                    }
                    out.write(payload, 64 * 1024, payload.size - 64 * 1024)
                    out.flush()
                }
            } catch (_: IOException) {
            }
        }
        val model = spec(
            url = baseUrl + "/restart",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "restart.litertlm"
        )
        var firstJob: Job? = null
        try {
            manager.startDownload(model, scope)
            assertTrue(firstChunkSent.await(5, TimeUnit.SECONDS))
            withTimeout(5_000) { manager.downloadState.first { it.active && it.bytesDownloaded > 0L } }
            firstJob = scope.coroutineContext[Job]!!.children.single()

            manager.cancelDownload()
            manager.startDownload(model, scope)
            assertTrue(secondChunkSent.await(5, TimeUnit.SECONDS))
            withTimeout(5_000) { manager.downloadState.first { it.active && it.bytesDownloaded > 0L } }

            releaseFirst.countDown()
            withTimeout(5_000) { firstJob.join() }

            val duringRestart = manager.downloadState.value
            assertTrue(duringRestart.active)
            assertEquals("Mengunduh model...", duringRestart.message)
            assertTrue(partFile(model).exists())

            releaseSecond.countDown()
            val finished = withTimeout(10_000) {
                manager.downloadState.first { !it.active && (it.message == "Model siap digunakan" || it.error != null) }
            }
            assertEquals("Model siap digunakan", finished.message)
            assertNull(finished.error)
            assertArrayEquals(payload, manager.fileFor(model).readBytes())
            assertFalse(partFile(model).exists())
            assertTrue(manager.statusOf(model).installed)
        } finally {
            releaseFirst.countDown()
            releaseSecond.countDown()
            firstJob?.join()
        }
    }

    @Test
    fun delete_removesInstalledFileAndPartAndResetsMatchingState() = runBlocking {
        val payload = ByteArray(1024) { (it * 5).toByte() }
        server.createContext("/delete") { exchange -> exchange.respond(200, payload) }
        val model = spec(
            url = baseUrl + "/delete",
            sizeBytes = payload.size.toLong(),
            sha256 = sha256(payload),
            fileName = "delete.litertlm"
        )
        manager.startDownload(model, scope)
        withTimeout(10_000) {
            manager.downloadState.first { it.message == "Model siap digunakan" }
        }
        val target = manager.fileFor(model)
        assertTrue(target.isFile)
        partFile(model).writeText("stale")

        assertTrue(manager.delete(model))

        assertFalse(target.exists())
        assertFalse(partFile(model).exists())
        assertEquals(DownloadState(), manager.downloadState.value)
        assertTrue(manager.delete(model))
    }

    @Test
    fun statusOf_requiresExactSizeAndActiveSpecGuardsLocalUnknownAndEmptyAuto() {
        val model = spec(
            url = "http://127.0.0.1:1/never",
            sizeBytes = 4,
            sha256 = "0".repeat(64),
            fileName = "status.bin"
        )
        val target = manager.fileFor(model)

        val missing = manager.statusOf(model)
        assertFalse(missing.installed)
        assertEquals(0L, missing.sizeOnDisk)
        assertEquals(target, missing.file)

        target.writeBytes(byteArrayOf(1, 2))
        val truncated = manager.statusOf(model)
        assertFalse(truncated.installed)
        assertEquals(2L, truncated.sizeOnDisk)

        target.writeBytes(byteArrayOf(1, 2, 3, 4))
        val exactSize = manager.statusOf(model)
        assertTrue(exactSize.installed)
        assertEquals(4L, exactSize.sizeOnDisk)

        assertEquals(4, manager.allStatuses().size)
        assertTrue(manager.allStatuses().none { it.installed })
        assertTrue(manager.installedSpecs().isEmpty())
        assertNull(manager.activeSpec("local"))
        assertNull(manager.activeSpec("unknown-model"))
        assertNull(manager.activeSpec("auto"))
    }
}
