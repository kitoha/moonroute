package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.lasttrain.LastTrainCalculator
import com.kitoha.moonroute.lasttrain.LastTrainQuery
import com.kitoha.moonroute.lasttrain.LastTrainResult
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

val MEETING_DAY_NOON: Instant = Instant.parse("2026-12-23T03:00:00Z")

@TestConfiguration(proxyBeanMethods = false)
class MeetingApiTestConfiguration {
    @Bean
    @Primary
    fun adjustableClock() = AdjustableClock()

    @Bean
    @Primary
    fun scriptedLinkCodes() = ScriptedLinkCodes()

    @Bean
    @Primary
    fun scriptedLastTrain() = ScriptedLastTrain()
}

class ScriptedLastTrain : LastTrainCalculator {
    val queries = CopyOnWriteArrayList<LastTrainQuery>()
    val loadedTimetables = CopyOnWriteArrayList<Pair<LocalDate, DayType>>()

    @Volatile
    var answer: (LastTrainQuery) -> LastTrainResult = { noRoute }

    @Volatile
    var onTimetableLoad: () -> Unit = {}

    fun reset() {
        queries.clear()
        loadedTimetables.clear()
        onTimetableLoad = {}
        answer = { noRoute }
    }

    override fun calculate(query: LastTrainQuery): LastTrainResult {
        queries.add(query)
        return answer(query)
    }

    override fun loadTimetable(meetDate: LocalDate, dayType: DayType) {
        loadedTimetables.add(meetDate to dayType)
        onTimetableLoad()
    }

    private companion object {
        private val noRoute = LastTrainResult(ParticipantStatus.NO_ROUTE, null, null, null, emptyList(), false)
    }
}

class AdjustableClock : Clock() {
    @Volatile
    var now: Instant = MEETING_DAY_NOON

    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
}

class ScriptedLinkCodes : LinkCodeGenerator() {
    private val upcoming = ArrayDeque<String>()
    private val generated = AtomicInteger()

    val generatedCount: Int get() = generated.get()

    fun reset(vararg codes: String) {
        upcoming.clear()
        upcoming.addAll(codes)
        generated.set(0)
    }

    override fun generate(): String {
        generated.incrementAndGet()
        return upcoming.removeFirstOrNull() ?: super.generate()
    }
}
