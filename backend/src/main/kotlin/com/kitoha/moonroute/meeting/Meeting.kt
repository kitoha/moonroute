package com.kitoha.moonroute.meeting

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private const val DAYS_UNTIL_LINK_CLOSES = 3L
internal val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

@Entity
@Table(name = "meeting")
class Meeting(
    val code: String,
    var title: String?,
    var placeName: String,
    var placeLat: Double,
    var placeLng: Double,
    var meetDate: LocalDate,
    @Enumerated(EnumType.STRING)
    var dayType: DayType,
    val ownerTokenHash: String?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    @CreationTimestamp
    val createdAt: Instant? = null

    var expiresAt: Instant = linkClosingTime(meetDate)

    fun isExpiredAt(now: Instant): Boolean = !now.isBefore(expiresAt)

    fun moveTo(date: LocalDate, dayType: DayType) {
        meetDate = date
        this.dayType = dayType
        expiresAt = linkClosingTime(date)
    }

    fun hasSamePlaceAndDate(other: Meeting): Boolean =
        placeLat == other.placeLat && placeLng == other.placeLng && meetDate == other.meetDate
}

private fun linkClosingTime(meetDate: LocalDate): Instant =
    meetDate.plusDays(DAYS_UNTIL_LINK_CLOSES).atStartOfDay(SEOUL).toInstant()
