package com.tch.reportFileTransfer.process;

public enum FileStatus {
    SCHEDULED,
    PROCESSING,
    RETRYING,
    SUCCESS,
    FAILED,
    DLQ
}
