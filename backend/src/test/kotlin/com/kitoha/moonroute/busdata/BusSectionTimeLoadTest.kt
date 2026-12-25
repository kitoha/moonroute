package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.lasttrain.BusRouteRepository
import com.kitoha.moonroute.lasttrain.GeoPoint
import com.kitoha.moonroute.lasttrain.LastTrainCalculator
import com.kitoha.moonroute.lasttrain.LastTrainQuery
import com.kitoha.moonroute.lasttrain.LegType
import com.kitoha.moonroute.lasttrain.RailNetworkRepository
import com.kitoha.moonroute.meeting.DayType
import com.kitoha.moonroute.meeting.ParticipantStatus
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import java.nio.charset.Charset
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class BusSectionTimeLoadTest(
    @Autowired private val loader: BusSectionTimeLoader,
    @Autowired private val raw: BusRawStore,
    @Autowired private val timetables: BusTimetableStore,
    @Autowired private val versions: RailNetworkRepository,
    @Autowired private val busRoutes: BusRouteRepository,
    @Autowired private val calculator: LastTrainCalculator,
    @Autowired private val jdbc: JdbcClient,
    @param:TempDir private val directory: Path,
) {
    private val routeId = "100100389"
    private val origin = BusStopLocation(1, "01001", "모임 정류장", 37.50, 127.00)
    private val target = BusStopLocation(3, "01003", "집 정류장", 37.55, 127.00)
    private val now = Instant.parse("2026-12-24T03:00:00Z")
    private val meetDate = LocalDate.of(2026, 12, 24)

    @AfterEach
    fun deleteTimetables() {
        jdbc.sql("truncate station, timetable_version, bus_stop, bus_api_response cascade").update()
    }

    @Test
    fun storesMedianOfObservedDaysForSeoulRoutesOnly() {
        saveRouteList()

        val report = loader.load(
            file(
                row("20261211", routeId, 1, 1, 2, 23 to 100),
                row("20261212", routeId, 1, 1, 2, 23 to 3_600, 0 to 80),
                row("20261213", routeId, 1, 1, 2, 23 to 120, 19 to 500),
                row("20261213", "999999999", 1, 1, 2, 23 to 100),
                row("20261213", routeId, 2, 2, 3),
            ),
        )

        assertEquals(SectionLoadReport(LocalDate.of(2026, 12, 13), 1, 1), report)
        assertEquals(
            listOf("100100389 1 23 120", "100100389 1 24 80"),
            texts(
                "select source_route_id || ' ' || seq || ' ' || hour || ' ' || travel_sec from bus_section_time order by hour",
            ),
        )
    }

    @Test
    fun keepsOnlyTheLatestReplacedVersion() {
        saveRouteList()

        repeat(4) { loader.load(file(row("20261213", routeId, 1, 1, 2, 23 to 100))) }

        assertEquals(listOf("ACTIVE", "RETIRED"), texts("select status from timetable_version order by status"))
        assertEquals(2, texts("select hour::text from bus_section_time").size)
    }

    @Test
    fun usesStopsOfTheLatestDayWhenRouteChanged() {
        saveRouteList()

        loader.load(
            file(row("20261213", routeId, 1, 1, 9, 23 to 200), row("20261211", routeId, 1, 1, 2, 23 to 100)),
        )

        assertEquals(listOf("9 200"), texts("select to_stop_id || ' ' || travel_sec from bus_section_time"))
    }

    @Test
    fun rejectsFileThatCannotBeTrusted() {
        assertFailsWith<IllegalStateException> { loader.load(file(row("20261213", routeId, 1, 1, 2, 23 to 100))) }
        saveRouteList()

        assertFailsWith<IllegalArgumentException> { loader.load(file()) }
        assertFailsWith<IllegalArgumentException> { loader.load(csv("노선_ID", "1")) }
        assertEquals(emptyList(), texts("select line from timetable_version"))
    }

    @Test
    fun loadsFromCommand() {
        saveRouteList()

        BusSectionTimeLoadCommand(loader, file(row("20261213", routeId, 1, 1, 2, 23 to 100)))
            .run(DefaultApplicationArguments())

        assertEquals(
            listOf("SEOUL_BUS_SECTION 2026-12-13"),
            texts("select line || ' ' || base_date from timetable_version"),
        )
    }

    @Test
    fun calculatesBusTripFromLoadedData() {
        loadBusTrip()

        val result = calculate(DayType.WEEKDAY)

        assertEquals(ParticipantStatus.DONE, result.status)
        assertEquals(true, result.hasEstimate)
        assertEquals(Instant.parse("2026-12-24T14:40:00Z"), result.deadlineAt)
        assertEquals(Instant.parse("2026-12-24T15:20:00Z"), result.arriveAt)
        val leg = result.route?.legs?.single()
        assertEquals(LegType.BUS, leg?.type)
        assertEquals(listOf("2016", "모임 정류장", "집 정류장"), listOf(leg?.line, leg?.from, leg?.to))
        assertEquals(Instant.parse("2026-12-24T15:00:00Z"), leg?.departAt)
        assertEquals(emptyList(), result.otherOptions)
        assertNull(result.route?.remainingMeters)
    }

    @Test
    fun ignoresBusOnDayTypeWithoutCollectedData() {
        loadBusTrip()

        val result = calculate(DayType.HOLIDAY)

        assertEquals(ParticipantStatus.UNSUPPORTED, result.status)
        assertEquals(false, result.hasEstimate)
        assertEquals(emptyList(), busRoutes.load(versions.versionIdsOn(meetDate), DayType.HOLIDAY))
    }

    private fun loadBusTrip() {
        saveRouteList()
        val route = ListedBusRoute(routeId, "2016", BusRouteType.BRANCH, 10, "")
        val stops = listOf(BusRouteStop(1, origin, 86_400), BusRouteStop(3, target, 87_600))
        timetables.activate(
            BusTimetable(LocalDate.of(2026, 12, 24), listOf(route), mapOf(DayType.WEEKDAY to mapOf(routeId to stops))),
            now,
        )
        loader.load(
            file(row("20261213", routeId, 1, 1, 2, 23 to 500, 0 to 600), row("20261213", routeId, 2, 2, 3, 22 to 600)),
        )
    }

    private fun calculate(dayType: DayType) = calculator.calculate(
        LastTrainQuery(GeoPoint(origin.lat, origin.lng), GeoPoint(target.lat, target.lng), meetDate, dayType),
    )

    private fun saveRouteList() = raw.saveRouteList(DayType.WEEKDAY, busFixture("route-list"), now)

    private fun file(vararg rows: String): Path = csv(
        (
            listOf("기준_날짜", "노선_ID", "출발_정류장_ID", "도착_정류장_ID", "운행시간") +
                (0..23).map { "운행시간_%02d시".format(it) } + listOf("출발_정류장_순서", "도착_정류장_순서")
            ).joinToString(",") { "\"$it\"" },
        *rows,
    )

    private fun csv(vararg lines: String): Path = directory
        .resolve("sections.csv")
        .apply { writeText(lines.joinToString("\n"), Charset.forName("MS949")) }

    private fun row(date: String, route: String, seq: Int, from: Int, to: Int, vararg secs: Pair<Int, Int>): String {
        val secByHour = secs.toMap()
        val hours = (0..23).map { "${secByHour[it] ?: 0}.00" }
        return (listOf(date, route, "$from", "$to", "0.00") + hours + listOf("$seq", "${seq + 1}"))
            .joinToString(",") { "\"$it\"" }
    }

    private fun texts(sql: String): List<String> = jdbc.sql(sql).query(String::class.java).list().filterNotNull()
}
