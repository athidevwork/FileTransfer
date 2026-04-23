package com.tch.reportFileTransfer.process;

public enum RoutePriority {
    P1_CRITICAL(1),   // must go first (SLA breach if delayed)
    P2_HIGH(2),
    P3_STANDARD(3),
    P4_LOW(4),
    P5_BATCH(5),
    P6_BACKGROUND(6);

    private final int priority;

    RoutePriority(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }
}
