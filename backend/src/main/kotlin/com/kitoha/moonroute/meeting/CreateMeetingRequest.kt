package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.validation.VisibleText
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Size
import java.time.LocalDate

class CreateMeetingRequest(title: String, @field:Valid val place: PlaceRequest, val meetDate: LocalDate) {
    @field:Size(min = 1, max = 50)
    @field:VisibleText
    val title: String = title.trim()
}

class UpdateMeetingRequest(title: String, @field:Valid val place: PlaceRequest?, val meetDate: LocalDate?) {
    @field:Size(min = 1, max = 50)
    @field:VisibleText
    val title: String = title.trim()
}

class PlaceRequest(
    name: String,
    @field:DecimalMin(MIN_LAT)
    @field:DecimalMax(MAX_LAT)
    val lat: Double,
    @field:DecimalMin(MIN_LNG)
    @field:DecimalMax(MAX_LNG)
    val lng: Double,
) {
    @field:Size(min = 1, max = 100)
    @field:VisibleText
    val name: String = name.trim()
}
