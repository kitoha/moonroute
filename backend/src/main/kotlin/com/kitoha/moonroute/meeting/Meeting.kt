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
    val title: String?,
    val placeName: String,
    val placeLat: Double,
    val placeLng: Double,
    val meetDate: LocalDate,
    @Enumerated(EnumType.STRING)
    val dayType: DayType,
    val ownerTokenHash: String?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    @CreationTimestamp
    val createdAt: Instant? = null

    val expiresAt: Instant = meetDate.plusDays(DAYS_UNTIL_LINK_CLOSES).atStartOfDay(SEOUL).toInstant()

    fun isExpiredAt(now: Instant): Boolean = !now.isBefore(expiresAt)
}
