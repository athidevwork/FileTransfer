package com.tch.reportFileTransfer.entity;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "participants")
public class ParticipantEntity {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true)
    private String participantCode;
    @Column(nullable = false, unique = true)
    private String participantName;

    @Column(nullable = false)
    private boolean active;

    @OneToMany(mappedBy = "participant",
            cascade = CascadeType.ALL,
            fetch = FetchType.EAGER,
            orphanRemoval = true)
    private List<ParticipantRouteConfigEntity> routeConfigs = new ArrayList<>();

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getParticipantCode() { return participantCode; }

    public void setParticipantCode(String participantCode) { this.participantCode = participantCode; }

    public String getParticipantName() {
        return participantName;
    }

    public void setParticipantName(String participantName) {
        this.participantName = participantName;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<ParticipantRouteConfigEntity> getRouteConfigs() {
        return routeConfigs;
    }

    public void setRouteConfigs(List<ParticipantRouteConfigEntity> routeConfigs) {
        this.routeConfigs = routeConfigs;
    }
}
