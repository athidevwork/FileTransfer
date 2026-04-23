package com.tch.reportFileTransfer.process;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
//@Slf4j
public class Dispatcher {

    private final PriorityEventQueues priorityQueues;
    private final FileEventProcessor processor;

    private static final Logger log = LoggerFactory.getLogger(Dispatcher.class);

    public Dispatcher(PriorityEventQueues priorityQueues,
                      FileEventProcessor processor) {
        this.priorityQueues = priorityQueues;
        this.processor = processor;
    }

    @PostConstruct
    public void start() {
        Thread t = new Thread(this::dispatchLoop, "dispatcher-main");
        t.start();
    }

    private void dispatchLoop() {
        log.info("Dispatcher started (single thread, strict priority)");
        while (true) {
            try {
                RouteFileEvent event = priorityQueues.takeNext();
                log.info("Dispatching {} (routeId={})", event.getFile(), event.getRouteConfigId());
                processor.process(event);
            } catch (Exception e) {
                log.error("Dispatch error", e);
            }
        }
    }
}
