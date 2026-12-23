package com.kitoha.moonroute.lasttrain

import org.springframework.stereotype.Component
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Component
class TimetableLastTrainCalculator(private val planners: JourneyPlannerProvider) : LastTrainCalculator {
    override fun calculate(query: LastTrainQuery): LastTrainResult {
        val planner = planners.plannerFor(query.meetDate, query.dayType)
        val plan = planner.plan(query.place, query.home)
        val recommended = plan.recommended
        val clock = ServiceDayClock(query.meetDate)
        return LastTrainResult(
            status = plan.status,
            deadlineAt = recommended?.let { clock.minuteBefore(it.leaveBySec) },
            arriveAt = recommended?.let { clock.minuteAfter(it.homeSec) },
            route = recommended?.let { RouteSummary(planner.legsOf(it, clock), plan.remainingMeters) },
            otherOptions = listOfNotNull(plan.lastResort?.let { toLastResort(it, planner, clock) }),
            hasEstimate = false,
        )
    }

    private fun toLastResort(journey: Journey, planner: JourneyPlanner, clock: ServiceDayClock) = RouteOption(
        type = RouteOptionType.LAST_RESORT,
        deadlineAt = clock.minuteBefore(journey.leaveBySec),
        arriveAt = clock.minuteAfter(journey.homeSec),
        legs = planner.legsOf(journey, clock),
    )

    private fun JourneyPlanner.legsOf(journey: Journey, clock: ServiceDayClock): List<RouteLeg> =
        journey.boarding.chain().map { boarding ->
            val from = stationAt(boarding.first.from)
            RouteLeg(
                type = LegType.SUBWAY,
                line = from.line,
                from = from.name,
                to = stationAt(boarding.last.to).name,
                departAt = clock.at(boarding.first.departSec),
                arriveAt = clock.at(boarding.last.arriveSec),
            )
        }

    private class ServiceDayClock(date: LocalDate) {
        private val startOfDay: Instant = date.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant()

        fun at(sec: Int): Instant = startOfDay.plusSeconds(sec.toLong())

        fun minuteBefore(sec: Int): Instant = at(Math.floorDiv(sec, 60) * 60)

        fun minuteAfter(sec: Int): Instant = at(Math.ceilDiv(sec, 60) * 60)
    }
}
