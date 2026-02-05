package com.tch.reportFileTransfer.process;

import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

public class RouteFileEvent implements Comparable<RouteFileEvent> {

    private final Path file;

    private UUID routeConfigId = null;
    private ParticipantRouteConfigEntity route = null;
    private final Instant detectedAt = Instant.now();
    private Instant scheduledAt;

    private int attempt = 1;

    public boolean isDeferred() {
        return scheduledAt != null && Instant.now().isBefore(scheduledAt);
    }

    public void deferUntil(Instant time) {
        this.scheduledAt = time;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public int getAttempt() {
        return attempt;
    }

    public void incrementAttempt() {
        this.attempt++;
    }

    public void nextAttempt() {
        this.attempt++;
    }

    public RouteFileEvent(Path file, ParticipantRouteConfigEntity route) {
        this.file = file;
        this.route = route;
        this.routeConfigId = route.getId();
    }

    /*public RouteFileEvent(Path file, UUID routeConfigId) {
        this.file = file;
        this.routeConfigId = routeConfigId;
    }*/

    public Path getFile() {
        return file;
    }

    public UUID getRouteConfigId() {
        return routeConfigId;
    }

    public ParticipantRouteConfigEntity getRoute() {
        return route;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    @Override
    public int compareTo(RouteFileEvent o) {
        int g = route.getRouteGroup()
                .compareToIgnoreCase(o.route.getRouteGroup());
        if (g != 0) return g;

        return this.route.getPriority()
                .compareTo(o.route.getPriority());

        //return detectedAt.compareTo(o.detectedAt);
    }

    public boolean isExecutableNow(Clock clock) {
        if ("IMMEDIATE".equals(route.getExecutionType())) {
            return true;
        }

        LocalTime now = LocalTime.now(clock);
        return !now.isBefore(route.getExecutionTime());
    }
}
