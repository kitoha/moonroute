package com.kitoha.moonroute

import org.springframework.aot.AotDetector
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

private val LOAD_COMMAND_OPTIONS = listOf("--timetable.load.", "--bus-section.load.")

@SpringBootApplication
class MoonrouteApplication

fun main(args: Array<String>) {
    if (isLoadCommand(args)) System.setProperty(AotDetector.AOT_ENABLED, "false")
    runApplication<MoonrouteApplication>(*args)
}

internal fun isLoadCommand(args: Array<String>): Boolean =
    args.any { argument -> LOAD_COMMAND_OPTIONS.any { argument.startsWith(it) } }
