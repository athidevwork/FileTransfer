package com.tch.reportFileTransfer.process;

public enum RoutePriority {
    P1_CRITICAL,   // must go first (SLA breach if delayed)
    P2_HIGH,
    P3_STANDARD,
    P4_LOW,
    P5_BATCH,
    P6_BACKGROUND
}
