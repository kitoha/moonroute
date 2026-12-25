package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.timetable.PastTimetableCleaner
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.ZoneOffset

private const val SECTION_LINE = "SEOUL_BUS_SECTION"
private const val SECTION_SOURCE = "서울시 버스노선별 정류장 구간별 운행시간"
private const val SECTION_BATCH_SIZE = 5_000

@Repository
class BusSectionTimeStore(
    private val jdbc: JdbcTemplate,
    private val client: JdbcClient,
    private val pastTimetables: PastTimetableCleaner,
) {
    fun activeRouteCount(): Int = client
        .sql(
            """
            select count(distinct source_route_id) from bus_section_time
            where version_id = (
                select id from timetable_version
                where line = :line and status = 'ACTIVE'
                order by effective_from desc
                limit 1
            )
            """.trimIndent(),
        ).param("line", SECTION_LINE)
        .query(Int::class.java)
        .single()

    @Transactional
    fun activate(times: BusSectionTimes, loadedAt: Instant) {
        client
            .sql(
                """
                update timetable_version set status = 'RETIRED'
                where line = :line and effective_from = :baseDate and status = 'ACTIVE'
                """.trimIndent(),
            ).param("line", SECTION_LINE)
            .param("baseDate", times.baseDate)
            .update()
        val versionId =
            client
                .sql(
                    """
                    insert into timetable_version (line, source, base_date, effective_from, status, loaded_at)
                    values (:line, :source, :baseDate, :baseDate, 'ACTIVE', :loadedAt)
                    returning id
                    """.trimIndent(),
                ).param("line", SECTION_LINE)
                .param("source", SECTION_SOURCE)
                .param("baseDate", times.baseDate)
                .param("loadedAt", loadedAt.atOffset(ZoneOffset.UTC))
                .query(Long::class.java)
                .single()
        times.sections
            .asSequence()
            .flatMap { section ->
                section.travelSecByHour.asSequence().map { (hour, sec) ->
                    arrayOf<Any?>(
                        versionId,
                        section.routeId,
                        section.seq,
                        hour,
                        section.fromStopId,
                        section.toStopId,
                        sec,
                    )
                }
            }.chunked(SECTION_BATCH_SIZE)
            .forEach {
                jdbc.batchUpdate(
                    """
                    insert into bus_section_time
                        (version_id, source_route_id, seq, hour, from_stop_id, to_stop_id, travel_sec)
                    values (?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    it,
                )
            }
        pastTimetables.keepOnlyLatestPast(SECTION_LINE, loadedAt)
    }
}
