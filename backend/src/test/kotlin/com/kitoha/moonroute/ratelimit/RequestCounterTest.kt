package com.kitoha.moonroute.ratelimit

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RequestCounterTest {
    private val client = ClientNetwork("client")
    private var now = Instant.parse("2026-12-24T12:00:50Z")
    private val counter = RequestCounter(object : Clock() {
        override fun instant() = now

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = this
    })

    @Test
    fun allowsRequestsAgainInTheNextMinute() {
        repeat(10) { assertTrue(counter.isWithinLimit(client, RequestKind.CREATE_MEETING)) }
        assertFalse(counter.isWithinLimit(client, RequestKind.CREATE_MEETING))
        assertEquals(10, counter.secondsUntilReset())

        now = now.plusSeconds(10)

        assertTrue(counter.isWithinLimit(client, RequestKind.CREATE_MEETING))
    }

    @Test
    fun countsSimultaneousRequestsExactly() {
        val accepted = AtomicInteger()
        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            repeat(1_000) {
                executor.submit {
                    if (counter.isWithinLimit(client, RequestKind.OTHER)) accepted.incrementAndGet()
                }
            }
        }

        assertEquals(RequestKind.OTHER.perMinute, accepted.get())
    }
}
