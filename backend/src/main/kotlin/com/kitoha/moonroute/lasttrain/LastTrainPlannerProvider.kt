package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@Component
class LastTrainPlannerProvider(
    private val networks: RailNetworkRepository,
    private val buses: BusRouteRepository,
    @Value("\${moonroute.last-train.loading-limit}") private val loadingLimit: Duration,
) {
    private data class PlannerKey(val versionIds: List<Long>, val dayType: DayType)

    private val log = LoggerFactory.getLogger(javaClass)
    private val loaders = Executors.newVirtualThreadPerTaskExecutor()
    private val oneLoadAtATime = ReentrantLock()
    private val plannersLock = ReentrantLock()
    private val planners =
        object : LinkedHashMap<PlannerKey, CompletableFuture<LastTrainPlanner>>(MAX_CACHED_PLANNERS, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<PlannerKey, CompletableFuture<LastTrainPlanner>>) =
                size > MAX_CACHED_PLANNERS
        }

    fun plannerFor(date: LocalDate, dayType: DayType): LastTrainPlanner {
        val key = PlannerKey(networks.versionIdsOn(date), dayType)
        val planner = plannersLock.withLock { planners.getOrPut(key) { startLoading(key) } }
        return try {
            planner.get()
        } catch (exception: ExecutionException) {
            throw exception.cause ?: exception
        }
    }

    @PreDestroy
    fun stop() {
        loaders.shutdownNow()
    }

    private fun startLoading(key: PlannerKey): CompletableFuture<LastTrainPlanner> {
        val planner = CompletableFuture<LastTrainPlanner>()
        val loading = loaders.submit {
            try {
                planner.complete(load(key))
            } catch (failure: Throwable) {
                fail(key, planner, failure)
            }
        }
        CompletableFuture.delayedExecutor(loadingLimit.toMillis(), TimeUnit.MILLISECONDS).execute {
            if (!planner.isDone) {
                fail(key, planner, TimeoutException())
                loading.cancel(true)
            }
        }
        return planner
    }

    private fun load(key: PlannerKey): LastTrainPlanner {
        oneLoadAtATime.lockInterruptibly()
        try {
            val startedAt = System.nanoTime()
            val planner = LastTrainPlanner(
                networks.load(key.versionIds, key.dayType),
                buses.load(key.versionIds, key.dayType),
            )
            log.info("Loaded {} planner in {}", key.dayType, Duration.ofNanos(System.nanoTime() - startedAt))
            return planner
        } finally {
            oneLoadAtATime.unlock()
        }
    }

    private fun fail(key: PlannerKey, planner: CompletableFuture<LastTrainPlanner>, failure: Throwable) {
        plannersLock.withLock { planners.remove(key, planner) }
        if (planner.completeExceptionally(failure)) {
            log.warn("Loading {} planner failed: {}", key.dayType, failure.javaClass.name)
        }
    }

    private companion object {
        const val MAX_CACHED_PLANNERS = 6
    }
}
