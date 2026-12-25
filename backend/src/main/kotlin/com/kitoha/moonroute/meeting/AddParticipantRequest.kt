package com.kitoha.moonroute.meeting

import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

class AddParticipantRequest(nickname: String, @field:Valid val home: HomeRequest) {
    @field:Size(min = 1, max = 20)
    @field:Pattern(regexp = WITHOUT_CONTROL_CHARACTERS)
    val nickname: String = nickname.trim()
}

class HomeRequest(
    label: String,
    @field:DecimalMin(MIN_LAT)
    @field:DecimalMax(MAX_LAT)
    val lat: Double,
    @field:DecimalMin(MIN_LNG)
    @field:DecimalMax(MAX_LNG)
    val lng: Double,
) {
    @field:Size(min = 1, max = 100)
    @field:Pattern(regexp = WITHOUT_CONTROL_CHARACTERS)
    val label: String = label.trim()
}
