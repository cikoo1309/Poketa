package com.poketa.app.ai

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ModelStatus(
    val spec: ModelSpec,
    val installed: Boolean,
    val file: File,
    val sizeOnDisk: Long
)

data class DownloadState(
    val active: Boolean = false,
    val modelId: String? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val progress: Float = 0f,
    val message: String? = null,
    val error: String? = null
)

class ModelManager(private val context: Context) {
    private val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
    private val _downloadState = MutableStateFlow(DownloadState())
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()
    private var downloadJob: Job? = null

    fun fileFor(spec: ModelSpec): File = File(modelsDir, spec.fileName)

    fun statusOf(spec: ModelSpec): ModelStatus {
        val file = fileFor(spec)
        val installed = file.isFile && file.length() == spec.sizeBytes
        return ModelStatus(spec = spec, installed = installed, file = file, sizeOnDisk = if (file.isFile) file.length() else 0L)
    }

    fun allStatuses(): List<ModelStatus> = ModelCatalog.ALL.map { statusOf(it) }

    fun installedSpecs(): List<ModelSpec> = ModelCatalog.ALL.filter { statusOf(it).installed }

    fun totalRamGb(): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        return if (info.totalMem > 0L) {
            Math.round(info.totalMem / (1024.0 * 1024.0 * 1024.0)).toInt().coerceAtLeast(1)
        } else {
            4
        }
    }

    fun activeSpec(backendPreference: String): ModelSpec? {
        if (backendPreference == "local") return null
        if (backendPreference != "auto") {
            val chosen = ModelCatalog.byId(backendPreference) ?: return null
            return chosen.takeIf { statusOf(it).installed }
        }
        val installed = installedSpecs()
        if (installed.isEmpty()) return null
        val ram = totalRamGb()
        return installed
            .filter { it.minRamGb <= ram }
            .minByOrNull { it.minRamGb * 1000L + it.sizeBytes / 1_000_000L }
    }

    fun startDownload(spec: ModelSpec, scope: CoroutineScope) {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch(Dispatchers.IO) { runDownload(spec) }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        if (_downloadState.value.active) {
            _downloadState.value = _downloadState.value.copy(active = false, message = "Unduhan dibatalkan", error = null)
        }
    }

    fun delete(spec: ModelSpec): Boolean {
        val file = fileFor(spec)
        val part = File(modelsDir, spec.fileName + ".part")
        part.delete()
        val ok = !file.exists() || file.delete()
        if (_downloadState.value.modelId == spec.id) {
            _downloadState.value = DownloadState()
        }
        return ok
    }

    @SuppressLint("UsableSpace")
    private suspend fun runDownload(spec: ModelSpec) = withContext(Dispatchers.IO) {
        val target = fileFor(spec)
        val part = File(modelsDir, spec.fileName + ".part")
        _downloadState.value = DownloadState(
            active = true,
            modelId = spec.id,
            bytesDownloaded = 0L,
            totalBytes = spec.sizeBytes,
            progress = 0f,
            message = "Menyiapkan unduhan..."
        )
        try {
            if (target.isFile && target.length() == spec.sizeBytes && sha256Of(target) == spec.sha256) {
                _downloadState.value = DownloadState(message = "Model sudah terpasang")
                return@withContext
            }
            if (!ModelDownloadPolicy.hasEnoughSpace(modelsDir.usableSpace, spec.sizeBytes)) {
                _downloadState.value = DownloadState(
                    modelId = spec.id,
                    error = "Ruang penyimpanan tidak cukup untuk mengunduh model ini. Kosongkan beberapa ruang lalu coba lagi."
                )
                return@withContext
            }
            if (part.exists()) part.delete()
            val connection = (URL(spec.url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 30_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "Poketa/0.1 (Android)")
                setRequestProperty("Accept", "*/*")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    _downloadState.value = DownloadState(
                        modelId = spec.id,
                        error = "Server model mengembalikan kode $code. Coba lagi nanti."
                    )
                    return@withContext
                }
                val total = if (connection.contentLengthLong > 0L) connection.contentLengthLong else spec.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastUpdate = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate > 250L) {
                                lastUpdate = now
                                _downloadState.value = DownloadState(
                                    active = true,
                                    modelId = spec.id,
                                    bytesDownloaded = downloaded,
                                    totalBytes = total,
                                    progress = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f,
                                    message = "Mengunduh model..."
                                )
                            }
                        }
                        output.flush()
                    }
                }
                _downloadState.value = _downloadState.value.copy(
                    active = true,
                    modelId = spec.id,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    progress = 1f,
                    message = "Memeriksa checksum SHA-256..."
                )
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
                    part.delete()
                    _downloadState.value = DownloadState(
                        modelId = spec.id,
                        error = "Checksum model tidak cocok. Unduhan dihapus, silakan coba lagi."
                    )
                    return@withContext
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                _downloadState.value = DownloadState(modelId = spec.id, progress = 1f, message = "Model siap digunakan")
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            part.delete()
            _downloadState.value = DownloadState(modelId = spec.id, message = "Unduhan dibatalkan")
            throw e
        } catch (e: Exception) {
            part.delete()
            _downloadState.value = DownloadState(
                modelId = spec.id,
                error = "Unduhan gagal: ${e.message ?: "gangguan jaringan"}. Periksa koneksi internet lalu coba lagi."
            )
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
