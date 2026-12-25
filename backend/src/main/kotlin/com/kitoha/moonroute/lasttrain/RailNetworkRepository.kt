package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate

@Repository
class RailNetworkRepository(private val jdbc: JdbcClient) {
    fun versionIdsOn(date: LocalDate): List<Long> = jdbc
        .sql(
            """
            select distinct on (line) id
            from timetable_version
            where status = 'ACTIVE' and effective_from <= :date
            order by line, effective_from desc
            """.trimIndent(),
        ).param("date", date)
        .query(Long::class.java)
        .list()
        .filterNotNull()
        .sorted()

    fun load(versionIds: List<Long>, dayType: DayType): RailNetwork =
        RailNetwork(stations(), transfers(), trains(versionIds, dayType))

    private fun stations(): List<RailStation> = jdbc
        .sql("select id, line, name, lat, lng, supported from station order by id")
        .query { row, _ ->
            RailStation(
                id = row.getLong("id"),
                line = row.getString("line"),
                name = row.getString("name"),
                point = GeoPoint(row.getDouble("lat"), row.getDouble("lng")),
                supported = row.getBoolean("supported"),
            )
        }.list()
        .filterNotNull()

    private fun transfers(): List<StationTransfer> = jdbc
        .sql("select from_station_id, to_station_id, walk_sec from transfer")
        .query { row, _ ->
            StationTransfer(row.getLong("from_station_id"), row.getLong("to_station_id"), row.getInt("walk_sec"))
        }.list()
        .filterNotNull()

    private fun trains(versionIds: List<Long>, dayType: DayType): List<List<TrainStop>> {
        val stopsByTrain = LinkedHashMap<Long, MutableList<TrainStop>>()
        if (versionIds.isEmpty()) return emptyList()
        jdbc
            .sql(
                """
                select stop.train_id, stop.station_id, stop.arrival_sec, stop.departure_sec
                from train_stop stop join train on train.id = stop.train_id
                where train.version_id in (:versionIds) and train.day_type = :dayType
                order by stop.train_id, stop.stop_seq
                """.trimIndent(),
            ).param("versionIds", versionIds)
            .param("dayType", dayType.name)
            .query { row ->
                stopsByTrain.getOrPut(row.getLong("train_id")) { mutableListOf() } +=
                    TrainStop(
                        stationId = row.getLong("station_id"),
                        arrivalSec = row.getObject("arrival_sec") as Int?,
                        departureSec = row.getObject("departure_sec") as Int?,
                    )
            }
        return stopsByTrain.values.toList()
    }
}
