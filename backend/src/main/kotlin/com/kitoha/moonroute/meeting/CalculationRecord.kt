package com.kitoha.moonroute.meeting

import org.slf4j.LoggerFactory
import java.time.Duration

private const val BYTES_PER_MEGABYTE = 1024 * 1024

internal class CalculationRecord {
    private val startedNanos = System.nanoTime()
    private var waited = Duration.ZERO

    fun <T> measureWait(wait: () -> T): T {
        val waitStartedNanos = System.nanoTime()
        return try {
            wait()
        } finally {
            waited = elapsedSince(waitStartedNanos)
        }
    }

    fun finish(outcome: String) {
        val runtime = Runtime.getRuntime()
        log.atInfo()
            .addKeyValue("event", "last_train_calculation")
            .addKeyValue("outcome", outcome)
            .addKeyValue("totalMs", elapsedSince(startedNanos).toMillis())
            .addKeyValue("waitMs", waited.toMillis())
            .addKeyValue("heapUsedMb", (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MEGABYTE)
            .log("Last train calculation finished as {}", outcome)
    }

    private fun elapsedSince(nanos: Long) = Duration.ofNanos(System.nanoTime() - nanos)

    private companion object {
        private val log = LoggerFactory.getLogger(CalculationRecord::class.java)
    }
}
