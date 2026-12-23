package com.kitoha.moonroute.timetable

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class StopTimeCorrectorTest {
    private val corrector =
        StopTimeCorrector.learnFrom(listOf(listOf(stop("라", "10:00"), stop("다", "10:03"), stop("나", "10:05"))))

    @Test
    fun keepsCorrectTimesUntouched() {
        val stops = listOf(stop("가", "23:50"), stop("나", "24:01"))

        assertEquals(stops, corrector.correct(stops))
    }

    @Test
    fun dropsOnlyTheStopWithTheWrongTime() {
        val stops = listOf(stop("가", "23:40"), stop("나", "23:45"), stop("다", "05:32"), stop("라", "23:52"))

        assertEquals(listOf("가", "나", "라"), assertNotNull(corrector.correct(stops)).map { it.stationName })
    }

    @Test
    fun rejectsTrainWhenTheWrongStopIsUnclear() {
        val swapped = listOf(stop("가", "23:40"), stop("나", "23:45"), stop("다", "23:44"), stop("라", "23:52"))
        val reversed = listOf(stop("가", "23:52"), stop("나", "23:45"), stop("다", "23:40"), stop("라", "23:30"))

        assertNull(corrector.correct(swapped))
        assertNull(corrector.correct(reversed))
    }

    @Test
    fun estimatesMissingTerminalArrivalFromOtherTrains() {
        val stops = listOf(stop("나", "24:00"), stop("다", "24:02"), stop("라", null))

        val terminal = assertNotNull(corrector.correct(stops)).last()

        assertEquals("라", terminal.stationName)
        assertEquals(clock("24:05"), terminal.arrivalSec)
        assertNull(terminal.departureSec)
    }

    @Test
    fun neverEstimatesTimeInTheMiddleOrOnUnknownSegment() {
        val missingMiddle = listOf(stop("나", "24:00"), stop("다", null), stop("라", "24:05"))
        val unknownSegment = listOf(stop("나", "24:00"), stop("하", null))

        assertEquals(listOf("나", "라"), assertNotNull(corrector.correct(missingMiddle)).map { it.stationName })
        assertEquals(listOf("나"), assertNotNull(corrector.correct(unknownSegment)).map { it.stationName })
    }
}
