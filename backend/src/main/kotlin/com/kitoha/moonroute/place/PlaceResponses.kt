package com.kitoha.moonroute.place

class PlaceSearchResponse(val places: List<PlaceResponse>, val unsupportedStations: List<String>)

data class PlaceResponse(
    val name: String,
    val description: String,
    val label: String,
    val lat: Double,
    val lng: Double,
    val supported: Boolean = true,
)
