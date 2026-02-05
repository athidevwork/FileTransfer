package com.tch.reportFileTransfer.request;

import java.util.List;

public class ParticipantCreateRequest {
    public String participantCode;
    public String name;
    public boolean active;
    public List<RouteConfigRequest> routes;

    public String getParticipantCode() {
        return participantCode;
    }

    public void setParticipantCode(String participantCode) {
        this.participantCode = participantCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<RouteConfigRequest> getRoutes() {
        return routes;
    }

    public void setRoutes(List<RouteConfigRequest> routes) {
        this.routes = routes;
    }
}