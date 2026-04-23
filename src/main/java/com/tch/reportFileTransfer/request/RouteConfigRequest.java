package com.tch.reportFileTransfer.request;

import java.time.LocalTime;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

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
