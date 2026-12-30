package com.drdisagree.teledrive.core.network

import kotlin.concurrent.Volatile

/** Lets a number of bytes per second through, shared by everyone who asks. */
class SpeedLimiter {

    /** Bytes per second; 0 lets everything through. */
    @Volatile
    var rate: Long = 0

    private var freeAt = 0L

    /** How much to move at once, small enough that a slow limit still flows evenly. */
    fun chunk(max: Int): Int = rate.let { if (it <= 0) max else (it / STEPS).coerceIn(MIN_CHUNK, max.toLong()).toInt() }

    fun take(bytes: Int) {
        val wait = synchronized(this) {
            val rate = rate
            if (rate <= 0) {
                freeAt = 0
                return
            }
            val now = System.nanoTime()
            val start = maxOf(freeAt, now)
            freeAt = start + bytes * NANOS / rate
            start - now
        }
        if (wait > 0) Thread.sleep(wait / 1_000_000, (wait % 1_000_000).toInt())
    }

    private companion object {
        const val NANOS = 1_000_000_000L
        const val STEPS = 10
        const val MIN_CHUNK = 512L
    }
}
