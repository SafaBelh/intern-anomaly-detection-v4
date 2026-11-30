package com.anomaly.detection.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;

@Configuration
public class DataSourceConfig {

    @Value("${spring.datasource.url}")
    private String sharedUrl;

    @Value("${spring.datasource.username}")
    private String sharedUsername;

    @Value("${spring.datasource.password}")
    private String sharedPassword;

    @Value("${spring.datasource.driver-class-name}")
    private String driverClassName;

    @Bean
    @Primary
    public DataSource sharedDataSource() {
        return DataSourceBuilder.create()
                .url(sharedUrl)
                .username(sharedUsername)
                .password(sharedPassword)
                .driverClassName(driverClassName)
                .build();
    }
}
