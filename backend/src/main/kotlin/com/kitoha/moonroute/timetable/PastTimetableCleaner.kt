package com.kitoha.moonroute.timetable

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.ZoneId

private const val DAYS_MEETINGS_STAY_OPEN = 3L
private val SERVICE_ZONE = ZoneId.of("Asia/Seoul")

@Component
class PastTimetableCleaner(private val jdbc: JdbcClient) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun keepOnlyLatestPast(line: String, now: Instant): Int = jdbc
        .sql(DELETE_ALL_BUT_LATEST_PAST)
        .param("line", line)
        .param("oldestOpenDate", now.atZone(SERVICE_ZONE).toLocalDate().minusDays(DAYS_MEETINGS_STAY_OPEN))
        .update()

    private companion object {
        const val DELETE_ALL_BUT_LATEST_PAST = """
            with past as (
                select id, row_number() over (order by id desc) as recency
                from timetable_version
                where line = :line
                  and (
                      status = 'RETIRED'
                      or effective_from < (
                          select max(effective_from) from timetable_version
                          where line = :line and status = 'ACTIVE' and effective_from <= :oldestOpenDate
                      )
                  )
            )
            delete from timetable_version where id in (select id from past where recency > 1)
        """
    }
}
