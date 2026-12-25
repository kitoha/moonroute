package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.meeting.DayType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimetableRulesTest {
    private val gangnam = StationLocation(MetroLine.LINE_2, "강남", 37.4979, 127.0276)
    private val yeoksam = StationLocation(MetroLine.LINE_2, "역삼", 37.5006, 127.0364)
    private val gangnamShinbundang = StationLocation(MetroLine.SHINBUNDANG, "강남", 37.4968, 127.0282)
    private val validator = TimetableValidator(listOf(gangnam, yeoksam))
    private val lastTrain = train("2001", stop("강남", "24:10"), stop("역삼", "24:12"))

    @Test
    fun acceptsSoundTimetable() {
        assertEquals(emptyList(), validator.problemsOf(timetable(MetroLine.LINE_2, lastTrain), 3))
    }

    @Test
    fun reportsEachKindOfProblem() {
        val unknown = train("1", stop("강남", "24:10"), stop("없는역", "24:12"))
        val unordered = train("2", stop("강남", "24:10"), stop("역삼", "23:12"))
        val skipped = SkippedTrain("9", setOf(DayType.WEEKDAY), clock("23:00"))

        assertProblem("좌표를 모르는 역: 없는역", timetable(MetroLine.LINE_2, lastTrain, unknown))
        assertProblem("시각 순서가 어긋난 열차: 2", timetable(MetroLine.LINE_2, lastTrain, unordered))
        assertProblem("중복된 열차: 2001 (WEEKDAY)", timetable(MetroLine.LINE_2, lastTrain, lastTrain))
        assertProblem("제외한 열차가 너무 많음: 1/2", timetable(MetroLine.LINE_2, lastTrain, skipped = listOf(skipped)))
        assertProblem("이전 버전보다 열차가 크게 줄어듦: 10 → 3", timetable(MetroLine.LINE_2, lastTrain), 10)
        assertProblem(
            "20시 이후 열차가 없는 역: 역삼 (HOLIDAY)",
            timetable(MetroLine.LINE_2, lastTrain.copy(dayTypes = setOf(DayType.WEEKDAY, DayType.SATURDAY))),
        )
    }

    @Test
    fun reportsImplausiblyFastSegment() {
        val suwon = StationLocation(MetroLine.LINE_2, "수원", 37.2656, 127.0001)
        val fast = timetable(MetroLine.LINE_2, train("1", stop("강남", "23:00"), stop("수원", "23:02")))

        assertEquals(
            listOf("너무 빠른 구간: 강남 → 수원"),
            TimetableValidator(listOf(gangnam, suwon)).problemsOf(fast, null),
        )
    }

    @Test
    fun keepsOnlyServedEveningTrains() {
        val morning = train("1", stop("청량리", "08:00"), stop("상봉", "08:10"))
        val fromGwangwoon = train("2", stop("광운대", "23:00"), stop("상봉", "23:10"))
        val evening = train("3", stop("청량리", "23:00"), stop("상봉", "23:10"))
        val skipped = listOf("08:00", "23:00").map { SkippedTrain(it, setOf(DayType.WEEKDAY), clock(it)) }

        val scoped =
            ServiceScope.apply(timetable(MetroLine.GYEONGCHUN, morning, fromGwangwoon, evening, skipped = skipped))

        assertEquals(listOf("3"), scoped.trains.map { it.trainNo })
        assertEquals(listOf("23:00"), scoped.skipped.map { it.trainNo })
    }

    @Test
    fun knowsStationsOutsideService() {
        assertFalse(ServiceScope.isServed(MetroLine.SUIN_BUNDANG, "청량리"))
        assertFalse(ServiceScope.isServed(MetroLine.GYEONGCHUN, "광운대"))
        assertFalse(ServiceScope.isServed(MetroLine.GYEONGUI_JUNGANG, "일산"))
        assertTrue(ServiceScope.isServed(MetroLine.LINE_1, "광운대"))
    }

    @Test
    fun usesMeasuredTransferTimeInBothDirectionsAndEstimatesTheRest() {
        val stations = listOf(gangnam, gangnamShinbundang, yeoksam)
        val measured = listOf(TransferWalk(MetroLine.LINE_2, MetroLine.SHINBUNDANG, "강남", 125))

        assertEquals(listOf(125, 125), TransferPlanner.plan(stations, measured).map { it.walkSec })
        assertEquals(listOf(240, 240), TransferPlanner.plan(stations, emptyList()).map { it.walkSec })
    }

    @Test
    fun doesNotConnectSameNamedStationsFarApart() {
        val farAway = gangnamShinbundang.copy(lat = 37.6)

        assertEquals(emptyList(), TransferPlanner.plan(listOf(gangnam, farAway), emptyList()))
    }

    private fun assertProblem(expected: String, timetable: LineTimetable, previousTrainCount: Int? = null) =
        assertTrue(expected in validator.problemsOf(timetable, previousTrainCount), expected)
}
