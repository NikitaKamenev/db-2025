package ru.kamenev.db.api;

import java.io.IOException;
import java.util.Optional;

public interface DatabaseRegistryService {
    void createDatabase(String dbId, boolean forceFsync) throws IOException;
    Optional<KeyValueStore> resolve(String dbId);
}


