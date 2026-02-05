package com.tch.reportFileTransfer.process;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

@Component
public class PriorityEventQueues {

    private final EnumMap<RoutePriority, BlockingQueue<RouteFileEvent>> queues =
            new EnumMap<>(RoutePriority.class);

    public PriorityEventQueues(MeterRegistry meterRegistry) {
        for (RoutePriority p : RoutePriority.values()) {
            BlockingQueue<RouteFileEvent> queue = new LinkedBlockingQueue<>();
            queues.put(p, queue);

            // 📊 Queue depth gauge
            Gauge.builder("file.queue.depth", queue, BlockingQueue::size)
                    .tag("priority", p.name())
                    .description("Number of files waiting in queue")
                    .register(meterRegistry);
        }
    }

    public void enqueue(RoutePriority priority, RouteFileEvent event, MeterRegistry meterRegistry) {
        queues.get(priority).offer(event);

        meterRegistry.counter(
                "file.queue.enqueued",
                "priority", priority.name()
        ).increment();
    }

    public RouteFileEvent take(RoutePriority priority) throws InterruptedException {
        return queues.get(priority).take();
    }

    public BlockingQueue<RouteFileEvent> get(RoutePriority priority) {
        return queues.get(priority);
    }
}
