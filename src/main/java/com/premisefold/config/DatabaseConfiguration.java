package com.premisefold.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class DatabaseConfiguration {
    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(DataSourceProperties properties) {
        if (properties.getPassword() == null || properties.getPassword().isBlank()) {
            throw new IllegalStateException("Set DB_PASSWORD in the server environment before starting PremiseFold.");
        }
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }
}
