package com.tch.reportFileTransfer.repository;

import com.tch.reportFileTransfer.entity.ParticipantEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantRepository extends JpaRepository<ParticipantEntity, UUID>  {
    Optional<ParticipantEntity> findByParticipantCodeAndActiveTrue(String participantCode);

    @Query("select p from ParticipantEntity p where p.active = true")
    List<ParticipantEntity> findAllActive();

    List<ParticipantEntity> findByActiveTrue();
}
