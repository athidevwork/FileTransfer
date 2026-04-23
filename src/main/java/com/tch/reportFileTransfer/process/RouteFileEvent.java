package com.tch.reportFileTransfer.process;

import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@RequiredArgsConstructor
@Getter
@Setter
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

    private final String participantName;
    private final String participantCode;
    private final UUID   participantId;

    public RouteFileEvent(Path file, ParticipantRouteConfigEntity route) {
        this.file            = file;
        this.route           = route;
        this.routeConfigId   = route.getId();
        // Capture while session is still open
        this.participantName = route.getParticipant().getParticipantName();
        this.participantCode = route.getParticipant().getParticipantCode();
        this.participantId   = route.getParticipant().getId();
    }

    /*public RouteFileEvent(Path file, ParticipantRouteConfigEntity route) {
        this.file = file;
        this.route = route;
        this.routeConfigId = route.getId();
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

    @Override
    public String toString() {
        return "RouteFileEvent{" +
                "file=" + file +
                ", routeConfigId=" + routeConfigId +
                ", route=" + route +
                ", detectedAt=" + detectedAt +
                ", scheduledAt=" + scheduledAt +
                ", attempt=" + attempt +
                '}';
    }
}
