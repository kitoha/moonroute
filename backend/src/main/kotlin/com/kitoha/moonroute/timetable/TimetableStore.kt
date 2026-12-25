package com.kitoha.moonroute.timetable

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Repository
class TimetableStore(
    private val jdbc: JdbcTemplate,
    private val client: JdbcClient,
    private val pastTimetables: PastTimetableCleaner,
) {
    @Transactional
    fun saveStations(stations: List<StationLocation>, transfers: List<TransferPlanner.PlannedTransfer>) {
        insertAll(
            """
            insert into station (line, name, lat, lng, supported) values (?, ?, ?, ?, ?)
            on conflict (line, name) do update
            set lat = excluded.lat, lng = excluded.lng, supported = excluded.supported
            """.trimIndent(),
            stations.map {
                arrayOf<Any?>(it.line.label, it.name, it.lat, it.lng, ServiceScope.isServed(it.line, it.name))
            },
        )
        val stationIds = stationIds()
        client.sql("delete from transfer").update()
        insertAll(
            "insert into transfer (from_station_id, to_station_id, walk_sec) values (?, ?, ?)",
            transfers.map {
                arrayOf<Any?>(
                    stationIds.getValue(it.from.line.label to it.from.name),
                    stationIds.getValue(it.to.line.label to it.to.name),
                    it.walkSec,
                )
            },
        )
    }

    fun activeTrainCount(line: MetroLine): Int? = client
        .sql(
            """
                select count(train.id)
                from timetable_version version join train on train.version_id = version.id
                where version.line = :line and version.status = 'ACTIVE'
                group by version.id, version.effective_from
                order by version.effective_from desc
                limit 1
            """.trimIndent(),
        ).param("line", line.label)
        .query(Int::class.java)
        .optional()
        .orElse(null)

    @Transactional
    fun activate(timetable: LineTimetable, clock: Clock) {
        client
            .sql(
                """
                update timetable_version set status = 'RETIRED'
                where line = :line and effective_from = :effectiveFrom and status = 'ACTIVE'
                """.trimIndent(),
            ).param("line", timetable.line.label)
            .param("effectiveFrom", timetable.baseDate)
            .update()
        val versionId =
            client
                .sql(
                    """
                    insert into timetable_version (line, source, base_date, effective_from, status, loaded_at)
                    values (:line, :source, :baseDate, :baseDate, 'ACTIVE', :loadedAt)
                    returning id
                    """.trimIndent(),
                ).param("line", timetable.line.label)
                .param("source", timetable.source)
                .param("baseDate", timetable.baseDate)
                .param("loadedAt", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))
                .query(Long::class.java)
                .single()
        saveTrains(timetable, versionId)
        pastTimetables.keepOnlyLatestPast(timetable.line.label, clock.instant())
    }

    private fun saveTrains(timetable: LineTimetable, versionId: Long) {
        val stationIds =
            stationIds()
                .filterKeys { (line) -> line == timetable.line.label }
                .mapKeys { (key) -> key.second }
        val firstId = client.sql("select coalesce(max(id), 0) + 1 from train").query(Long::class.java).single()
        val trains =
            timetable.trains
                .flatMap { train -> train.dayTypes.map { it to train } }
                .mapIndexed { index, (dayType, train) -> Triple(firstId + index, dayType, train) }
        insertAll(
            """
            insert into train (id, version_id, train_no, day_type, terminal_station_id, express)
            values (?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            trains.map { (id, dayType, train) ->
                val terminalId = stationIds.getValue(train.stops.last().stationName)
                arrayOf<Any?>(id, versionId, train.trainNo, dayType.name, terminalId, train.express)
            },
        )
        insertAll(
            """
            insert into train_stop (train_id, stop_seq, station_id, arrival_sec, departure_sec)
            values (?, ?, ?, ?, ?)
            """.trimIndent(),
            trains.flatMap { (id, _, train) ->
                train.stops.mapIndexed { index, stop ->
                    arrayOf<Any?>(
                        id,
                        index + 1,
                        stationIds.getValue(stop.stationName),
                        stop.arrivalSec,
                        stop.departureSec,
                    )
                }
            },
        )
    }

    private fun stationIds(): Map<Pair<String, String>, Long> = client
        .sql("select id, line, name from station")
        .query { row, _ -> (row.getString("line") to row.getString("name")) to row.getLong("id") }
        .list()
        .filterNotNull()
        .toMap()

    private fun insertAll(sql: String, rows: List<Array<Any?>>) =
        rows.chunked(BATCH_SIZE).forEach { jdbc.batchUpdate(sql, it) }

    private companion object {
        const val BATCH_SIZE = 1_000
    }
}
