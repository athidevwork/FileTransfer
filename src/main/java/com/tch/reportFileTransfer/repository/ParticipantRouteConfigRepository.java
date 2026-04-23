package com.tch.reportFileTransfer.repository;

import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantRouteConfigRepository
        extends JpaRepository<ParticipantRouteConfigEntity, UUID> {

   /* @Query("select rc from ParticipantRouteConfigEntity rc " +
            "where rc.active = true and rc.participant.active = true")
    List<ParticipantRouteConfigEntity> findAllActive();*/
    /*@Query("select rc from ParticipantRouteConfigEntity rc " +
            "where rc.active = true and rc.participant.active = true")
    List<ParticipantRouteConfigEntity> findAllByActiveTrueAndParticipantActiveTrue();

    @Query("SELECT r FROM ParticipantRouteConfigEntity r " +
            "JOIN FETCH r.participant " +
            "WHERE r.active = true AND r.participant.active = true")
    List<ParticipantRouteConfigEntity> fetchAllActiveRoutes();*/

    @Query("SELECT r FROM ParticipantRouteConfigEntity r " +
            "JOIN FETCH r.participant " +
            "WHERE r.active = true AND r.participant.active = true")
    List<ParticipantRouteConfigEntity> fetchAllActiveRoutes();

    @Query("SELECT r FROM ParticipantRouteConfigEntity r " +
            "JOIN FETCH r.participant " +
            "WHERE r.id = :id")
    Optional<ParticipantRouteConfigEntity> findByIdFetchParticipant(@Param("id") UUID id);

    /*@Query("SELECT r FROM ParticipantRouteConfigEntity r " +
            "JOIN FETCH r.participant " +
            "WHERE r.id = :id")
    Optional<ParticipantRouteConfigEntity> findByIdFetchParticipant(@Param("id") UUID id);*/
}
