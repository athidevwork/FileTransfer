package com.tch.reportFileTransfer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * Executor for file processing.
     * Named "fileProcessorExecutor" to match @Async("fileProcessorExecutor")
     * in FileEventProcessor.
     *
     * Thread pool sizing:
     *   - corePoolSize=10: always-on threads for sustained throughput
     *   - maxPoolSize=20:  burst capacity for 1000-bank load
     *   - queueCapacity=500: backpressure buffer before rejecting
     */
    @Bean(name = "fileProcessorExecutor")
    public Executor fileProcessorExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(20);
        executor.setMaxPoolSize(50);
        executor.setQueueCapacity(10000);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("file-processor-");

        // Caller runs rejected tasks instead of throwing — prevents silent drops
        executor.setRejectedExecutionHandler(
                new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());

        executor.initialize();
        return executor;
    }
}