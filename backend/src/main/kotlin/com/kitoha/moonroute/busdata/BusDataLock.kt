package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.util.UUID

@Component
class BusDataLock(private val store: BusRawStore, private val clock: Clock) {
    fun <T> withLock(action: () -> T): T {
        val holder = UUID.randomUUID()
        val now = clock.instant()
        if (!store.tryLock(holder, now, now + LEASE)) throw ApiException(ErrorCode.BUS_DATA_BUSY)
        return try {
            action()
        } finally {
            store.unlock(holder)
        }
    }

    private companion object {
        val LEASE: Duration = Duration.ofMinutes(6)
    }
}
