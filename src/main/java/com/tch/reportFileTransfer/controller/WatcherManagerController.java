package com.tch.reportFileTransfer.controller;

import com.tch.reportFileTransfer.service.ApiConfigService;
import com.tch.reportFileTransfer.service.WatcherManager;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/watcher")
//@PreAuthorize("hasRole('ADMIN')")
public class WatcherManagerController {

    private final WatcherManager watcherManager;
    private ApiConfigService apiConfigService = new ApiConfigService();

    public WatcherManagerController(WatcherManager watcherManager) {
        this.watcherManager = watcherManager;
    }

    @PostMapping("/start")
    public void start() throws IOException {
        if (apiConfigService.isWatcherEnabled()) {
            watcherManager.start();
        }
    }

    @PostMapping("/stop")
    public void stop() throws IOException {
        watcherManager.stop();
    }

    @GetMapping("/status")
    public ResponseEntity<Boolean> status() {
        return ResponseEntity.ok(watcherManager.isRunning());
    }
}
