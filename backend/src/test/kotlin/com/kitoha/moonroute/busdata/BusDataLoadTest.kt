package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.lasttrain.RailNetworkRepository
import com.kitoha.moonroute.meeting.AdjustableClock
import com.kitoha.moonroute.meeting.DayType
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class, BusDataTestConfiguration::class)
@SpringBootTest(
    properties = ["moonroute.admin-token=$TEST_ADMIN_TOKEN", "moonroute.bus-data.retry-delay=0ms"],
)
@AutoConfigureMockMvc
class BusDataLoadTest(
    @Autowired private val collector: BusDataCollector,
    @Autowired private val loader: BusDataLoader,
    @Autowired private val store: BusRawStore,
    @Autowired private val api: ScriptedBusApi,
    @Autowired private val clock: AdjustableClock,
    @Autowired private val rail: RailNetworkRepository,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val mockMvc: MockMvc,
) {
    @BeforeEach
    fun reset() {
        listOf("bus_api_response", "bus_api_usage", "bus_data_lock", "timetable_version", "bus_stop")
            .forEach { jdbc.sql("delete from $it").update() }
        clock.now = Instant.parse("2026-12-23T03:00:00Z")
        api.reset()
    }

    @Test
    fun loadsStoredResponsesWithoutCallingApi() {
        collect()
        api.calls.clear()

        val report = loader.load()

        assertEquals(
            LoadReport(
                true,
                emptyList(),
                listOf(LoadedDay(DayType.WEEKDAY, 4, 0, 0, emptyList())),
                nightRouteCount = 1,
            ),
            report,
        )
        assertEquals(emptyList(), api.calls)
        assertEquals(5, store.callsOn(LocalDate.of(2026, 12, 23)))
        assertEquals(
            listOf("146 TRUNK 6", "2016 BRANCH 10", "9401 WIDE_AREA -", "N13 NIGHT 25", "광진03 VILLAGE 8"),
            texts(
                "select name || ' ' || type || ' ' || coalesce(headway_min::text, '-') from bus_route order by name collate \"C\"",
            ),
        )
        assertEquals(
            listOf(
                "1 07418 80820",
                "2 07303 80820",
                "3 07304 80880",
                "67 03287 86700",
                "69 03289 86820",
                "138 07550 92580",
            ),
            texts(
                """
                select seq || ' ' || ars_id || ' ' || last_departure_sec
                from bus_route_stop
                join bus_route on bus_route.id = route_id
                join bus_stop on bus_stop.id = stop_id
                where bus_route.name = '2016' and day_type = 'WEEKDAY'
                order by seq
                """.trimIndent(),
            ),
        )
        assertEquals(
            listOf("SEOUL_BUS 2026-12-23 ACTIVE"),
            texts("select line || ' ' || effective_from || ' ' || status from timetable_version"),
        )
    }

    @Test
    fun storesNightRouteWithoutStopTimes() {
        collect()
        loader.load()

        assertEquals(
            0,
            count("select count(*) from bus_route_stop join bus_route on bus_route.id = route_id where type = 'NIGHT'"),
        )
    }

    @Test
    fun rejectsWhenNothingOrOnlyPartIsCollected() {
        assertEquals(listOf("받은 원본이 없음"), loader.load().problems)
        collect(limit = 3)

        val report = loader.load()

        assertFalse(report.loaded)
        assertEquals(listOf("덜 받은 노선: WEEKDAY 1개"), report.problems)
        assertEquals(0, count("select count(*) from timetable_version"))
    }

    @Test
    fun loadsOnlyReceivedRoutesWhenMissingIsAllowed() {
        collect(limit = 3)

        val report = loader.load(allowMissing = true)

        assertTrue(report.loaded)
        assertEquals(listOf(3, 1), report.days.single().let { listOf(it.routeCount, it.missingRouteCount) })
        assertEquals(
            listOf("146", "2016", "9401", "N13"),
            texts("select name from bus_route order by name collate \"C\""),
        )
    }

    @Test
    fun rejectsWhenNoRouteIsReceivedEvenIfMissingIsAllowed() {
        api.answer = { if (it == ROUTE_LIST_CALL) recordedAnswer(it) else BusApiReply.Failed("오류") }
        collect()

        assertEquals(listOf("덜 받은 노선: WEEKDAY 4개"), loader.load(allowMissing = true).problems)
    }

    @Test
    fun keepsPreviousVersionWhileFreshCollectionIsIncomplete() {
        collect()
        loader.load()
        clock.now += Duration.ofHours(1)
        collector.collect(limit = 2, fresh = true)

        assertEquals(listOf("덜 받은 노선: WEEKDAY 2개"), loader.load().problems)
        assertEquals(1, count("select count(*) from timetable_version where status = 'ACTIVE'"))
        assertEquals(5, count("select count(*) from bus_route"))
    }

    @Test
    fun replacesVersionOfSameDateAndKeepsOlderDates() {
        collect()
        loader.load()
        assertTrue(loader.load().loaded)
        assertEquals(1, count("select count(*) from timetable_version where status = 'ACTIVE'"))
        assertEquals(1, count("select count(*) from timetable_version where status = 'RETIRED'"))

        clock.now = Instant.parse("2026-12-26T03:00:00Z")
        collect()
        val report = loader.load()

        assertEquals(listOf(DayType.WEEKDAY, DayType.SATURDAY), report.days.map { it.dayType })
        assertEquals(
            listOf("2026-12-23", "2026-12-26"),
            texts("select effective_from::text from timetable_version where status = 'ACTIVE' order by effective_from"),
        )
        assertEquals(
            listOf("SATURDAY 4", "WEEKDAY 4"),
            texts(
                """
                select day_type || ' ' || count(distinct route_id) from bus_route_stop
                join bus_route on bus_route.id = route_id
                where version_id = (select max(id) from timetable_version)
                group by day_type order by day_type
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun keepsOnlyTheLatestReplacedVersion() {
        collect()
        repeat(4) { loader.load() }

        assertEquals(1, count("select count(*) from timetable_version where status = 'ACTIVE'"))
        assertEquals(1, count("select count(*) from timetable_version where status = 'RETIRED'"))
        assertEquals(10, count("select count(*) from bus_route"))
    }

    @Test
    fun rejectsWhenTooManyRoutesAreExcluded() {
        api.answer = { if (it == "100100025") noStops() else recordedAnswer(it) }
        collect()

        val report = loader.load()

        assertFalse(report.loaded)
        assertEquals(listOf("제외한 노선이 너무 많음: WEEKDAY 1/4"), report.problems)
        assertEquals(
            listOf(ExcludedRoute("100100025", "146", "정류장 정보가 없음")),
            report.days.single().excludedRoutes,
        )
        assertEquals(0, count("select count(*) from timetable_version"))
    }

    @Test
    fun rejectsWhenRoutesShrinkSincePreviousVersion() {
        collect()
        loader.load()
        clock.now += Duration.ofDays(1)
        api.answer = {
            if (it == ROUTE_LIST_CALL) {
                BusApiReply.Received(busFixture("route-list").replace("\"routeType\": \"4\"", "\"routeType\": \"8\""))
            } else {
                recordedAnswer(it)
            }
        }
        collector.collect(limit = 100, fresh = true)

        assertEquals(listOf("이전 버전보다 노선이 크게 줄어듦: WEEKDAY 4 → 3"), loader.load().problems)
    }

    @Test
    fun rejectsLoadWhileLocked() {
        store.tryLock(UUID.randomUUID(), clock.now, clock.now + Duration.ofMinutes(6))

        assertFailsWith<ApiException> { loader.load() }
    }

    @Test
    fun doesNotAffectRailCalculation() {
        collect()
        loader.load()

        val versions = rail.versionIdsOn(LocalDate.of(2026, 12, 23))
        val network = rail.load(versions, DayType.WEEKDAY)

        assertTrue(network.stations.isEmpty())
    }

    @Test
    fun servesLoadToAdminOnly() {
        mockMvc.post("/internal/bus-data/load").andExpect { status { isUnauthorized() } }
        mockMvc.post("/internal/bus-data/load") { header("X-Admin-Token", TEST_ADMIN_TOKEN) }.andExpect {
            status { isConflict() }
            jsonPath("$.loaded") { value(false) }
            jsonPath("$.problems[0]") { value("받은 원본이 없음") }
        }
        collect(limit = 3)
        mockMvc.post("/internal/bus-data/load?allowMissing=true") {
            header("X-Admin-Token", TEST_ADMIN_TOKEN)
        }.andExpect {
            status { isOk() }
            jsonPath("$.days[0].missingRouteCount") { value(1) }
        }
        collect()
        mockMvc.post("/internal/bus-data/load") { header("X-Admin-Token", TEST_ADMIN_TOKEN) }.andExpect {
            status { isOk() }
            jsonPath("$.loaded") { value(true) }
        }
    }

    private fun collect(limit: Int = 100) = collector.collect(limit, fresh = false)

    private fun noStops() = BusApiReply.Received("""{"msgHeader":{"headerCd":"4"},"msgBody":{"itemList":null}}""")

    private fun texts(sql: String): List<String?> = jdbc.sql(sql).query(String::class.java).list()

    private fun count(sql: String): Int = jdbc.sql(sql).query(Int::class.java).single()
}
