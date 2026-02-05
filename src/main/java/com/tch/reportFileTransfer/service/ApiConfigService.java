package com.tch.reportFileTransfer.service;

import com.tch.reportFileTransfer.entity.AppConfigEntity;
import com.tch.reportFileTransfer.repository.AppConfigRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
//@Slf4j
public class ApiConfigService {
    @Autowired
    private AppConfigRepository repo;

    private static final Logger log = LoggerFactory.getLogger(ApiConfigService.class);

    // simple in-memory cache
    private final Map<String, String> configCache = new ConcurrentHashMap<>();

    // --------- load on startup ---------

    @PostConstruct
    public void load() {
        refresh();
    }

    // --------- refresh cache ---------

    public synchronized void refresh() {
        configCache.clear();
        repo.findAll().forEach(c -> configCache.put(c.getKey(), c.getValue()));
        log.info("Loaded {} app_config entries", configCache.size());
    }

    // --------- typed getters ---------

    public boolean getBoolean(String key, boolean defaultValue) {
        return configCache.containsKey(key)
                ? Boolean.parseBoolean(configCache.get(key))
                : defaultValue;
    }

    public int getInt(String key, int defaultValue) {
        try {
            return configCache.containsKey(key)
                    ? Integer.parseInt(configCache.get(key))
                    : defaultValue;
        } catch (Exception e) {
            log.warn("Invalid int for key {}", key);
            return defaultValue;
        }
    }

    public String getString(String key, String defaultValue) {
        return configCache.getOrDefault(key, defaultValue);
    }

    public boolean isDryRunEnabled() {
        return Boolean.parseBoolean(
                repo.findById("DRY_RUN_ENABLED")
                        .map(AppConfigEntity::getValue)
                        .orElse("false")
        );
    }

    //@Override
/*    @Transactional
    public void setDryRunEnabled(boolean enabled) {
        AppConfigEntity entity = repo.findById("DRY_RUN_ENABLED")
                .orElseGet(() -> {
                    AppConfigEntity e = new AppConfigEntity();
                    e.setKey("DRY_RUN_ENABLED");
                    e.setDescription("If true, do not copy or rename files");
                    return e;
                });

        entity.setValue(Boolean.toString(enabled));
        repo.save(entity);
    }*/

    @Transactional
    public void upsert(String key, String value) {
        AppConfigEntity entity = repo.findById(key)
                .orElseGet(() -> {
                    AppConfigEntity e = new AppConfigEntity();
                    e.setKey(key);
                    return e;
                });

        entity.setValue(value);
        repo.save(entity);
    }

    public String getValue(String key) {
        return repo.findById(key)
                .map(AppConfigEntity::getValue)
                .orElse(null);
    }

    public Map<String,String> getAllConfig() {
        Map<String,String> map = new ConcurrentHashMap<>();
        repo.findAll().forEach(c -> map.put((String)c.getKey(), (String)c.getValue()));
        return map;
    }

    public boolean isWatcherEnabled() {
        return getBoolean("watcher.enabled", true);
    }
}
