package com.poketa.app.ai

data class ModelSpec(
    val id: String,
    val displayName: String,
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    val contextTokens: Int,
    val minRamGb: Int,
    val recommendedFor: String,
    val description: String,
    val disableThinking: Boolean = true
)

object ModelCatalog {
    val QWEN_06_INT4_4GB = ModelSpec(
        id = "qwen3-0.6b-int4-4gb",
        displayName = "Qwen3 0.6B INT4 4 GB",
        fileName = "qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm",
        url = "https://huggingface.co/litert-community/Qwen3-0.6B-int4/resolve/main/qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm",
        sizeBytes = 347_251_840L,
        sha256 = "2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139",
        contextTokens = 1280,
        minRamGb = 4,
        recommendedFor = "Disarankan untuk perangkat 4 GB RAM",
        description = "Kuantisasi INT4 tanpa mode berpikir dengan konteks 1280 token. Ukuran unduhan sekitar 331 MB dan lebih hemat memori untuk perangkat 4 GB RAM.",
        disableThinking = true
    )

    val QWEN_06_4BIT = ModelSpec(
        id = "qwen3-0.6b-w4a32",
        displayName = "Qwen3 0.6B Hemat RAM",
        fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        sizeBytes = 343_490_560L,
        sha256 = "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0",
        contextTokens = 4096,
        minRamGb = 6,
        recommendedFor = "Disarankan untuk perangkat 6 GB RAM",
        description = "Kuantisasi 4-bit dengan aktivasi adaptif. Ukuran unduhan sekitar 328 MB, konteks 4096 token. Paling pas untuk perangkat 6 GB RAM.",
        disableThinking = true
    )

    val QWEN_06_INT8 = ModelSpec(
        id = "qwen3-0.6b-int8",
        displayName = "Qwen3 0.6B INT8",
        fileName = "Qwen3-0.6B.litertlm",
        url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
        sizeBytes = 613_722_264L,
        sha256 = "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108",
        contextTokens = 4096,
        minRamGb = 8,
        recommendedFor = "Alternatif untuk perangkat 8 GB+ RAM",
        description = "Kuantisasi INT8 berukuran sekitar 585 MB dengan kualitas jawaban lebih konsisten. Konteks 4096 token.",
        disableThinking = true
    )

    val GEMMA_4_E2B = ModelSpec(
        id = "gemma-4-e2b-it",
        displayName = "Gemma 4 E2B IT",
        fileName = "gemma-4-E2B-it.litertlm",
        url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        sizeBytes = 2_481_831_936L,
        sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
        contextTokens = 4096,
        minRamGb = 8,
        recommendedFor = "Disarankan untuk perangkat 8 GB+ RAM",
        description = "Model lebih besar sekitar 2,3 GB dengan pemahaman bahasa Indonesia yang lebih baik. Membutuhkan ruang penyimpanan dan RAM yang lega.",
        disableThinking = false
    )

    val ALL: List<ModelSpec> = listOf(QWEN_06_INT4_4GB, QWEN_06_4BIT, QWEN_06_INT8, GEMMA_4_E2B)

    fun byId(id: String): ModelSpec? = ALL.firstOrNull { it.id == id }
}
