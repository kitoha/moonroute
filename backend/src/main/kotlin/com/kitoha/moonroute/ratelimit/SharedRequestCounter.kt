package com.kitoha.moonroute.ratelimit

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.time.Clock
import java.util.concurrent.atomic.AtomicLong

@Component
class SharedRequestCounter(private val jdbc: JdbcClient, private val clock: Clock) {
    private val lastErasedAt = AtomicLong()

    fun isWithinLimit(client: ClientNetwork, kind: RequestKind): Boolean {
        val minute = clock.minuteNumber()
        if (lastErasedAt.getAndSet(minute) != minute) erasePastMinutes()
        val count = jdbc
            .sql(COUNT)
            .param("minute", minute)
            .param("requesterHash", hashOf(client, kind))
            .query(Int::class.java)
            .single()
        return count <= kind.limitFor(client)
    }

    fun erasePastMinutes(): Int = jdbc.sql(ERASE_PAST).param("previousMinute", clock.minuteNumber() - 1).update()

    private fun hashOf(client: ClientNetwork, kind: RequestKind): String = MessageDigest
        .getInstance("SHA-256")
        .digest("${kind.name} ${client.address}".toByteArray())
        .toHexString()

    private companion object {
        const val COUNT = """
            insert into request_count as total (minute, requester_hash, request_count)
            values (:minute, :requesterHash, 1)
            on conflict (minute, requester_hash)
            do update set request_count = total.request_count + 1
            returning request_count
        """

        const val ERASE_PAST = """
            delete from request_count
            where (minute, requester_hash) in (
                select minute, requester_hash from request_count
                where minute < :previousMinute
                for update skip locked
            )
        """
    }
}
