package com.kitoha.moonroute.place

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

private const val MAX_PLACES = 10
private val digit = Regex("\\p{N}")

@Service
class PlaceSearch(private val stations: StationSearch, private val busStops: BusStopSearch) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun search(query: String): List<PlaceResponse> = try {
        stationsThenBusStops(query)
    } catch (exception: RuntimeException) {
        log.error("장소 검색 실패({}): \"{}\"", exception.javaClass.simpleName, query.replace(digit, "#"))
        throw exception
    }

    private fun stationsThenBusStops(query: String): List<PlaceResponse> {
        val foundStations = stations.search(query).take(MAX_PLACES)
        if (foundStations.size == MAX_PLACES) return foundStations
        return (foundStations + busStops.search(query)).take(MAX_PLACES)
    }
}
