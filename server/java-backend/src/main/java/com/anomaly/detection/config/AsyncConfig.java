package com.anomaly.detection.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class AsyncConfig {

    @Value("${app.activation.parallelism:3}")
    private int activationParallelism;

    @Value("${app.activation.queue-capacity:1000}")
    private int activationQueueCapacity;

    @Bean(name = "activationExecutor")
    public Executor activationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, activationParallelism));
        executor.setMaxPoolSize(Math.max(1, activationParallelism));

        executor.setQueueCapacity(Math.max(1, activationQueueCapacity));
        executor.setThreadNamePrefix("tenant-activation-");
        executor.initialize();
        return executor;
    }
}
