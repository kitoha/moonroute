package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.TestcontainersConfiguration
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

@Import(TestcontainersConfiguration::class)
@SpringBootTest
@Transactional
class TimetableStoreTest(@Autowired private val store: TimetableStore, @Autowired private val jdbc: JdbcClient) {
    private val stations =
        listOf(
            StationLocation(MetroLine.LINE_2, "강남", 37.4979, 127.0276),
            StationLocation(MetroLine.LINE_2, "역삼", 37.5006, 127.0364),
            StationLocation(MetroLine.SHINBUNDANG, "강남", 37.4968, 127.0282),
        )
    private val lastTrain = train("2001", stop("강남", "24:10"), stop("역삼", null, "24:12"))

    @Test
    fun savesTrainOncePerDayType() {
        saveStations()

        store.activate(timetable(MetroLine.LINE_2, lastTrain), Clock.systemUTC())

        assertEquals(3, store.activeTrainCount(MetroLine.LINE_2))
        assertEquals(6, count("select count(*) from train_stop"))
        assertEquals(
            3,
            count("select count(*) from train join station on station.id = terminal_station_id where name = '역삼'"),
        )
    }

    @Test
    fun reloadingSameDateReplacesActiveVersion() {
        saveStations()
        store.activate(timetable(MetroLine.LINE_2, lastTrain), Clock.systemUTC())

        store.activate(timetable(MetroLine.LINE_2, lastTrain), Clock.systemUTC())

        assertEquals(1, count("select count(*) from timetable_version where status = 'ACTIVE'"))
        assertEquals(1, count("select count(*) from timetable_version where status = 'RETIRED'"))
    }

    @Test
    fun keepsVersionsWithDifferentEffectiveDates() {
        saveStations()
        store.activate(timetable(MetroLine.LINE_2, lastTrain), Clock.systemUTC())
        val later = timetable(MetroLine.LINE_2, lastTrain).copy(baseDate = LocalDate.of(2027, 1, 1))

        store.activate(later, Clock.systemUTC())

        assertEquals(2, count("select count(*) from timetable_version where status = 'ACTIVE'"))
    }

    @Test
    fun keepsOnlyTheLatestReplacedTimetable() {
        saveStations()

        repeat(4) { load("2026-12-01", on = "2026-12-20") }

        assertEquals(listOf("2026-12-01 ACTIVE", "2026-12-01 RETIRED"), versions())
        assertEquals(6, count("select count(*) from train"))
        assertEquals(12, count("select count(*) from train_stop"))
    }

    @Test
    fun keepsTimetablesOfMeetingsThatAreStillOpen() {
        saveStations()
        listOf("2026-10-01", "2026-11-01", "2026-12-01", "2026-12-18", "2026-12-19", "2027-01-01")
            .forEach { load(it, on = "2026-12-20") }

        assertEquals(
            listOf(
                "2026-11-01 ACTIVE",
                "2026-12-01 ACTIVE",
                "2026-12-18 ACTIVE",
                "2026-12-19 ACTIVE",
                "2027-01-01 ACTIVE",
            ),
            versions(),
        )
    }

    @Test
    fun keepsTimetablesOfOtherLines() {
        saveStations()
        store.activate(timetable(MetroLine.SHINBUNDANG, train("1", stop("강남", "24:10"))), Clock.systemUTC())

        repeat(3) { load("2026-12-01", on = "2026-12-20") }

        assertEquals(1, count("select count(*) from timetable_version where line = '신분당선'"))
    }

    @Test
    fun savingStationsTwiceUpdatesThemInPlace() {
        saveStations()
        saveStations()

        assertEquals(3, count("select count(*) from station"))
        assertEquals(2, count("select count(*) from transfer"))
        assertNull(store.activeTrainCount(MetroLine.LINE_2))
    }

    private fun load(effectiveFrom: String, on: String) = store.activate(
        timetable(MetroLine.LINE_2, lastTrain).copy(baseDate = LocalDate.parse(effectiveFrom)),
        Clock.fixed(Instant.parse("${on}T03:00:00Z"), ZoneOffset.UTC),
    )

    private fun versions(): List<String> = jdbc
        .sql(
            "select effective_from || ' ' || status from timetable_version where line = '2호선' order by effective_from, status",
        ).query(String::class.java)
        .list()
        .filterNotNull()

    private fun saveStations() = store.saveStations(stations, TransferPlanner.plan(stations, emptyList()))

    private fun count(sql: String): Int = jdbc.sql(sql).query(Int::class.java).single()
}
