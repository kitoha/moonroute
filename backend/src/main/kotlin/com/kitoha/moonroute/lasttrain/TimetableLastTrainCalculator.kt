package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Component
class TimetableLastTrainCalculator(private val planners: LastTrainPlannerProvider) : LastTrainCalculator {
    override fun calculate(query: LastTrainQuery): LastTrainResult = prepare(query)()

    override fun prepare(query: LastTrainQuery): () -> LastTrainResult {
        val planner = planners.plannerFor(query.meetDate, query.dayType)
        return { calculateWith(planner, query) }
    }

    override fun loadTimetable(meetDate: LocalDate, dayType: DayType) {
        planners.plannerFor(meetDate, dayType)
    }

    private fun calculateWith(planner: LastTrainPlanner, query: LastTrainQuery): LastTrainResult {
        val plan = planner.plan(query.place, query.home)
        val recommended = plan.recommended
        val clock = ServiceDayClock(query.meetDate)
        return LastTrainResult(
            status = plan.status,
            deadlineAt = recommended?.let { clock.minuteBefore(it.leaveBySec) },
            arriveAt = recommended?.let { clock.minuteAfter(it.homeSec) },
            route = recommended?.let { RouteSummary(planner.legsOf(it, clock), plan.remainingMeters) },
            otherOptions = listOfNotNull(
                plan.lastResort?.let { planner.optionOf(RouteOptionType.LAST_RESORT, it, clock) },
                plan.laterByBus?.let { planner.optionOf(RouteOptionType.LATER_BUS, it, clock) },
            ),
            hasEstimate = recommended?.usesBus ?: false,
        )
    }

    private fun LastTrainPlanner.optionOf(type: RouteOptionType, journey: DoorToDoorJourney, clock: ServiceDayClock) =
        RouteOption(
            type = type,
            deadlineAt = clock.minuteBefore(journey.leaveBySec),
            arriveAt = clock.minuteAfter(journey.homeSec),
            legs = legsOf(journey, clock),
        )

    private fun LastTrainPlanner.legsOf(journey: DoorToDoorJourney, clock: ServiceDayClock): List<RouteLeg> =
        listOfNotNull(journey.busFromPlace?.let { busLeg(it, clock) }) +
            journey.trains?.chain().orEmpty().map { trainLeg(it, clock) } +
            listOfNotNull(journey.busToHome?.let { busLeg(it, clock) })

    private fun LastTrainPlanner.trainLeg(boarding: Boarding, clock: ServiceDayClock): RouteLeg {
        val from = stationAt(boarding.first.from)
        return RouteLeg(
            type = LegType.SUBWAY,
            line = from.line,
            from = from.name,
            to = stationAt(boarding.last.to).name,
            departAt = clock.at(boarding.first.departSec),
            arriveAt = clock.at(boarding.last.arriveSec),
        )
    }

    private fun busLeg(ride: BusRide, clock: ServiceDayClock) = RouteLeg(
        type = LegType.BUS,
        line = ride.route,
        from = ride.from,
        to = ride.to,
        departAt = clock.at(ride.departSec),
        arriveAt = clock.at(ride.arriveSec),
    )

    private class ServiceDayClock(date: LocalDate) {
        private val startOfDay: Instant = date.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant()

        fun at(sec: Int): Instant = startOfDay.plusSeconds(sec.toLong())

        fun minuteBefore(sec: Int): Instant = at(Math.floorDiv(sec, 60) * 60)

        fun minuteAfter(sec: Int): Instant = at(Math.ceilDiv(sec, 60) * 60)
    }
}
