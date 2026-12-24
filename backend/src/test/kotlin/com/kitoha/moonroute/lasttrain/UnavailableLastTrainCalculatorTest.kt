package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import com.kitoha.moonroute.meeting.ParticipantStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class UnavailableLastTrainCalculatorTest {
    private val query =
        LastTrainQuery(
            place = GeoPoint(37.4979, 127.0276),
            home = GeoPoint(37.6812, 126.7712),
            meetDate = LocalDate.of(2026, 12, 23),
            dayType = DayType.WEEKDAY,
        )

    @Test
    fun alwaysFails() {
        val result = UnavailableLastTrainCalculator().calculate(query)

        assertEquals(LastTrainResult(ParticipantStatus.FAILED, null, null, null, emptyList(), false), result)
    }

    @Test
    fun hidesCoordinatesFromText() {
        val text = query.toString()

        assertFalse(listOf("37.4979", "127.0276", "37.6812", "126.7712").any { it in text })
    }
}
