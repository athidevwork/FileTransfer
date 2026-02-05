package com.tch.reportFileTransfer.service;

import com.tch.reportFileTransfer.entity.ParticipantEntity;
import com.tch.reportFileTransfer.repository.ParticipantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
//@RequiredArgsConstructor
public class ParticipantRunService {

    @Autowired
    private final ParticipantRepository participantRepository;
    @Autowired
    private final WatcherManager watcherManager;

    public ParticipantRunService(ParticipantRepository participantRepository, WatcherManager watcherManager) {
        this.participantRepository = participantRepository;
        this.watcherManager = watcherManager;
    }

    @Transactional
    public void runNow(String participantCode, String routeName) {

        ParticipantEntity participant = participantRepository
                .findByParticipantCodeAndActiveTrue(participantCode)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found or not active"));

        participant.getRouteConfigs().stream()
                .filter(r -> Boolean.TRUE.equals(r.isActive()))
                .filter(r -> routeName == null || Objects.equals(r.getConfigName(), routeName))
                .forEach(watcherManager::scanAndEnqueue);
    }
}
