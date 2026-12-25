package com.kitoha.moonroute.ratelimit

import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

private const val SECONDS_PER_MINUTE = 60L

internal fun Clock.minuteNumber(): Long = instant().epochSecond / SECONDS_PER_MINUTE

@Component
class RequestCounter(private val clock: Clock) {
    private data class Requester(val address: String, val kind: RequestKind)

    private class Minute(val number: Long) {
        val counts = ConcurrentHashMap<Requester, Int>()
    }

    private val current = AtomicReference(Minute(clock.minuteNumber()))

    fun isWithinLimit(client: ClientNetwork, kind: RequestKind): Boolean {
        val now = clock.minuteNumber()
        val minute = current.updateAndGet { if (it.number == now) it else Minute(now) }
        val count = minute.counts.merge(Requester(client.address, kind), 1, Int::plus) ?: 1
        return count <= kind.limitFor(client)
    }

    fun secondsUntilReset(): Long = SECONDS_PER_MINUTE - clock.instant().epochSecond % SECONDS_PER_MINUTE
}
