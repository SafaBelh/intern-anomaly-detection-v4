package com.anomaly.detection;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.anomaly.detection.config.DotEnvLoader;

@SpringBootApplication
@EnableScheduling
public class AnomalyDetectionApplication {

    public static void main(String[] args) {
        DotEnvLoader.loadIntoSystemProperties();
        SpringApplication.run(AnomalyDetectionApplication.class, args);
    }
}
