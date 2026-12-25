package com.kitoha.moonroute.timetable

import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Component
import java.nio.file.Path
import java.time.LocalDate

@ConfigurationProperties("timetable.load")
data class TimetableLoadProperties(
    val seoulMetro: Path,
    val seoulMetroBaseDate: LocalDate,
    val national: Path,
    val operators: Path,
    val stations: Path,
    val transfers: Path,
)

@Component
@ConditionalOnProperty("timetable.load.seoul-metro")
@EnableConfigurationProperties(TimetableLoadProperties::class)
class TimetableLoadCommand(private val loader: TimetableLoader, private val properties: TimetableLoadProperties) :
    ApplicationRunner {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        val reports = loader.load(properties.toFiles())
        reports.forEach { report ->
            if (report.loaded) {
                log.info(
                    "{} 적재: 열차 {}개, 시각 보정 {}개, 원본 오류로 제외 {}개",
                    report.line.label,
                    report.trainCount,
                    report.correctedCount,
                    report.skippedCount,
                )
            } else {
                log.error("{} 적재하지 않음: {}", report.line.label, report.problems.take(MAX_LOGGED_PROBLEMS))
            }
        }
        val failed = reports.filterNot { it.loaded }.map { it.line.label }
        check(failed.isEmpty()) { "검증에 실패한 노선: $failed" }
    }

    private fun TimetableLoadProperties.toFiles() =
        TimetableFiles(seoulMetro, seoulMetroBaseDate, national, operators, stations, transfers)

    private companion object {
        const val MAX_LOGGED_PROBLEMS = 20
    }
}
