package com.kitoha.moonroute.place

import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/places")
class PlaceController(private val places: PlaceSearch) {
    @PostMapping("/search")
    fun search(@Valid @RequestBody request: SearchPlaceRequest): PlaceSearchResponse =
        PlaceSearchResponse(places.search(request.query), GtxStations.matching(request.query))
}
