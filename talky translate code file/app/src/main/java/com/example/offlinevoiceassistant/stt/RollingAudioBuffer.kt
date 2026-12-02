package com.example.offlinevoiceassistant.stt

import java.util.ArrayDeque

/**
 * 🌀 RollingAudioBuffer (ULTRA FAST ZERO-COPY PUSH)
 * Maintains a dynamic sliding window of audio chunks without shifting arrays!
 */
class RollingAudioBuffer(val windowSize: Int = 480000) {
    private val chunks = ArrayDeque<ShortArray>()
    private var currentSize = 0
    private var totalPushed: Long = 0L
    private val lock = Any()

    fun push(chunk: ShortArray) {
        if (chunk.isEmpty()) return
        synchronized(lock) {
            chunks.addLast(chunk)
            currentSize += chunk.size
            totalPushed += chunk.size
            
            // Prevent unbounded OOM growth without shifting arrays!
            while (currentSize > windowSize && chunks.isNotEmpty()) {
                val oldest = chunks.first()
                if (currentSize - oldest.size >= windowSize) {
                    chunks.removeFirst()
                    currentSize -= oldest.size
                } else {
                    break
                }
            }
        }
    }

    val totalSamplesPushed: Long
        get() = synchronized(lock) { totalPushed }

    fun getWindow(): ShortArray {
        synchronized(lock) {
            // Allocate exactly once at requested reading time
            val result = ShortArray(currentSize)
            var offset = 0
            for (c in chunks) {
                System.arraycopy(c, 0, result, offset, c.size)
                offset += c.size
            }
            return result
        }
    }

    /**
     * 🚀 LIGHTWEIGHT PEEK: Get only the last N samples for VAD/Endpoint checks
     * without allocating a massive window array.
     */
    fun getLatest(count: Int): ShortArray {
        synchronized(lock) {
            val samplesNeeded = count.coerceAtMost(currentSize)
            if (samplesNeeded <= 0) return ShortArray(0)
            
            val result = ShortArray(samplesNeeded)
            var remaining = samplesNeeded
            var offset = samplesNeeded
            
            // Iterate backwards through chunks
            val iterator = chunks.descendingIterator()
            while (iterator.hasNext() && remaining > 0) {
                val chunk = iterator.next()
                val fromChunk = chunk.size.coerceAtMost(remaining)
                offset -= fromChunk
                System.arraycopy(chunk, chunk.size - fromChunk, result, offset, fromChunk)
                remaining -= fromChunk
            }
            return result
        }
    }

    fun clear() {
        synchronized(lock) {
            chunks.clear()
            currentSize = 0
            totalPushed = 0L
        }
    }

    val ready: Boolean
        get() = true

    val filledCount: Int
        get() = synchronized(lock) { currentSize }
}
