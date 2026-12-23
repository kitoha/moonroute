package com.kitoha.moonroute

import org.springframework.boot.fromApplication
import org.springframework.boot.with

fun main(args: Array<String>) {
    fromApplication<MoonrouteApplication>().with(TestcontainersConfiguration::class).run(*args)
}
