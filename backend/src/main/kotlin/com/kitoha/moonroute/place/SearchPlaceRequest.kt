package com.kitoha.moonroute.place

import com.kitoha.moonroute.meeting.WITHOUT_CONTROL_CHARACTERS
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

class SearchPlaceRequest(
    @field:Size(min = 1, max = 50)
    @field:Pattern(regexp = WITHOUT_CONTROL_CHARACTERS)
    val query: String,
)
