package com.kitoha.moonroute.config

import org.hibernate.cfg.MappingSettings
import org.hibernate.type.format.jackson.Jackson3JsonFormatMapper
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.json.JsonMapper

@Configuration(proxyBeanMethods = false)
class HibernateJsonConfiguration {
    @Bean
    fun jsonColumnFormat(jsonMapper: JsonMapper) = HibernatePropertiesCustomizer { properties ->
        properties[MappingSettings.JSON_FORMAT_MAPPER] = Jackson3JsonFormatMapper(jsonMapper)
    }
}
