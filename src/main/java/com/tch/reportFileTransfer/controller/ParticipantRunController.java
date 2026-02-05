package com.tch.reportFileTransfer.controller;

import com.tch.reportFileTransfer.request.ParticipantRunRequest;
import com.tch.reportFileTransfer.service.ParticipantRunService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/participants")
//@RequiredArgsConstructor
public class ParticipantRunController {

    private final ParticipantRunService participantRunService;

    public ParticipantRunController(ParticipantRunService participantRunService) {
        this.participantRunService = participantRunService;
    }

    @PostMapping("/{participantCode}/run")
    public ResponseEntity<?> runParticipant(
            @PathVariable String participantCode,
            @RequestBody(required = false) ParticipantRunRequest request) {

        participantRunService.runNow(
                participantCode,
                request != null ? request.getRouteName() : null
        );

        return ResponseEntity.accepted().body(
                Map.of(
                        "participant", participantCode,
                        "route", request != null ? request.getRouteName() : "ALL",
                        "status", "QUEUED"
                )
        );
    }
}
