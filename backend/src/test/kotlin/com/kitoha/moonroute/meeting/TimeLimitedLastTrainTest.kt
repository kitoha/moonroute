package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import com.kitoha.moonroute.lasttrain.GeoPoint
import com.kitoha.moonroute.lasttrain.LastTrainCalculator
import com.kitoha.moonroute.lasttrain.LastTrainQuery
import com.kitoha.moonroute.lasttrain.LastTrainResult
import com.kitoha.moonroute.lasttrain.RouteSummary
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@ExtendWith(OutputCaptureExtension::class)
class TimeLimitedLastTrainTest {
    private val query =
        LastTrainQuery(
            GeoPoint(37.4979, 127.0276),
            GeoPoint(37.6812, 126.7712),
            LocalDate.of(2026, 12, 23),
            DayType.WEEKDAY,
        )
    private val failed = LastTrainResult(ParticipantStatus.FAILED, null, null, null, emptyList(), false)
    private val done =
        LastTrainResult(
            ParticipantStatus.DONE,
            Instant.parse("2026-12-23T14:12:00Z"),
            Instant.parse("2026-12-23T15:31:00Z"),
            RouteSummary(emptyList(), null),
            emptyList(),
            true,
        )

    @Test
    fun returnsCompleteResultAsIs() {
        assertEquals(done, calculate { done })
    }

    @Test
    fun failsAndInterruptsCalculationOverTimeLimit() {
        val interrupted = CountDownLatch(1)

        val result =
            calculate(Duration.ofMillis(100)) {
                try {
                    Thread.sleep(Duration.ofSeconds(30))
                } catch (_: InterruptedException) {
                    interrupted.countDown()
                }
                done
            }

        assertEquals(failed, result)
        assertTrue(interrupted.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun failsOnExceptionWithoutLoggingItsMessage(output: CapturedOutput) {
        assertEquals(failed, calculate { throw IllegalStateException("home 37.6812") })
        assertTrue("IllegalStateException" in output.all)
        assertFalse("37.6812" in output.all)
    }

    @Test
    fun logsOwnCodePathAndRootCauseOfLibraryFailure(output: CapturedOutput) {
        calculate {
            try {
                Integer.parseInt("37.6812")
            } catch (exception: NumberFormatException) {
                throw IllegalStateException(exception)
            }
            done
        }

        val failure = output.all.lines().single { "Last train calculation failed" in it }
        assertTrue("java.lang.IllegalStateException, java.lang.NumberFormatException" in failure)
        assertTrue("TimeLimitedLastTrainTest.kt:" in failure)
        assertTrue("TimeLimitedLastTrain.kt:" in failure)
        assertFalse("37.6812" in failure)
    }

    @Test
    fun failsOnError() {
        assertEquals(failed, calculate { throw StackOverflowError() })
    }

    @Test
    fun failsWhenCalculatedResultIsIncomplete() {
        assertEquals(failed, calculate { done.copy(deadlineAt = null) })
        assertEquals(failed, calculate { done.copy(arriveAt = null) })
        assertEquals(failed, calculate { done.copy(route = null) })
    }

    @ParameterizedTest
    @EnumSource(names = ["WALKABLE", "UNSUPPORTED", "NO_ROUTE", "FAILED"])
    fun dropsRouteOfUncalculatedStatus(status: ParticipantStatus) {
        assertEquals(failed.copy(status = status), calculate { done.copy(status = status) })
    }

    @Test
    fun runsOnlyAsManyCalculationsAsAllowedAtTheSameTime() {
        val running = AtomicInteger()
        val mostRunning = AtomicInteger()
        val lastTrain = lastTrain(maxConcurrent = 3) {
            mostRunning.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            Thread.sleep(20)
            running.decrementAndGet()
            done
        }

        val results = Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            executor.invokeAll(List(30) { Callable { lastTrain.calculate(query) } }).map { it.get() }
        }
        lastTrain.stop()

        assertEquals(List(30) { done }, results)
        assertEquals(3, mostRunning.get())
    }

    @Test
    fun rejectsInsteadOfFailingWhenTheTurnDoesNotComeInTime() {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val lastTrain = lastTrain(maxConcurrent = 1, waitingLimit = Duration.ofMillis(100)) {
            started.countDown()
            finish.await()
            done
        }

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            val first = executor.submit(Callable { lastTrain.calculate(query) })
            started.await()
            val rejected = assertFailsWith<ApiException> { lastTrain.calculate(query) }
            finish.countDown()

            assertEquals(ErrorCode.CALCULATION_BUSY, rejected.code)
            assertEquals(done, first.get())
            assertEquals(done, lastTrain.calculate(query))
        }
        lastTrain.stop()
    }

    @Test
    fun givesTheTurnBackAfterFailuresAndTimeouts() {
        val answers = ArrayDeque<() -> LastTrainResult>(
            listOf(
                { error("calculation broke") },
                {
                    Thread.sleep(Duration.ofSeconds(30))
                    done
                },
                { done },
            ),
        )
        val lastTrain = lastTrain(maxConcurrent = 1, timeLimit = Duration.ofMillis(200)) { answers.removeFirst()() }

        assertEquals(listOf(failed, failed, done), List(3) { lastTrain.calculate(query) })
        lastTrain.stop()
    }

    @Test
    fun recordsOutcomeOfEveryCalculationWithoutPersonalData(output: CapturedOutput) {
        calculate { done }
        calculate { throw IllegalStateException("home 37.6812") }

        val records = output.all.lines().filter { "Last train calculation finished" in it }
        assertEquals(listOf("DONE", "FAILED"), records.map { it.substringAfterLast(" ") })
        assertFalse(records.any { "37." in it.substringAfter("Last train") })
    }

    @Test
    fun recordsRejectionAfterWaiting(output: CapturedOutput) {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val lastTrain = lastTrain(maxConcurrent = 1, waitingLimit = Duration.ofMillis(50)) {
            started.countDown()
            finish.await()
            done
        }

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            executor.submit(Callable { lastTrain.calculate(query) })
            started.await()
            assertFailsWith<ApiException> { lastTrain.calculate(query) }
            finish.countDown()
        }
        lastTrain.stop()

        assertTrue("Last train calculation finished as CALCULATION_BUSY" in output.all)
    }

    private fun calculate(
        timeLimit: Duration = Duration.ofSeconds(5),
        answer: (LastTrainQuery) -> LastTrainResult,
    ): LastTrainResult {
        val lastTrain = lastTrain(timeLimit = timeLimit, answer = answer)
        return try {
            lastTrain.calculate(query)
        } finally {
            lastTrain.stop()
        }
    }

    private fun lastTrain(
        maxConcurrent: Int = 3,
        timeLimit: Duration = Duration.ofSeconds(5),
        waitingLimit: Duration = Duration.ofSeconds(5),
        answer: (LastTrainQuery) -> LastTrainResult,
    ): TimeLimitedLastTrain {
        val calculator =
            object : LastTrainCalculator {
                override fun calculate(query: LastTrainQuery) = answer(query)
            }
        return TimeLimitedLastTrain(
            calculator,
            timeLimit,
            preparationLimit = Duration.ofSeconds(5),
            maxConcurrent = maxConcurrent,
            waitingLimit = waitingLimit,
        )
    }
}
