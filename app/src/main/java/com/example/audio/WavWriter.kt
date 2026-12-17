package com.example.audio

import java.io.File
import java.io.RandomAccessFile

/**
 * Thread-safe, allocation-free WAV writer for 16-bit mono PCM audio.
 */
class WavWriter(
    val outputFile: File,
    private val sampleRate: Int,
    maxSamplesPerWrite: Int = 4096
) {
    private val raf: RandomAccessFile
    private val byteBuffer = ByteArray(maxSamplesPerWrite * 2)
    private var totalAudioBytes: Long = 0
    private var isClosed = false

    init {
        outputFile.parentFile?.mkdirs()
        raf = RandomAccessFile(outputFile, "rw")
        raf.setLength(0)
        writeHeader(0L)
    }

    @Synchronized
    fun writeSamples(samples: ShortArray, count: Int) {
        if (isClosed || count <= 0) return
        var offset = 0
        val maxChunk = byteBuffer.size / 2
        while (offset < count) {
            val chunk = minOf(maxChunk, count - offset)
            var b = 0
            for (i in 0 until chunk) {
                val s = samples[offset + i].toInt()
                byteBuffer[b++] = (s and 0xFF).toByte()
                byteBuffer[b++] = ((s ushr 8) and 0xFF).toByte()
            }
            raf.write(byteBuffer, 0, b)
            totalAudioBytes += b.toLong()
            offset += chunk
        }
    }

    @Synchronized
    fun close(): Long {
        if (isClosed) {
            return ((totalAudioBytes / 2.0) / sampleRate * 1000.0).toLong()
        }
        isClosed = true
        val durationMs = ((totalAudioBytes / 2.0) / sampleRate * 1000.0).toLong()
        raf.seek(0)
        writeHeader(totalAudioBytes)
        raf.close()
        return durationMs
    }

    private fun writeHeader(dataSize: Long) {
        val totalDataLen = dataSize + 36
        val byteRate = sampleRate * 2 // 16-bit mono
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen.toInt())

        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()

        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1)
        writeShortLE(header, 22, 1)
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, 2)
        writeShortLE(header, 34, 16)

        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, dataSize.toInt())

        raf.write(header)
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
