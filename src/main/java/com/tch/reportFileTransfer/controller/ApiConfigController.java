package com.tch.reportFileTransfer.controller;

import com.tch.reportFileTransfer.request.ApiConfigRequest;
import com.tch.reportFileTransfer.service.ApiConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/config")
public class ApiConfigController {
    @Autowired
    private ApiConfigService apiConfigService;

    @GetMapping
    public ResponseEntity<?> getAllConfig() {
        return ResponseEntity.ok(apiConfigService.getAllConfig());
    }
    @PostMapping("/update")
    public ResponseEntity<?> upsertConfig(@RequestBody ApiConfigRequest request) {
        apiConfigService.upsert(
                request.getKey(),
                request.getValue()
        );

        return ResponseEntity.ok(
                Map.of(
                        "key", request.getKey(),
                        "value", request.getValue(),
                        "message", "Config updated successfully"
                )
        );
    }
}
