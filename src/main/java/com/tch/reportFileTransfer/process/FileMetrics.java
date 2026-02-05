package com.tch.reportFileTransfer.process;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class FileMetrics {

    private final Counter processed;
    private final Counter failed;

    public FileMetrics(MeterRegistry registry) {
        this.processed = registry.counter("files.processed");
        this.failed = registry.counter("files.failed");
    }

    public void processed() {
        processed.increment();
    }

    public void failed() {
        failed.increment();
    }
}
