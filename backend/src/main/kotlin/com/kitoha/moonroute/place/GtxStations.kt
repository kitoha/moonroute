package com.kitoha.moonroute.place

import com.kitoha.moonroute.timetable.StationNames

private const val MIN_KEYWORD_LENGTH = 2

object GtxStations {
    private val namesWithoutOtherLines = listOf("동탄", "운정중앙", "킨텍스")

    fun matching(query: String): List<String> {
        val keyword = StationNames.normalize(query)
        if (keyword.length < MIN_KEYWORD_LENGTH) return emptyList()
        return namesWithoutOtherLines.filter { keyword in it }.map { "${it}역" }
    }
}
