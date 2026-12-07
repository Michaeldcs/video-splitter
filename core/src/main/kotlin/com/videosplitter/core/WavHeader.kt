package com.videosplitter.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Canonical 44-byte RIFF/WAVE header for PCM data. */
object WavHeader {
    const val SIZE = 44

    fun build(sampleRate: Int, channels: Int, bitsPerSample: Int, dataBytes: Long): ByteArray {
        require(channels > 0 && sampleRate > 0 && bitsPerSample % 8 == 0)
        val data = dataBytes.coerceAtMost(0xFFFF_FFFFL - 36)
        val blockAlign = channels * bitsPerSample / 8
        val byteRate = sampleRate * blockAlign
        val b = ByteBuffer.allocate(SIZE).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray(Charsets.US_ASCII))
        b.putInt((36 + data).toInt())
        b.put("WAVE".toByteArray(Charsets.US_ASCII))
        b.put("fmt ".toByteArray(Charsets.US_ASCII))
        b.putInt(16)            // fmt chunk size
        b.putShort(1)           // PCM
        b.putShort(channels.toShort())
        b.putInt(sampleRate)
        b.putInt(byteRate)
        b.putShort(blockAlign.toShort())
        b.putShort(bitsPerSample.toShort())
        b.put("data".toByteArray(Charsets.US_ASCII))
        b.putInt(data.toInt())
        return b.array()
    }
}
