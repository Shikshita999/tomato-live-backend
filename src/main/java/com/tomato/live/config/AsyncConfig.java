package com.tomato.live.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class AsyncConfig {

    @Bean(name = "dispatchExecutor")
    public Executor dispatchExecutor(@Value("${app.dispatch.worker-threads:4}") int workerThreads) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(workerThreads);
        executor.setMaxPoolSize(workerThreads * 2);
        executor.setQueueCapacity(2000);
        executor.setThreadNamePrefix("dispatch-worker-");
        executor.initialize();
        return executor;
    }
}
