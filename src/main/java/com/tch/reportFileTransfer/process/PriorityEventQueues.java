package com.tch.reportFileTransfer.process;

import java.util.EnumMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

@Component
public class PriorityEventQueues {

    private static final Logger log = LoggerFactory.getLogger(PriorityEventQueues.class);

    private final EnumMap<RoutePriority, BlockingQueue<RouteFileEvent>> queues =
            new EnumMap<>(RoutePriority.class);

    // Tracks how many events are in-flight at each priority level
    // so lower-priority dispatchers can yield when higher ones have work
    private final EnumMap<RoutePriority, AtomicInteger> inFlight =
            new EnumMap<>(RoutePriority.class);

    public PriorityEventQueues(MeterRegistry meterRegistry) {
        for (RoutePriority p : RoutePriority.values()) {
            BlockingQueue<RouteFileEvent> queue = new LinkedBlockingQueue<>();
            queues.put(p, queue);
            inFlight.put(p, new AtomicInteger(0));

            Gauge.builder("file.queue.depth", queue, BlockingQueue::size)
                    .tag("priority", p.name())
                    .description("Number of files waiting in queue")
                    .register(meterRegistry);
        }
    }

    public void enqueue(RoutePriority priority, RouteFileEvent event,
                        MeterRegistry meterRegistry) {
        queues.get(priority).offer(event);
        meterRegistry.counter("file.queue.enqueued",
                "priority", priority.name()).increment();
    }

    public RouteFileEvent take(RoutePriority priority) throws InterruptedException {
        return queues.get(priority).take();
    }

    public BlockingQueue<RouteFileEvent> get(RoutePriority priority) {
        return queues.get(priority);
    }

    /**
     * Takes the next event in strict global priority order.
     *
     * Algorithm:
     *   1. Scan P1→P6 with instant poll() — no timeout per queue.
     *      First non-empty queue wins. This is the fast path (microseconds).
     *   2. If all queues are empty, block on P1 for up to 20ms, then
     *      re-scan from P1. This avoids busy-spinning at idle while still
     *      checking high-priority queues first after any wait.
     *
     * Why not poll(10ms) per queue?
     *   With 8 threads each waiting 10ms per queue level, a thread could
     *   spend 60ms checking empty queues. During that window, another thread
     *   grabs a P6 event. The instant poll() sweep takes microseconds so all
     *   8 threads stay synchronized on priority order.
     *
     * @param callerPriority the priority tier this dispatcher is "assigned to"
     *                       — used to yield when higher-priority work exists.
     *                       Pass null to always take the globally highest event.
     */
    public RouteFileEvent takeNext(RoutePriority callerPriority)
            throws InterruptedException {

        while (true) {
            // Fast path: scan all queues in priority order with instant poll
            for (RoutePriority p : RoutePriority.values()) {
                // If caller is a lower-priority dispatcher and a higher-priority
                // queue has items, yield this slot to let a P1 dispatcher grab it
                if (callerPriority != null
                        && p.ordinal() < callerPriority.ordinal()
                        && !queues.get(p).isEmpty()) {
                    // There is higher-priority work — sleep briefly and re-scan
                    // so the higher-priority dispatcher thread picks it up first
                    Thread.sleep(5);
                    break;
                }

                RouteFileEvent event = queues.get(p).poll();
                if (event != null) {
                    log.debug("takeNext [caller={}] returning [{}] {}",
                            callerPriority, p, event.getFile().getFileName());
                    return event;
                }
            }

            // All queues empty — block briefly to avoid spinning
            Thread.sleep(10);
        }
    }

    // Convenience overload for callers that don't use priority-aware yielding
    public RouteFileEvent takeNext() throws InterruptedException {
        return takeNext(null);
    }

    public boolean hasHigherPriorityWork(RoutePriority than) {
        for (RoutePriority p : RoutePriority.values()) {
            if (p.ordinal() >= than.ordinal()) break;
            if (!queues.get(p).isEmpty()) return true;
        }
        return false;
    }
}