package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import java.time.LocalDate

interface LastTrainCalculator {
    fun calculate(query: LastTrainQuery): LastTrainResult

    fun prepare(query: LastTrainQuery): () -> LastTrainResult = { calculate(query) }

    fun loadTimetable(meetDate: LocalDate, dayType: DayType) = Unit
}
