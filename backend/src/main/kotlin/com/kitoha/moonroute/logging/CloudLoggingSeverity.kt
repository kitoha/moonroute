package com.kitoha.moonroute.logging

import ch.qos.logback.classic.Level
import org.springframework.boot.json.JsonWriter.Members
import org.springframework.boot.json.JsonWriter.NameProcessor
import org.springframework.boot.json.JsonWriter.ValueProcessor
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer

class CloudLoggingSeverity : StructuredLoggingJsonMembersCustomizer<Any> {
    override fun customize(members: Members<Any>) {
        members.applyingNameProcessor(NameProcessor.of { name -> if (name == "level") "severity" else name })
        members.applyingValueProcessor(
            ValueProcessor.of<Any> { value ->
                if (value ==
                    Level.WARN
                ) {
                    "WARNING"
                } else {
                    value
                }
            },
        )
    }
}
