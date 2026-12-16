package com.premisefold;

import com.premisefold.service.ScoringEngine;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class PremiseFoldApplication {
    public static void main(String[] args) {
        SpringApplication.run(PremiseFoldApplication.class, args);
    }

    @Bean
    ScoringEngine scoringEngine() {
        return new ScoringEngine();
    }
}
