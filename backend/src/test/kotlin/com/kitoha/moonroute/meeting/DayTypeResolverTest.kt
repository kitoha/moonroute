package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class DayTypeResolverTest(
    @Autowired private val dayTypes: DayTypeResolver,
    @Autowired private val holidays: HolidayRepository,
) {
    @ParameterizedTest
    @CsvSource(
        "2026-12-24, WEEKDAY",
        "2026-12-25, HOLIDAY",
        "2026-12-26, SATURDAY",
        "2026-12-27, HOLIDAY",
        "2027-02-06, HOLIDAY",
        "2027-02-09, HOLIDAY",
        "2027-02-10, WEEKDAY",
        "2027-05-01, HOLIDAY",
        "2027-05-03, HOLIDAY",
        "2027-06-07, WEEKDAY",
        "2027-07-19, HOLIDAY",
        "2027-12-27, HOLIDAY",
    )
    fun resolvesDayType(date: LocalDate, expected: DayType) {
        assertEquals(expected, dayTypes.resolve(date))
    }

    @Test
    fun matchesOfficialHolidayCountsOf2027() {
        val datesOf2027 = holidays.findAll().map { it.date }.filter { it.year == 2027 }

        assertEquals(24, datesOf2027.size)
        assertEquals(4, datesOf2027.count { it.dayOfWeek == DayOfWeek.SUNDAY })
        assertEquals(5, datesOf2027.count { it.dayOfWeek == DayOfWeek.SATURDAY })
    }
}
