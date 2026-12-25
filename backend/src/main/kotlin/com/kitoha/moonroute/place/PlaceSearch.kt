package com.kitoha.moonroute.place

import org.springframework.stereotype.Service

private const val MAX_PLACES = 10

@Service
class PlaceSearch(private val stations: StationSearch, private val busStops: BusStopSearch) {
    fun search(query: String): List<PlaceResponse> {
        val foundStations = stations.search(query).take(MAX_PLACES)
        if (foundStations.size == MAX_PLACES) return foundStations
        return (foundStations + busStops.search(query)).take(MAX_PLACES)
    }
}
