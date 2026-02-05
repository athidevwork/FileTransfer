package com.tch.reportFileTransfer.request;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalTime;

@Data
@Getter
@Setter
public class RouteConfigRequest {
    public String configName;
    public String sourceDirectory;
    public String destDirectory;
    public Integer priority;
    public String routeGroup;
    public LocalTime executionTime;
    public String executionType;

    public boolean active;
}
