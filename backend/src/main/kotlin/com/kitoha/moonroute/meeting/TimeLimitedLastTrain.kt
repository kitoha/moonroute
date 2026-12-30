package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import com.kitoha.moonroute.lasttrain.LastTrainCalculator
import com.kitoha.moonroute.lasttrain.LastTrainQuery
import com.kitoha.moonroute.lasttrain.LastTrainResult
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

private const val OWN_PACKAGE = "com.kitoha.moonroute."
private const val MAX_LOGGED_CAUSES = 5
private const val MAX_LOGGED_FRAMES = 10
private val RETRY_AFTER_BUSY = Duration.ofSeconds(10)

@Component
class TimeLimitedLastTrain(
    private val calculator: LastTrainCalculator,
    @Value("\${moonroute.last-train.time-limit}") private val timeLimit: Duration,
    @Value("\${moonroute.last-train.preparation-limit}") private val preparationLimit: Duration,
    @Value("\${moonroute.last-train.max-concurrent}") private val maxConcurrent: Int,
    @Value("\${moonroute.last-train.waiting-limit}") private val waitingLimit: Duration,
) {
    init {
        require(maxConcurrent > 0) { "LAST_TRAIN_MAX_CONCURRENT must be positive, but is $maxConcurrent" }
    }

    private val seats = Semaphore(maxConcurrent, true)
    private val preparing = Executors.newVirtualThreadPerTaskExecutor()
    private val calculating =
        Executors.newFixedThreadPool(maxConcurrent, Thread.ofPlatform().name("last-train-", 1).daemon().factory())

    fun calculate(query: LastTrainQuery): LastTrainResult {
        val record = CalculationRecord()
        return try {
            calculate(query, record).also { record.finish(it.status.name) }
        } catch (exception: ApiException) {
            record.finish(exception.code.name)
            throw exception
        }
    }

    fun loadTimetable(meetDate: LocalDate, dayType: DayType) {
        try {
            preparing.runWithin(preparationLimit, "timetable loading") { calculator.loadTimetable(meetDate, dayType) }
        } catch (_: TimeoutException) {
            return
        } catch (exception: ExecutionException) {
            logWithoutMessage("Timetable loading", exception.cause ?: exception)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun calculate(query: LastTrainQuery, record: CalculationRecord): LastTrainResult = try {
        val calculation = preparing.runWithin(preparationLimit, "preparation") { calculator.prepare(query) }
        normalize(inTurn(record) { calculating.runWithin(timeLimit, "calculation", calculation) })
    } catch (_: TimeoutException) {
        withoutRoute(ParticipantStatus.FAILED)
    } catch (exception: ExecutionException) {
        logWithoutMessage("Last train calculation", exception.cause ?: exception)
        withoutRoute(ParticipantStatus.FAILED)
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        withoutRoute(ParticipantStatus.FAILED)
    }

    private fun <T> inTurn(record: CalculationRecord, action: () -> T): T {
        if (!record.measureWait { seats.tryAcquire(waitingLimit.toNanos(), TimeUnit.NANOSECONDS) }) {
            log.warn("Last train calculation waited over {} for its turn", waitingLimit)
            throw ApiException(ErrorCode.CALCULATION_BUSY, RETRY_AFTER_BUSY)
        }
        return try {
            action()
        } finally {
            seats.release()
        }
    }

    private fun <T> ExecutorService.runWithin(limit: Duration, step: String, action: () -> T): T {
        val running = submit(Callable { action() })
        return try {
            running.get(limit.toNanos(), TimeUnit.NANOSECONDS)
        } catch (exception: TimeoutException) {
            log.warn("Last train {} exceeded {}", step, limit)
            throw exception
        } finally {
            running.cancel(true)
        }
    }

    @PreDestroy
    fun stop() {
        preparing.shutdownNow()
        calculating.shutdownNow()
    }

    private fun normalize(result: LastTrainResult): LastTrainResult = when {
        result.status !in CALCULATED_STATUSES -> withoutRoute(result.status)

        result.deadlineAt == null || result.arriveAt == null || result.route == null -> {
            log.warn("Last train calculation returned an incomplete {} result", result.status)
            withoutRoute(ParticipantStatus.FAILED)
        }

        else -> result
    }

    private fun withoutRoute(status: ParticipantStatus) = LastTrainResult(status, null, null, null, emptyList(), false)

    private fun logWithoutMessage(step: String, cause: Throwable) {
        val causes = generateSequence(cause) { it.cause }.take(MAX_LOGGED_CAUSES).map { it.javaClass.name }.toList()
        val ownFrames = cause.stackTrace.filter { it.className.startsWith(OWN_PACKAGE) }.take(MAX_LOGGED_FRAMES)
        log.warn("{} failed: {} at {}", step, causes, ownFrames)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(TimeLimitedLastTrain::class.java)
    }
}
