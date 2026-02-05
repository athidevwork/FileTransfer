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
        for (RoutePriority priority : RoutePriority.values()) {
            startDispatcher(priority);
        }
    }

    private void startDispatcher(RoutePriority priority) {
        Thread t = new Thread(
                () -> dispatchLoop(priority),
                "dispatcher-" + priority
        );
        t.start();
    }

    private void dispatchLoop(RoutePriority priority) {
        log.info("Dispatcher started for {}", priority);

        while (true) {
            try {
                RouteFileEvent event = priorityQueues.take(priority);

                log.info("Dispatching {} for priority {}",
                        event.getFile(),
                        priority);

                processor.process(event);

            } catch (Exception e) {
                log.error("Dispatch error for " + priority, e);
            }
        }
    }
}
