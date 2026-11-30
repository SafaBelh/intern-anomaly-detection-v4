package com.anomaly.detection.config;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class JacksonConfig {

    @Bean
    @Primary
    public ObjectMapper jacksonJsonMapper() {
        return JsonMapper.builder()

            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)

            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

            .enable(tools.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)

            .build();
    }
}
