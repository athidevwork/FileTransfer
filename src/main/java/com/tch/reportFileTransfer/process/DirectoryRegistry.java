package com.tch.reportFileTransfer.process;

import com.tch.reportFileTransfer.config.DirectoryConfig;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DirectoryRegistry {

    private final Map<UUID, DirectoryConfig> directories = new ConcurrentHashMap<>();

    public Collection<DirectoryConfig> list() {
        return directories.values();
    }

    public DirectoryConfig add(Path path) {
        DirectoryConfig config = new DirectoryConfig(UUID.randomUUID(), path);
        directories.put(config.getId(), config);
        return config;
    }

    public void remove(UUID id) {
        directories.remove(id);
    }
}
