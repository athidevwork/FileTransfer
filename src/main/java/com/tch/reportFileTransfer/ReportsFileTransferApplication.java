package com.tch.reportFileTransfer;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Instant;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class ReportsFileTransferApplication {

	@Value("${spring.config.activate.on-profile:local}")
	private String configActive;

	private static final Logger logger = LoggerFactory.getLogger(ReportsFileTransferApplication.class);

	public static void main(String[] args) { SpringApplication.run(ReportsFileTransferApplication.class, args); }

	@EventListener(ApplicationReadyEvent.class)
	public void afterInit() throws Exception {
		logger.debug (ReportsFileTransferApplication.class.getName() + " started at - " + Instant.now() + ", with active config : " +  configActive);
	}

	@PreDestroy
	public void onExit() throws Exception {
		logger.debug (ReportsFileTransferApplication.class.getName() + " shutdown at - " + Instant.now() );
	}
}
