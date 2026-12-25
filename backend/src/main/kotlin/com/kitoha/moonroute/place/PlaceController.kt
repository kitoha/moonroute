package com.kitoha.moonroute.place

import jakarta.validation.constraints.Size
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/places")
class PlaceController(private val stations: StationSearch) {
    @GetMapping("/search")
    fun search(@RequestParam("q") @Size(min = 1, max = 50) query: String): PlaceSearchResponse =
        PlaceSearchResponse(stations.search(query))
}
