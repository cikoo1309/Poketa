package com.poketa.app.ai

object ModelDownloadPolicy {
    const val FREE_SPACE_MARGIN_BYTES = 64L * 1024L * 1024L

    fun requiredBytes(modelBytes: Long): Long = modelBytes + FREE_SPACE_MARGIN_BYTES

    fun hasEnoughSpace(usableBytes: Long, modelBytes: Long): Boolean =
        usableBytes <= 0L || usableBytes >= requiredBytes(modelBytes)
}
