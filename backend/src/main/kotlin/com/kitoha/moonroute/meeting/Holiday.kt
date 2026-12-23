package com.kitoha.moonroute.meeting

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDate

@Entity
@Table(name = "holiday")
class Holiday(
    @Id
    val date: LocalDate,
    val name: String,
)
