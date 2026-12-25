package com.kitoha.moonroute.place

import com.kitoha.moonroute.validation.VisibleText
import jakarta.validation.constraints.Size

class SearchPlaceRequest(
    @field:Size(min = 1, max = 50)
    @field:VisibleText
    val query: String,
)
