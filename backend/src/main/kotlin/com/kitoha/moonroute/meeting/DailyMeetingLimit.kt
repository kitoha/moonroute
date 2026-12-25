package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.Instant

@Component
class DailyMeetingLimit(
    private val jdbc: JdbcClient,
    private val clock: Clock,
    @Value("\${moonroute.meeting.daily-limit}") private val limit: Int,
) {
    init {
        require(limit > 0) { "DAILY_MEETING_LIMIT must be positive, but is $limit" }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun countOrReject() {
        val now = clock.instant()
        val counted = jdbc
            .sql(COUNT_WITHIN_LIMIT)
            .param("today", now.atZone(SEOUL).toLocalDate())
            .param("limit", limit)
            .update()
        if (counted == 0) throw ApiException(ErrorCode.DAILY_MEETING_LIMIT, retryAfter = untilTomorrow(now))
    }

    private fun untilTomorrow(now: Instant): Duration {
        val tomorrow = now.atZone(SEOUL).toLocalDate().plusDays(1).atStartOfDay(SEOUL)
        return Duration.between(now, tomorrow)
    }

    private companion object {
        const val COUNT_WITHIN_LIMIT = """
            insert into meeting_creation_count as total (created_on, meeting_count)
            values (:today, 1)
            on conflict (created_on)
            do update set meeting_count = total.meeting_count + 1 where total.meeting_count < :limit
        """
    }
}
