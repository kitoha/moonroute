package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@Component
class JourneyPlannerProvider(private val networks: RailNetworkRepository) {
    private data class PlannerKey(val versionIds: List<Long>, val dayType: DayType)

    private val lock = ReentrantLock()
    private val planners =
        object : LinkedHashMap<PlannerKey, JourneyPlanner>(MAX_CACHED_PLANNERS, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<PlannerKey, JourneyPlanner>) = size > MAX_CACHED_PLANNERS
        }

    fun plannerFor(date: LocalDate, dayType: DayType): JourneyPlanner {
        val key = PlannerKey(networks.versionIdsOn(date), dayType)
        return lock.withLock {
            planners.getOrPut(key) { JourneyPlanner(networks.load(key.versionIds, dayType)) }
        }
    }

    private companion object {
        const val MAX_CACHED_PLANNERS = 6
    }
}
