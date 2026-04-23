package com.tch.reportFileTransfer.process;

import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.repository.ParticipantRouteConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RouteLoader {
    private final ParticipantRouteConfigRepository routeRepo;

    @Transactional(readOnly = true)
    public ParticipantRouteConfigEntity loadWithParticipant(UUID routeId) {
        ParticipantRouteConfigEntity route = routeRepo.findById(routeId)
                .orElseThrow(() -> new IllegalStateException("Route not found: " + routeId));
        // Force initialization while session is open
        route.getParticipant().getParticipantName();
        return route;
    }
}