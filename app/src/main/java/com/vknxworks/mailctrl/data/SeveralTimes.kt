package com.vknxworks.mailctrl.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Tries [block] up to [times] times, with [pauseMs] in between; the last failure is thrown. */
suspend fun <T> severalTimes(times: Int, pauseMs: Long, block: suspend () -> T): T {
    repeat(times - 1) {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            delay(pauseMs)
        }
    }
    return block()
}
