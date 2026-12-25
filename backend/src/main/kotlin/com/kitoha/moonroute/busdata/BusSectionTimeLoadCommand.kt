package com.kitoha.moonroute.busdata

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.nio.file.Path

@Component
@ConditionalOnProperty("bus-section.load.file")
class BusSectionTimeLoadCommand(
    private val loader: BusSectionTimeLoader,
    @Value("\${bus-section.load.file}") private val file: Path,
) : ApplicationRunner {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        val report = loader.load(file)
        log.info(
            "버스 구간 운행시간 적재: 기준일 {}, 노선 {}개, 구간 {}개",
            report.baseDate,
            report.routeCount,
            report.sectionCount,
        )
    }
}
