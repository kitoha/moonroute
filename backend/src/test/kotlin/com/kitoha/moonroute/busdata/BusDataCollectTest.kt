package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import com.kitoha.moonroute.meeting.AdjustableClock
import com.kitoha.moonroute.meeting.DayType
import com.zaxxer.hikari.HikariDataSource
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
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
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val WEDNESDAY = LocalDate.of(2026, 12, 23)

@Import(TestcontainersConfiguration::class, BusDataTestConfiguration::class)
@SpringBootTest(
    properties = ["moonroute.admin-token=$TEST_ADMIN_TOKEN", "moonroute.bus-data.retry-delay=0ms"],
)
@AutoConfigureMockMvc
class BusDataCollectTest(
    @Autowired private val collector: BusDataCollector,
    @Autowired private val store: BusRawStore,
    @Autowired private val api: ScriptedBusApi,
    @Autowired private val clock: AdjustableClock,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val dataSource: DataSource,
) {
    @BeforeEach
    fun reset() {
        listOf("bus_api_response", "bus_api_usage", "bus_data_lock").forEach { jdbc.sql("delete from $it").update() }
        clock.now = Instant.parse("2026-12-23T03:00:00Z")
        api.reset()
    }

    @Test
    fun collectsOnlySeoulDaytimeRoutes() {
        val report = collect()

        assertEquals(listOf(ROUTE_LIST_CALL) + TEST_ROUTE_IDS, api.calls)
        assertEquals(CollectStop.COMPLETED, report.stoppedBy)
        assertEquals(DayType.WEEKDAY, report.dayType)
        assertEquals(listOf(4, 0, 5), listOf(report.receivedCount, report.remainingCount, report.callsToday))
        assertTrue("중랑공영차고지.신내역" in store.routeStops("100100522", DayType.WEEKDAY)!!.body)
    }

    @Test
    fun collectsVillageRoutesLast() {
        api.answer = { call ->
            if (call == ROUTE_LIST_CALL) {
                BusApiReply.Received(busFixture("route-list").replace("\"104900002\"", "\"100000001\""))
            } else {
                BusApiReply.Received(busFixture("route-stops-100100522"))
            }
        }

        collect()

        assertEquals("100000001", api.calls.last())
    }

    @Test
    fun resumesWithRemainingRoutes() {
        val first = collect(limit = 3)
        assertEquals(CollectStop.REQUESTED_LIMIT, first.stoppedBy)
        assertEquals(1, first.remainingCount)
        api.calls.clear()
        clock.now = Instant.parse("2026-12-24T03:00:00Z")

        val second = collect()

        assertEquals(listOf("104900002"), api.calls)
        assertEquals(0, second.remainingCount)
        assertEquals(1, second.callsToday)
        assertEquals(first.collectionStartedAt, second.collectionStartedAt)
        api.calls.clear()
        assertEquals(CollectStop.COMPLETED, collect().stoppedBy)
        assertEquals(emptyList(), api.calls)
    }

    @Test
    fun startsOverWhenFresh() {
        collect()
        api.calls.clear()
        clock.now += Duration.ofMinutes(10)

        val report = collect(limit = 1, fresh = true)

        assertEquals(listOf(ROUTE_LIST_CALL, "100100025"), api.calls)
        assertEquals(3, report.remainingCount)
    }

    @Test
    fun keepsPreviousCollectionWhenFreshRouteListFails() {
        val previous = collect().collectionStartedAt
        api.answer = { BusApiReply.Failed("점검 중") }

        val report = collect(fresh = true)

        assertEquals(CollectStop.ROUTE_LIST_FAILED, report.stoppedBy)
        assertEquals(previous, store.routeList(DayType.WEEKDAY)?.fetchedAt)
    }

    @Test
    fun doesNotMixDayTypes() {
        collect(limit = 2)
        api.calls.clear()
        clock.now = Instant.parse("2026-12-26T03:00:00Z")

        val saturday = collect()

        assertEquals(DayType.SATURDAY, saturday.dayType)
        assertEquals(listOf(ROUTE_LIST_CALL) + TEST_ROUTE_IDS, api.calls)
        assertNull(store.routeStops("104900002", DayType.WEEKDAY))
    }

    @Test
    fun stopsWithoutSavingWhenDayTypeChangesDuringCall() {
        clock.now = Instant.parse("2026-12-24T14:59:00Z")
        api.answer = { call ->
            if (call == "100100389") clock.now = Instant.parse("2026-12-24T15:00:01Z")
            recordedAnswer(call)
        }

        val report = collect()

        assertEquals(CollectStop.DAY_TYPE_CHANGED, report.stoppedBy)
        assertEquals(1, report.receivedCount)
        assertNull(store.routeStops("100100389", DayType.WEEKDAY))
        assertNull(store.routeStops("100100389", DayType.HOLIDAY))
    }

    @Test
    fun retriesEachRouteAtMostTwiceAndContinues() {
        api.answer = { if (it == "100100025") BusApiReply.Failed("오류") else recordedAnswer(it) }

        val report = collect()

        assertEquals(3, api.calls.count { it == "100100025" })
        assertEquals(CollectStop.SOME_ROUTES_FAILED, report.stoppedBy)
        assertEquals(listOf(FailedRoute("100100025", "오류")), report.failedRoutes)
        assertEquals(1, report.remainingCount)
        assertEquals(7, report.callsToday)
    }

    @Test
    fun stopsWhenManyRoutesFailInARow() {
        val routes = (1..8).joinToString { """{"busRouteId":"$it","busRouteNm":"$it","routeType":"3"}""" }
        api.answer = {
            if (it == ROUTE_LIST_CALL) {
                BusApiReply.Received("""{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[$routes]}}""")
            } else {
                BusApiReply.Failed("오류")
            }
        }

        assertEquals(CollectStop.TOO_MANY_FAILURES, collect().stoppedBy)
        assertEquals(1 + 5 * 3, api.calls.size)
    }

    @ParameterizedTest
    @CsvSource("QUOTA_EXCEEDED", "KEY_REJECTED")
    fun stopsImmediatelyOnQuotaOrKeyError(expected: CollectStop) {
        api.answer = {
            when {
                it != "100100389" -> recordedAnswer(it)
                expected == CollectStop.QUOTA_EXCEEDED -> BusApiReply.QuotaExceeded
                else -> BusApiReply.KeyRejected
            }
        }

        val report = collect()

        assertEquals(expected, report.stoppedBy)
        assertEquals(listOf(ROUTE_LIST_CALL, "100100025", "100100389"), api.calls)
        assertEquals(3, report.remainingCount)
        assertEquals(3, report.callsToday)
    }

    @Test
    fun stopsAtDailyCapIncludingRetries() {
        setCallsOn(WEDNESDAY, 897)
        api.answer = { if (it == "100100025") BusApiReply.Failed("오류") else recordedAnswer(it) }

        val report = collect()

        assertEquals(CollectStop.DAILY_CAP, report.stoppedBy)
        assertEquals(listOf(ROUTE_LIST_CALL, "100100025", "100100025"), api.calls)
        assertEquals(900, report.callsToday)
        assertEquals(CollectStop.DAILY_CAP, collect(fresh = true).stoppedBy)
        assertEquals(3, api.calls.size)
    }

    @Test
    fun countsCallBeforeMakingItWithoutHoldingConnection() {
        val pool = dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean
        val countsSeenDuringCalls = mutableListOf<Int>()
        api.answer = {
            assertEquals(0, pool.activeConnections)
            countsSeenDuringCalls += store.callsOn(WEDNESDAY)
            recordedAnswer(it)
        }

        collect()

        assertEquals(listOf(1, 2, 3, 4, 5), countsSeenDuringCalls)
    }

    @Test
    fun keepsCountAndReleasesLockWhenCallCrashes() {
        api.answer = { error("서버 종료") }

        assertFailsWith<IllegalStateException> { collect() }

        assertEquals(1, store.callsOn(WEDNESDAY))
        api.reset()
        assertEquals(CollectStop.COMPLETED, collect().stoppedBy)
    }

    @Test
    fun stopsWhenTimeBudgetIsUsedUp() {
        api.answer = {
            clock.now += Duration.ofMinutes(2)
            recordedAnswer(it)
        }

        val report = collect()

        assertEquals(CollectStop.TIME_BUDGET, report.stoppedBy)
        assertEquals(1, report.receivedCount)
    }

    @Test
    fun rejectsSecondCollectionWhileRunning() {
        val calling = CountDownLatch(1)
        val finish = CountDownLatch(1)
        api.answer = {
            calling.countDown()
            finish.await(10, TimeUnit.SECONDS)
            recordedAnswer(it)
        }
        val running = CompletableFuture.supplyAsync { collect() }
        assertTrue(calling.await(10, TimeUnit.SECONDS))

        val rejected = assertFailsWith<ApiException> { collect() }
        finish.countDown()

        assertEquals(ErrorCode.BUS_DATA_BUSY, rejected.code)
        assertEquals(CollectStop.COMPLETED, running.get(10, TimeUnit.SECONDS).stoppedBy)
        assertEquals(5, api.calls.size)
    }

    @Test
    fun takesOverLockLeftByDeadServer() {
        store.tryLock(UUID.randomUUID(), clock.now, clock.now + Duration.ofMinutes(6))
        assertFailsWith<ApiException> { collect() }

        clock.now += Duration.ofMinutes(6)

        assertEquals(CollectStop.COMPLETED, collect().stoppedBy)
    }

    @Test
    fun servesCollectionToAdminOnly() {
        listOf(null, "", "wrong", "$TEST_ADMIN_TOKEN ").forEach { token ->
            mockMvc
                .post("/internal/bus-data/collect") { token?.let { header("X-Admin-Token", it) } }
                .andExpect {
                    status { isUnauthorized() }
                    jsonPath("$.code") { value("UNAUTHORIZED") }
                }
        }
        assertEquals(emptyList(), api.calls)

        mockMvc
            .post("/internal/bus-data/collect?limit=1") { header("X-Admin-Token", TEST_ADMIN_TOKEN) }
            .andExpect {
                status { isOk() }
                jsonPath("$.dayType") { value("WEEKDAY") }
                jsonPath("$.stoppedBy") { value("REQUESTED_LIMIT") }
                jsonPath("$.remainingCount") { value(3) }
                jsonPath("$.callsToday") { value(2) }
            }
    }

    @ParameterizedTest
    @CsvSource("limit=0", "limit=901", "limit=abc", "fresh=maybe")
    fun rejectsInvalidParameters(query: String) {
        mockMvc
            .post("/internal/bus-data/collect?$query") { header("X-Admin-Token", TEST_ADMIN_TOKEN) }
            .andExpect { status { isBadRequest() } }
        assertEquals(emptyList(), api.calls)
    }

    private fun collect(limit: Int = 100, fresh: Boolean = false) = collector.collect(limit, fresh)

    private fun setCallsOn(date: LocalDate, count: Int) {
        jdbc
            .sql("insert into bus_api_usage (call_date, call_count) values (:date, :count)")
            .param("date", date)
            .param("count", count)
            .update()
    }
}
