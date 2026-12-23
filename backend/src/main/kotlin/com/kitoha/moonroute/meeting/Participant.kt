package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.lasttrain.RouteOption
import com.kitoha.moonroute.lasttrain.RouteSummary
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.UpdateTimestamp
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "participant")
class Participant(
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_id")
    val meeting: Meeting,
    val nickname: String?,
    val homeLabel: String?,
    val editTokenHash: String?,
    @Enumerated(EnumType.STRING)
    val status: ParticipantStatus,
    val deadlineAt: Instant?,
    val arriveAt: Instant?,
    val hasEstimate: Boolean,
    @JdbcTypeCode(SqlTypes.JSON)
    val routeSummary: RouteSummary?,
    @JdbcTypeCode(SqlTypes.JSON)
    val otherOptions: List<RouteOption>?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    @CreationTimestamp
    val createdAt: Instant? = null

    @UpdateTimestamp
    val updatedAt: Instant? = null
}
