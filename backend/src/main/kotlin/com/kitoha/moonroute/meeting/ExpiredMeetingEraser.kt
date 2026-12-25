package com.kitoha.moonroute.meeting

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.ZoneOffset

@Service
class ExpiredMeetingEraser(private val jdbc: JdbcClient, private val clock: Clock) {
    @Transactional
    fun erase(): EraseReport {
        val now = clock.instant().atOffset(ZoneOffset.UTC)
        jdbc.sql(LOCK_EXPIRED_MEETINGS).param("now", now).query().listOfRows()
        val participantCount = jdbc.sql(ERASE_AND_COUNT_PARTICIPANTS).param("now", now).query(Int::class.java).single()
        val meetingCount = jdbc.sql(ERASE_AND_COUNT_MEETINGS).param("now", now).query(Int::class.java).single()
        return EraseReport(meetingCount, participantCount)
    }

    private companion object {
        const val LOCK_EXPIRED_MEETINGS =
            "select id from meeting where expires_at <= :now order by id for update"

        const val ERASE_AND_COUNT_PARTICIPANTS = """
            with erased as (
                delete from participant
                using meeting
                where participant.meeting_id = meeting.id and meeting.expires_at <= :now
                returning meeting.meet_date
            ), counted as (
                insert into meeting_daily_count as total (meet_date, meeting_count, participant_count)
                select meet_date, 0, count(*) from erased group by meet_date
                on conflict (meet_date)
                do update set participant_count = total.participant_count + excluded.participant_count
            )
            select count(*) from erased
        """

        const val ERASE_AND_COUNT_MEETINGS = """
            with erased as (
                delete from meeting where expires_at <= :now returning meet_date
            ), counted as (
                insert into meeting_daily_count as total (meet_date, meeting_count, participant_count)
                select meet_date, count(*), 0 from erased group by meet_date
                on conflict (meet_date)
                do update set meeting_count = total.meeting_count + excluded.meeting_count
            )
            select count(*) from erased
        """
    }
}

data class EraseReport(val meetingCount: Int, val participantCount: Int)
