package com.kitoha.moonroute.place

class PlaceSearchResponse(val places: List<PlaceResponse>)

data class PlaceResponse(
    val name: String,
    val description: String,
    val label: String,
    val lat: Double,
    val lng: Double,
)
