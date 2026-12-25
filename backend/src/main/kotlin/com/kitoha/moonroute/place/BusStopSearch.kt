package com.kitoha.moonroute.place

import com.kitoha.moonroute.timetable.metersBetween
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

private const val SAME_STOP_METERS = 300.0
private const val MAX_ROUTES_SHOWN = 3

@Repository
class BusStopSearch(private val jdbc: JdbcClient) {
    private data class ServedStop(val name: String, val lat: Double, val lng: Double, val routes: List<String>)

    fun search(query: String): List<PlaceResponse> {
        val keyword = query.filterNot { it.isWhitespace() }
        if (keyword.isEmpty()) return emptyList()
        return stopsContaining(keyword)
            .groupBy { it.name }
            .values
            .flatMap(::splitByLocation)
            .sortedWith(closestMatchFirst(keyword))
            .map(::toPlace)
    }

    private fun stopsContaining(keyword: String): List<ServedStop> = jdbc
        .sql(
            """
            select stop.name, stop.lat, stop.lng, array_agg(distinct route.name order by route.name) as routes
            from bus_stop stop
            join bus_route_stop call on call.stop_id = stop.id
            join bus_route route on route.id = call.route_id
            join timetable_version version on version.id = route.version_id
            where version.status = 'ACTIVE' and position(:keyword in replace(stop.name, ' ', '')) > 0
            group by stop.id
            order by stop.name, stop.id
            """.trimIndent(),
        ).param("keyword", keyword)
        .query { row, _ ->
            ServedStop(
                name = row.getString("name"),
                lat = row.getDouble("lat"),
                lng = row.getDouble("lng"),
                routes = (row.getArray("routes").array as Array<*>).map { it.toString() },
            )
        }.list()
        .filterNotNull()

    private fun splitByLocation(sameNamed: List<ServedStop>): List<List<ServedStop>> =
        sameNamed.fold(emptyList()) { places, stop ->
            val index = places.indexOfFirst { it.first().isNear(stop) }
            if (index < 0) {
                places.plusElement(listOf(stop))
            } else {
                places.mapIndexed { current, stops -> if (current == index) stops + stop else stops }
            }
        }

    private fun ServedStop.isNear(other: ServedStop) = metersBetween(lat, lng, other.lat, other.lng) <= SAME_STOP_METERS

    private fun closestMatchFirst(keyword: String) =
        compareByDescending<List<ServedStop>> { it.first().name == keyword }
            .thenByDescending { it.first().name.startsWith(keyword) }
            .thenByDescending { it.routeNames().size }
            .thenBy { it.first().name }

    private fun List<ServedStop>.routeNames() = flatMap { it.routes }.distinct().sorted()

    private fun toPlace(stops: List<ServedStop>): PlaceResponse {
        val routes = stops.routeNames()
        val hiddenCount = routes.size - MAX_ROUTES_SHOWN
        val more = if (hiddenCount > 0) " 외 ${hiddenCount}개" else ""
        val stop = stops.first()
        return PlaceResponse(
            name = stop.name,
            description = "버스 정류장 · ${routes.take(MAX_ROUTES_SHOWN).joinToString()}$more",
            label = stop.name,
            lat = stop.lat,
            lng = stop.lng,
        )
    }
}
