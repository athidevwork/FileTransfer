package com.tch.reportFileTransfer.entity;

import jakarta.persistence.*;

import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "participant_route_config",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"participant_id", "config_name"}
        ))
public class ParticipantRouteConfigEntity {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id", nullable = false)
    private ParticipantEntity participant;

    @Column(nullable = false)
    private String configName; // ex: DAILY_V1, INTRADAY_V2

    @Column(name = "route_group")
    private String routeGroup; // DAILY, INTRADAY, EOD, PERF, RECON, DEFAULT

    @Column(nullable = false)
    private String priority; // lower = higher priority - 1, 2

    @Column(name = "execution_Type")
    private String executionType; // IMMEDIATE, SCHEDULED

    @Column(name = "execution_time")
    private LocalTime executionTime; // time of the run
    @Column(name = "source_directory", nullable = false)
    private String sourceDirectory;

    @Column(name = "source_file_pattern", nullable = false)
    private String sourcefilePattern;

    @Column(name = "destination_directory", nullable = false)
    private String destinationDirectory;
    @Column(name = "dest_file_pattern", nullable = true)
    private String destFilePattern;

    @Column(name = "strip_version")
    private boolean stripVersion;

    @Column(nullable = false)
    private boolean active;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public ParticipantEntity getParticipant() {
        return participant;
    }

    public void setParticipant(ParticipantEntity participant) {
        this.participant = participant;
    }

    public String getConfigName() {
        return configName;
    }

    public void setConfigName(String configName) {
        this.configName = configName;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getRouteGroup() {
        return routeGroup;
    }

    public void setRouteGroup(String routeGroup) {
        this.routeGroup = routeGroup;
    }

    public String getExecutionType() {
        return executionType;
    }

    public void setExecutionType(String executionType) {
        this.executionType = executionType;
    }

    public LocalTime getExecutionTime() {
        return executionTime;
    }

    public void setExecutionTime(LocalTime executionTime) {
        this.executionTime = executionTime;
    }

    public String getSourceDirectory() {
        return sourceDirectory;
    }

    public void setSourceDirectory(String sourceDirectory) {
        this.sourceDirectory = sourceDirectory;
    }

    public String getSourcefilePattern() {
        return sourcefilePattern;
    }

    public void setSourcefilePattern(String sourcefilePattern) {
        this.sourcefilePattern = sourcefilePattern;
    }

    public boolean isStripVersion() {
        return stripVersion;
    }

    public void setStripVersion(boolean stripVersion) {
        this.stripVersion = stripVersion;
    }

    public String getDestinationDirectory() {
        return destinationDirectory;
    }

    public void setDestinationDirectory(String destinationDirectory) {
        this.destinationDirectory = destinationDirectory;
    }

    public String getDestFilePattern() {
        return destFilePattern;
    }

    public void setDestFilePattern(String destFilePattern) {
        this.destFilePattern = destFilePattern;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /*@Override
    public String toString() {
        return "ParticipantRouteConfigEntity{" +
                "id=" + id +
                ", participant=" + participant +
                ", configName='" + configName + '\'' +
                ", routeGroup='" + routeGroup + '\'' +
                ", priority='" + priority + '\'' +
                ", executionType='" + executionType + '\'' +
                ", executionTime=" + executionTime +
                ", sourceDirectory='" + sourceDirectory + '\'' +
                ", sourcefilePattern='" + sourcefilePattern + '\'' +
                ", destinationDirectory='" + destinationDirectory + '\'' +
                ", destFilePattern='" + destFilePattern + '\'' +
                ", stripVersion=" + stripVersion +
                ", active=" + active +
                '}';
    }*/
}
