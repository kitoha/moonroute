package com.kitoha.moonroute.meeting

import org.springframework.stereotype.Component
import java.time.DayOfWeek
import java.time.LocalDate

@Component
class DayTypeResolver(private val holidays: HolidayRepository) {
    fun resolve(date: LocalDate): DayType = when {
        date.dayOfWeek == DayOfWeek.SUNDAY || holidays.existsById(date) -> DayType.HOLIDAY
        date.dayOfWeek == DayOfWeek.SATURDAY -> DayType.SATURDAY
        else -> DayType.WEEKDAY
    }
}
