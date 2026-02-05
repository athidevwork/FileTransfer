package com.tch.reportFileTransfer.repository;

import com.tch.reportFileTransfer.entity.AppConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppConfigRepository extends JpaRepository<AppConfigEntity, String> {}