package com.tch.reportFileTransfer.repository;

import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ParticipantRouteConfigRepository
        extends JpaRepository<ParticipantRouteConfigEntity, UUID> {

   /* @Query("select rc from ParticipantRouteConfigEntity rc " +
            "where rc.active = true and rc.participant.active = true")
    List<ParticipantRouteConfigEntity> findAllActive();*/
    @Query("select rc from ParticipantRouteConfigEntity rc " +
            "where rc.active = true and rc.participant.active = true")
    List<ParticipantRouteConfigEntity> findAllByActiveTrueAndParticipantActiveTrue();
}
