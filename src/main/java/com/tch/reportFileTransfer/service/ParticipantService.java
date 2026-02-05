package com.tch.reportFileTransfer.service;

import com.tch.reportFileTransfer.entity.ParticipantEntity;
import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.repository.ParticipantRepository;
import com.tch.reportFileTransfer.request.ParticipantCreateRequest;
import com.tch.reportFileTransfer.request.RouteConfigRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class ParticipantService {

    private final ParticipantRepository participantRepository;

    public ParticipantService(ParticipantRepository participantRepository) {
        this.participantRepository = participantRepository;
    }

    @Transactional
    public UUID createParticipant(ParticipantCreateRequest request) {

        ParticipantEntity participant = new ParticipantEntity();
        participant.setParticipantCode(request.participantCode);
        participant.setParticipantName(request.name);
        participant.setActive(request.active);

        if (request.routes != null) {
            for (RouteConfigRequest r : request.routes) {
                ParticipantRouteConfigEntity route = getParticipantRouteConfigEntity(r, participant);
                participant.getRouteConfigs().add(route);
            }
        }

        participantRepository.save(participant);
        return participant.getId();
    }

    private static ParticipantRouteConfigEntity getParticipantRouteConfigEntity(RouteConfigRequest r, ParticipantEntity participant) {
        ParticipantRouteConfigEntity route =
                new ParticipantRouteConfigEntity();

        route.setConfigName(r.configName);
        route.setSourceDirectory(r.sourceDirectory);
        route.setDestinationDirectory(r.destDirectory);
        route.setPriority(String.valueOf(r.priority));
        route.setRouteGroup(r.routeGroup);
        route.setExecutionTime(r.getExecutionTime());
        route.setExecutionType(r.getExecutionType());
        route.setActive(r.active);
        route.setParticipant(participant);
        return route;
    }

    @Transactional
    public void addRoute(UUID id, RouteConfigRequest r) {
        Optional<ParticipantEntity> participant = participantRepository.findById(id);
                ParticipantRouteConfigEntity route =
                new ParticipantRouteConfigEntity();

        route.setConfigName(r.configName);
        route.setSourceDirectory(r.sourceDirectory);
        route.setDestinationDirectory(r.destDirectory);
        route.setPriority(String.valueOf(r.priority));
        route.setRouteGroup(r.routeGroup);
        route.setActive(r.active);
        route.setParticipant(participant.get());

        participant.get().getRouteConfigs().add(route);
    }

    @Transactional
    public void updateRoute(
            UUID participantId,
            UUID routeId,
            RouteConfigRequest request
    ) {
        ParticipantEntity participant = participantRepository
                .findById(participantId)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));

        ParticipantRouteConfigEntity route = participant.getRouteConfigs().stream()
                .filter(r -> r.getId().equals(routeId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Route not found"));

        route.setConfigName(request.configName);
        route.setSourceDirectory(request.sourceDirectory);
        route.setDestinationDirectory(request.destDirectory);
        route.setPriority(String.valueOf(request.priority));
        route.setRouteGroup(request.routeGroup);
        route.setActive(request.active);
    }

    @Transactional
    public void deleteRoute(UUID participantId, UUID routeId) {

        ParticipantEntity participant = participantRepository
                .findById(participantId)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));

        boolean removed = participant.getRouteConfigs().removeIf(
                r -> r.getId().equals(routeId)
        );

        if (!removed) {
            throw new IllegalArgumentException("Route not found");
        }
    }
}
