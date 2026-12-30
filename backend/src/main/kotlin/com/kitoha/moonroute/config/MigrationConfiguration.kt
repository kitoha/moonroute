package com.kitoha.moonroute.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
class MigrationConfiguration {
    @Bean
    fun migrationStrategy(@Value("\${moonroute.migrate-on-start}") migrates: Boolean) =
        FlywayMigrationStrategy { if (migrates) it.migrate() }
}
