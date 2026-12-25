package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType
import com.kitoha.moonroute.timetable.PastTimetableCleaner
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.ZoneOffset

private const val BUS_LINE = "SEOUL_BUS"
private const val BUS_SOURCE = "서울특별시 노선정보조회 서비스"
private const val BATCH_SIZE = 1_000

@Repository
class BusTimetableStore(
    private val jdbc: JdbcTemplate,
    private val client: JdbcClient,
    private val pastTimetables: PastTimetableCleaner,
) {
    fun activeRouteCounts(): Map<DayType, Int> = client
        .sql(
            """
            select stop.day_type, count(distinct stop.route_id) as route_count
            from bus_route_stop stop join bus_route route on route.id = stop.route_id
            where route.version_id = (
                select id from timetable_version
                where line = :line and status = 'ACTIVE'
                order by effective_from desc
                limit 1
            )
            group by stop.day_type
            """.trimIndent(),
        ).param("line", BUS_LINE)
        .query { row, _ -> DayType.valueOf(row.getString("day_type")) to row.getInt("route_count") }
        .list()
        .filterNotNull()
        .toMap()

    @Transactional
    fun activate(timetable: BusTimetable, loadedAt: Instant) {
        retireSameDate(timetable)
        val versionId = insertVersion(timetable, loadedAt)
        saveStops(timetable)
        val routeIds = saveRoutes(timetable, versionId)
        insertAll(
            "insert into bus_route_stop (route_id, day_type, seq, stop_id, last_departure_sec) values (?, ?, ?, ?, ?)",
            timetable.stopsByDay.flatMap { (dayType, stopsByRoute) ->
                stopsByRoute.flatMap { (sourceRouteId, stops) ->
                    val routeId = routeIds.getValue(sourceRouteId)
                    stops.map { arrayOf<Any?>(routeId, dayType.name, it.seq, it.stop.id, it.lastDepartureSec) }
                }
            },
        )
        pastTimetables.keepOnlyLatestPast(BUS_LINE, loadedAt)
    }

    private fun retireSameDate(timetable: BusTimetable) {
        client
            .sql(
                """
                update timetable_version set status = 'RETIRED'
                where line = :line and effective_from = :baseDate and status = 'ACTIVE'
                """.trimIndent(),
            ).param("line", BUS_LINE)
            .param("baseDate", timetable.baseDate)
            .update()
    }

    private fun insertVersion(timetable: BusTimetable, loadedAt: Instant): Long = client
        .sql(
            """
            insert into timetable_version (line, source, base_date, effective_from, status, loaded_at)
            values (:line, :source, :baseDate, :baseDate, 'ACTIVE', :loadedAt)
            returning id
            """.trimIndent(),
        ).param("line", BUS_LINE)
        .param("source", BUS_SOURCE)
        .param("baseDate", timetable.baseDate)
        .param("loadedAt", loadedAt.atOffset(ZoneOffset.UTC))
        .query(Long::class.java)
        .single()

    private fun saveStops(timetable: BusTimetable) = insertAll(
        """
        insert into bus_stop (id, ars_id, name, lat, lng) values (?, ?, ?, ?, ?)
        on conflict (id) do update
        set ars_id = excluded.ars_id, name = excluded.name, lat = excluded.lat, lng = excluded.lng
        """.trimIndent(),
        timetable.stopsByDay.values
            .flatMap { it.values }
            .flatten()
            .map { it.stop }
            .distinctBy { it.id }
            .map { arrayOf<Any?>(it.id, it.arsId, it.name, it.lat, it.lng) },
    )

    private fun saveRoutes(timetable: BusTimetable, versionId: Long): Map<String, Long> {
        insertAll(
            "insert into bus_route (version_id, source_route_id, name, type, headway_min) values (?, ?, ?, ?, ?)",
            timetable.routes.map { arrayOf<Any?>(versionId, it.id, it.name, it.type.name, it.headwayMin) },
        )
        return client
            .sql("select source_route_id, id from bus_route where version_id = :versionId")
            .param("versionId", versionId)
            .query { row, _ -> row.getString("source_route_id") to row.getLong("id") }
            .list()
            .filterNotNull()
            .toMap()
    }

    private fun insertAll(sql: String, rows: List<Array<Any?>>) =
        rows.chunked(BATCH_SIZE).forEach { jdbc.batchUpdate(sql, it) }
}
