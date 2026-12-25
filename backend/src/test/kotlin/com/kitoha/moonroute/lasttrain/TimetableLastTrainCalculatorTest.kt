package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.meeting.DayType
import com.kitoha.moonroute.meeting.ParticipantStatus
import com.kitoha.moonroute.timetable.LineTimetable
import com.kitoha.moonroute.timetable.MetroLine
import com.kitoha.moonroute.timetable.ParsedTrain
import com.kitoha.moonroute.timetable.StationLocation
import com.kitoha.moonroute.timetable.TimetableStore
import com.kitoha.moonroute.timetable.stop
import com.kitoha.moonroute.timetable.timetable
import com.kitoha.moonroute.timetable.train
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class TimetableLastTrainCalculatorTest(
    @Autowired private val calculator: LastTrainCalculator,
    @Autowired private val store: TimetableStore,
    @Autowired private val jdbc: JdbcClient,
) {
    private val gangnam = StationLocation(MetroLine.LINE_2, "강남", 37.4979, 127.0276)
    private val sadang = StationLocation(MetroLine.LINE_2, "사당", 37.4766, 126.9816)
    private val meetDate = LocalDate.of(2026, 12, 23)

    @BeforeEach
    fun saveStations() = store.saveStations(listOf(gangnam, sadang), emptyList())

    @AfterEach
    fun deleteTimetables() {
        jdbc.sql("truncate station, timetable_version, bus_stop, bus_api_response cascade").update()
    }

    @Test
    fun returnsRouteInRealTimeAcrossMidnight() {
        activate(lastTrainAt("24:10:30", "24:20:10"))

        val result = calculate(DayType.WEEKDAY)

        assertEquals(ParticipantStatus.DONE, result.status)
        assertEquals(Instant.parse("2026-12-23T15:05:00Z"), result.deadlineAt)
        assertEquals(Instant.parse("2026-12-23T15:21:00Z"), result.arriveAt)
        val leg = result.route?.legs?.single()
        assertEquals(listOf("2호선", "강남", "사당"), listOf(leg?.line, leg?.from, leg?.to))
        assertEquals(Instant.parse("2026-12-23T15:10:30Z"), leg?.departAt)
        assertEquals(emptyList(), result.otherOptions)
    }

    @Test
    fun usesTimetableOfTheDayType() {
        activate(
            lastTrainAt("24:10", "24:20").copy(dayTypes = setOf(DayType.WEEKDAY)),
            lastTrainAt("23:10", "23:20").copy(dayTypes = setOf(DayType.HOLIDAY)),
        )

        assertEquals(Instant.parse("2026-12-23T15:05:00Z"), calculate(DayType.WEEKDAY).deadlineAt)
        assertEquals(Instant.parse("2026-12-23T14:05:00Z"), calculate(DayType.HOLIDAY).deadlineAt)
        assertEquals(ParticipantStatus.NO_ROUTE, calculate(DayType.SATURDAY).status)
    }

    @Test
    fun usesLatestTimetableAlreadyInEffectAndPicksUpReload() {
        activate(lastTrainAt("23:00", "23:10"))
        store.activate(
            lineOf(lastTrainAt("22:00", "22:10")).copy(baseDate = LocalDate.of(2027, 1, 1)),
            Clock.systemUTC(),
        )
        assertEquals(Instant.parse("2026-12-23T13:55:00Z"), calculate(DayType.WEEKDAY).deadlineAt)

        activate(lastTrainAt("23:30", "23:40"))
        assertEquals(Instant.parse("2026-12-23T14:25:00Z"), calculate(DayType.WEEKDAY).deadlineAt)
    }

    @Test
    fun leavesTimesEmptyWhenUnsupported() {
        val busan = GeoPoint(35.1, 129.0)

        val result = calculator.calculate(LastTrainQuery(gangnam.point(), busan, meetDate, DayType.WEEKDAY))

        assertEquals(ParticipantStatus.UNSUPPORTED, result.status)
        assertNull(result.deadlineAt)
        assertNull(result.arriveAt)
        assertNull(result.route)
    }

    private fun calculate(dayType: DayType) =
        calculator.calculate(LastTrainQuery(gangnam.point(), sadang.point(), meetDate, dayType))

    private fun activate(vararg trains: ParsedTrain) = store.activate(lineOf(*trains), Clock.systemUTC())

    private fun lineOf(vararg trains: ParsedTrain): LineTimetable = timetable(MetroLine.LINE_2, *trains)

    private fun lastTrainAt(departure: String, arrival: String) =
        train("2001", stop("강남", departure), stop("사당", null, arrival))

    private fun StationLocation.point() = GeoPoint(lat, lng)
}
