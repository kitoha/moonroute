package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@Component
class LastTrainPlannerProvider(private val networks: RailNetworkRepository, private val buses: BusRouteRepository) {
    private data class PlannerKey(val versionIds: List<Long>, val dayType: DayType)

    private val lock = ReentrantLock()
    private val planners =
        object : LinkedHashMap<PlannerKey, LastTrainPlanner>(MAX_CACHED_PLANNERS, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<PlannerKey, LastTrainPlanner>) = size > MAX_CACHED_PLANNERS
        }

    fun plannerFor(date: LocalDate, dayType: DayType): LastTrainPlanner {
        val key = PlannerKey(networks.versionIdsOn(date), dayType)
        return lock.withLock {
            planners.getOrPut(key) {
                LastTrainPlanner(networks.load(key.versionIds, dayType), buses.load(key.versionIds, dayType))
            }
        }
    }

    private companion object {
        const val MAX_CACHED_PLANNERS = 6
    }
}
