package com.kitoha.moonroute.place

import com.kitoha.moonroute.timetable.StationNames
import com.kitoha.moonroute.timetable.metersBetween
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

private const val SAME_STATION_METERS = 700.0

@Repository
class StationSearch(private val jdbc: JdbcClient) {
    private data class LineStation(
        val line: String,
        val name: String,
        val lat: Double,
        val lng: Double,
        val supported: Boolean,
    )

    fun search(query: String): List<PlaceResponse> {
        val keyword = StationNicknames.toStationName(query)
        if (keyword.isEmpty()) return emptyList()
        return stationsContaining(keyword)
            .groupBy { it.name }
            .values
            .flatMap(::splitByLocation)
            .sortedWith(closestMatchFirst(keyword))
            .map(::toPlace)
    }

    private fun stationsContaining(keyword: String): List<LineStation> = jdbc
        .sql(
            "select line, name, lat, lng, supported from station where position(:keyword in name) > 0 order by line, name",
        )
        .param("keyword", keyword)
        .query { row, _ ->
            LineStation(
                line = row.getString("line"),
                name = row.getString("name"),
                lat = row.getDouble("lat"),
                lng = row.getDouble("lng"),
                supported = row.getBoolean("supported"),
            )
        }.list()
        .filterNotNull()

    private fun splitByLocation(sameNamed: List<LineStation>): List<List<LineStation>> =
        sameNamed.fold(emptyList<List<LineStation>>()) { places, station ->
            val index = places.indexOfFirst { it.first().isNear(station) }
            if (index < 0) places.plusElement(listOf(station)) else places.withAdded(index, station)
        }

    private fun List<List<LineStation>>.withAdded(index: Int, station: LineStation) =
        mapIndexed { current, stations -> if (current == index) stations + station else stations }

    private fun LineStation.isNear(other: LineStation) =
        metersBetween(lat, lng, other.lat, other.lng) <= SAME_STATION_METERS

    private fun closestMatchFirst(keyword: String) =
        compareByDescending<List<LineStation>> { it.first().name == keyword }
            .thenByDescending { it.first().name.startsWith(keyword) }
            .thenByDescending { it.size }
            .thenBy { it.first().name }

    private fun toPlace(stations: List<LineStation>): PlaceResponse {
        val name = "${stations.first().name}역"
        return PlaceResponse(
            name = name,
            description = stations.joinToString(" · ") { it.line },
            label = name,
            lat = stations.first().lat,
            lng = stations.first().lng,
            supported = stations.any { it.supported },
        )
    }
}
