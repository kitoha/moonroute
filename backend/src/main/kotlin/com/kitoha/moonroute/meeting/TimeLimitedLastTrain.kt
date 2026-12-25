package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.lasttrain.LastTrainCalculator
import com.kitoha.moonroute.lasttrain.LastTrainQuery
import com.kitoha.moonroute.lasttrain.LastTrainResult
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

@Component
class TimeLimitedLastTrain(
    private val calculator: LastTrainCalculator,
    @Value("\${moonroute.last-train.time-limit}") private val timeLimit: Duration,
) {
    private val executor = Executors.newVirtualThreadPerTaskExecutor()

    fun calculate(query: LastTrainQuery): LastTrainResult {
        val calculation = executor.submit(Callable { calculator.calculate(query) })
        return try {
            normalize(calculation.get(timeLimit.toNanos(), TimeUnit.NANOSECONDS))
        } catch (_: TimeoutException) {
            calculation.cancel(true)
            log.warn("Last train calculation exceeded {}", timeLimit)
            withoutRoute(ParticipantStatus.FAILED)
        } catch (exception: ExecutionException) {
            logWithoutMessage(exception.cause ?: exception)
            withoutRoute(ParticipantStatus.FAILED)
        } catch (_: InterruptedException) {
            calculation.cancel(true)
            Thread.currentThread().interrupt()
            withoutRoute(ParticipantStatus.FAILED)
        }
    }

    @PreDestroy
    fun stop() {
        executor.shutdownNow()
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

    private fun logWithoutMessage(cause: Throwable) {
        log.warn("Last train calculation failed: {} at {}", cause.javaClass.name, cause.stackTrace.firstOrNull())
    }

    private companion object {
        private val log = LoggerFactory.getLogger(TimeLimitedLastTrain::class.java)
    }
}
