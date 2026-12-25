package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class BusRouteRepository(private val jdbc: JdbcClient) {
    private data class RouteHeader(val sourceId: String, val name: String, val headwaySec: Int?)

    fun load(versionIds: List<Long>, dayType: DayType): List<BusRoute> {
        if (versionIds.isEmpty()) return emptyList()
        val callsByRoute = callsByRoute(versionIds, dayType)
        if (callsByRoute.isEmpty()) return emptyList()
        val sections = sectionsByRoute(versionIds)
        return callsByRoute.mapNotNull { (route, calls) ->
            BusRoute.orNull(route.name, route.headwaySec, calls, sections[route.sourceId].orEmpty())
        }
    }

    private fun callsByRoute(versionIds: List<Long>, dayType: DayType): Map<RouteHeader, List<BusCall>> {
        val calls = LinkedHashMap<RouteHeader, MutableList<BusCall>>()
        val stops = HashMap<Long, BusStopPlace>()
        jdbc
            .sql(
                """
                select route.source_route_id, route.name as route_name, route.headway_min,
                       call.seq, call.last_departure_sec, stop.id as stop_id, stop.name as stop_name, stop.lat, stop.lng
                from bus_route route
                join bus_route_stop call on call.route_id = route.id
                join bus_stop stop on stop.id = call.stop_id
                where route.version_id in (:versionIds) and call.day_type = :dayType and route.type <> 'NIGHT'
                order by route.id, call.seq
                """.trimIndent(),
            ).param("versionIds", versionIds)
            .param("dayType", dayType.name)
            .query { row ->
                val header =
                    RouteHeader(
                        sourceId = row.getString("source_route_id"),
                        name = row.getString("route_name"),
                        headwaySec = (row.getObject("headway_min") as Int?)?.let { it * 60 },
                    )
                val stop =
                    stops.getOrPut(row.getLong("stop_id")) {
                        BusStopPlace(
                            id = row.getLong("stop_id"),
                            name = row.getString("stop_name"),
                            point = GeoPoint(row.getDouble("lat"), row.getDouble("lng")),
                        )
                    }
                calls.getOrPut(header) { mutableListOf() } +=
                    BusCall(row.getInt("seq"), stop, row.getObject("last_departure_sec") as Int?)
            }
        return calls
    }

    private fun sectionsByRoute(versionIds: List<Long>): Map<String, Map<Int, BusSection>> {
        val sections = HashMap<String, MutableMap<Int, BusSection>>()
        jdbc
            .sql(
                """
                select source_route_id, seq, from_stop_id, to_stop_id,
                       array_agg(hour order by hour) as hours, array_agg(travel_sec order by hour) as travel_secs
                from bus_section_time
                where version_id in (:versionIds)
                group by source_route_id, seq, from_stop_id, to_stop_id
                """.trimIndent(),
            ).param("versionIds", versionIds)
            .query { row ->
                val hours = (row.getArray("hours").array as Array<*>).map { (it as Number).toInt() }
                val travelSecs = (row.getArray("travel_secs").array as Array<*>).map { (it as Number).toInt() }
                sections.getOrPut(row.getString("source_route_id")) { HashMap() }[row.getInt("seq")] =
                    BusSection(row.getLong("from_stop_id"), row.getLong("to_stop_id"), hours.zip(travelSecs).toMap())
            }
        return sections
    }
}
