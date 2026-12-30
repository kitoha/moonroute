package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import com.kitoha.moonroute.meeting.ParticipantStatus
import com.kitoha.moonroute.meeting.TimeLimitedLastTrain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.SimpleDriverDataSource
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Timeout(20)
class PlannerLoadingTest {
    private val query =
        LastTrainQuery(GeoPoint(37.5, 127.0), GeoPoint(37.6, 127.0), LocalDate.of(2026, 12, 23), DayType.WEEKDAY)
    private val jdbc = JdbcClient.create(SimpleDriverDataSource())
    private val loadCount = AtomicInteger()
    private val stopActions = mutableListOf<() -> Unit>()

    @Volatile
    private var versions = listOf(1L)

    @Volatile
    private var load: () -> RailNetwork = { emptyNetwork }

    @AfterEach
    fun stop() = stopActions.forEach { it() }

    @Test
    fun loadsLongerThanCalculationTimeLimit() {
        load = {
            Thread.sleep(400)
            emptyNetwork
        }
        val lastTrain = lastTrain(timeLimit = Duration.ofMillis(100))

        assertEquals(List(3) { ParticipantStatus.UNSUPPORTED }, List(3) { lastTrain.calculate(query).status })
        assertEquals(1, loadCount.get())
    }

    @Test
    fun finishesLoadingForNextRequestAfterEveryWaiterGaveUp() {
        val finishLoading = CountDownLatch(1)
        load = {
            finishLoading.await()
            emptyNetwork
        }
        val lastTrain = lastTrain(preparationLimit = Duration.ofMillis(100))

        assertEquals(List(2) { ParticipantStatus.FAILED }, List(2) { lastTrain.calculate(query).status })
        finishLoading.countDown()

        val statuses = generateSequence { lastTrain.calculate(query).status }
        assertTrue(statuses.take(50).any { it == ParticipantStatus.UNSUPPORTED })
        assertEquals(1, loadCount.get())
    }

    @Test
    fun loadsOnceForSimultaneousRequests() {
        load = {
            Thread.sleep(200)
            emptyNetwork
        }
        val lastTrain = lastTrain()

        val statuses = Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            executor.invokeAll(List(30) { Callable { lastTrain.calculate(query).status } }).map { it.get() }
        }

        assertEquals(List(30) { ParticipantStatus.UNSUPPORTED }, statuses)
        assertEquals(1, loadCount.get())
    }

    @Test
    fun calculatesWithTimetableLoadedInAdvance() {
        val lastTrain = lastTrain()

        lastTrain.loadTimetable(query.meetDate, query.dayType)
        assertEquals(1, loadCount.get())

        assertEquals(ParticipantStatus.UNSUPPORTED, lastTrain.calculate(query).status)
        assertEquals(1, loadCount.get())
    }

    @Test
    fun calculatesAfterLoadingInAdvanceFailed() {
        val lastTrain = lastTrain()
        load = { error("connection lost") }
        lastTrain.loadTimetable(query.meetDate, query.dayType)

        load = { emptyNetwork }

        assertEquals(ParticipantStatus.UNSUPPORTED, lastTrain.calculate(query).status)
    }

    @Test
    fun triesAgainAfterFailedLoading() {
        val lastTrain = lastTrain()
        load = { error("connection lost") }
        assertEquals(ParticipantStatus.FAILED, lastTrain.calculate(query).status)

        load = { emptyNetwork }

        assertEquals(ParticipantStatus.UNSUPPORTED, lastTrain.calculate(query).status)
        assertEquals(2, loadCount.get())
    }

    @Test
    fun abandonsStuckLoadingAndTriesAgain() {
        val interrupted = CountDownLatch(1)
        load = {
            try {
                CountDownLatch(1).await()
            } finally {
                interrupted.countDown()
            }
            emptyNetwork
        }
        val lastTrain = lastTrain(loadingLimit = Duration.ofMillis(200))
        assertEquals(ParticipantStatus.FAILED, lastTrain.calculate(query).status)
        interrupted.await()

        load = { emptyNetwork }

        assertEquals(ParticipantStatus.UNSUPPORTED, lastTrain.calculate(query).status)
    }

    @Test
    fun loadsAgainOnlyWhenTimetableVersionsChange() {
        val lastTrain = lastTrain()
        lastTrain.calculate(query)
        lastTrain.calculate(query)
        assertEquals(1, loadCount.get())

        versions = listOf(1L, 2L)
        lastTrain.calculate(query)

        assertEquals(2, loadCount.get())
    }

    @Test
    fun stopsWithoutWaitingForLoading() {
        val loadingStarted = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        load = {
            loadingStarted.countDown()
            try {
                CountDownLatch(1).await()
            } finally {
                interrupted.countDown()
            }
            emptyNetwork
        }
        val lastTrain = lastTrain(preparationLimit = Duration.ofMillis(50))
        lastTrain.calculate(query)
        loadingStarted.await()

        stop()

        interrupted.await()
    }

    private fun lastTrain(
        timeLimit: Duration = Duration.ofSeconds(5),
        preparationLimit: Duration = Duration.ofSeconds(5),
        loadingLimit: Duration = Duration.ofSeconds(10),
    ): TimeLimitedLastTrain {
        val networks = object : RailNetworkRepository(jdbc) {
            override fun versionIdsOn(date: LocalDate) = versions

            override fun load(versionIds: List<Long>, dayType: DayType): RailNetwork {
                loadCount.incrementAndGet()
                return this@PlannerLoadingTest.load()
            }
        }
        val buses = object : BusRouteRepository(jdbc) {
            override fun load(versionIds: List<Long>, dayType: DayType) = emptyList<BusRoute>()
        }
        val planners = LastTrainPlannerProvider(networks, buses, loadingLimit)
        val lastTrain = TimeLimitedLastTrain(
            TimetableLastTrainCalculator(planners),
            timeLimit,
            preparationLimit,
            maxConcurrent = 3,
            waitingLimit = Duration.ofSeconds(5),
        )
        stopActions += planners::stop
        stopActions += lastTrain::stop
        return lastTrain
    }

    private companion object {
        val emptyNetwork = RailNetwork(emptyList(), emptyList(), emptyList())
    }
}
