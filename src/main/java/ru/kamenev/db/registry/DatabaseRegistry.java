package ru.kamenev.db.registry;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.kamenev.db.api.KeyValueStore;
import ru.kamenev.db.impl.DiskKeyValueStore;
import ru.kamenev.db.api.DatabaseRegistryService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

@Service
public class DatabaseRegistry implements DatabaseRegistryService {
    private final Map<String, KeyValueStore> stores = new HashMap<>();
    private final Path rootDir;
    private final boolean defaultForceFsync;

    public DatabaseRegistry(@Value("${app.db.rootDir:./dbs}") String rootDirectory,
                            @Value("${app.db.defaultForceFsync:false}") boolean defaultForceFsync) throws IOException {
        this.rootDir = Path.of(rootDirectory);
        this.defaultForceFsync = defaultForceFsync;
        Files.createDirectories(rootDir);
        autodiscover();
    }

    private void autodiscover() throws IOException {
        try (Stream<Path> stream = Files.list(rootDir)) {
            stream.filter(Files::isDirectory).forEach(dir -> {
                String dbId = dir.getFileName().toString();
                try {
                    registerDiskStore(dbId, dir.toString(), defaultForceFsync);
                } catch (Exception e) {
                    System.err.println("Failed to load database " + dbId + ": " + e.getMessage());
                }
            });
        }
    }

    @Override
    public synchronized void createDatabase(String dbId, boolean forceFsync) throws IOException {
        Path dir = rootDir.resolve(dbId);
        Files.createDirectories(dir);
        registerDiskStore(dbId, dir.toString(), forceFsync);
    }

    public synchronized void registerDiskStore(String dbId, String dataDir, boolean forceFsync) throws IOException {
        if (stores.containsKey(dbId)) return;
        try {
            DiskKeyValueStore store = DiskKeyValueStore.create(dataDir, forceFsync);
            stores.put(dbId, store);
        } catch (Exception e) {
            throw new IOException("Failed to create DiskKeyValueStore for " + dbId + " in " + dataDir + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<KeyValueStore> resolve(String dbId) {
        return Optional.ofNullable(stores.get(dbId));
    }
}


