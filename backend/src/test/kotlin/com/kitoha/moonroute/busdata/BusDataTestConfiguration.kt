package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.AdjustableClock
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import java.util.concurrent.CopyOnWriteArrayList

const val TEST_ADMIN_TOKEN = "test-admin"
const val ROUTE_LIST_CALL = "ROUTE_LIST"
val TEST_ROUTE_IDS = listOf("100100025", "100100389", "100100522", "104900002")

@TestConfiguration(proxyBeanMethods = false)
class BusDataTestConfiguration {
    @Bean
    @Primary
    fun adjustableClock() = AdjustableClock()

    @Bean
    @Primary
    fun scriptedBusApi() = ScriptedBusApi()
}

class ScriptedBusApi : BusApi {
    val calls = CopyOnWriteArrayList<String>()

    @Volatile
    var answer: (String) -> BusApiReply = ::recordedAnswer

    fun reset() {
        calls.clear()
        answer = ::recordedAnswer
    }

    override fun routeList(): BusApiReply = reply(ROUTE_LIST_CALL)

    override fun routeStops(routeId: String): BusApiReply = reply(routeId)

    private fun reply(call: String): BusApiReply {
        calls += call
        return answer(call)
    }
}

fun recordedAnswer(call: String): BusApiReply =
    BusApiReply.Received(busFixture(if (call == ROUTE_LIST_CALL) "route-list" else "route-stops-$call"))
