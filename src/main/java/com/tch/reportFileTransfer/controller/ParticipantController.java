package com.tch.reportFileTransfer.controller;

import com.tch.reportFileTransfer.request.ParticipantCreateRequest;
import com.tch.reportFileTransfer.request.RouteConfigRequest;
import com.tch.reportFileTransfer.service.ParticipantService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/participants")
public class ParticipantController {

    private final ParticipantService participantService;

    public ParticipantController(ParticipantService participantService) {
        this.participantService = participantService;
    }

    @PostMapping
    public ResponseEntity<UUID> createParticipant(
            @RequestBody ParticipantCreateRequest request
    ) {
        UUID id = participantService.createParticipant(request);
        return ResponseEntity.ok(id);
    }

    @PostMapping("/{id}/routes")
    public ResponseEntity<Void> addRoute(
            @PathVariable UUID id,
            @RequestBody RouteConfigRequest request
    ) {
        participantService.addRoute(id, request);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/{participantId}/routes/{routeId}")
    public ResponseEntity<Void> updateRoute(
            @PathVariable UUID participantId,
            @PathVariable UUID routeId,
            @RequestBody RouteConfigRequest request
    ) {
        participantService.updateRoute(participantId, routeId, request);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{participantId}/routes/{routeId}")
    public ResponseEntity<Void> deleteRoute(
            @PathVariable UUID participantId,
            @PathVariable UUID routeId
    ) {
        participantService.deleteRoute(participantId, routeId);
        return ResponseEntity.noContent().build();
    }
}