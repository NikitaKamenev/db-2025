package ru.kamenev.db.meta;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.kamenev.db.api.DatabaseRegistryService;
import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Service
public class MetaStoreService {
    private static final Logger LOG = LoggerFactory.getLogger(MetaStoreService.class);
    public static final String META_DB_ID = "meta";

    private final DatabaseRegistryService registry;
    private final ObjectMapper objectMapper;

    public MetaStoreService(DatabaseRegistryService registry, ObjectMapper objectMapper) {
        this.registry = registry;
        this.objectMapper = objectMapper;
        ensureMetaDb();
    }

    private void ensureMetaDb() {
        try {
            if (registry.resolve(META_DB_ID).isEmpty()) {
                registry.createDatabase(META_DB_ID, false);
                LOG.info("Created meta database '{}'", META_DB_ID);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to create meta database", e);
        }
    }

    private KeyValueStore store() {
        KeyValueStore s = registry.resolve(META_DB_ID).orElse(null);
        if (s == null) throw new IllegalStateException("Meta DB not available");
        return s;
    }

    public void putBytes(String key, byte[] value) {
        try {
            byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
            store().put(keyBytes, value);
            store().flush();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public byte[] getBytes(String key) {
        try {
            byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
            return store().get(keyBytes);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void putJson(String key, Object value) {
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(value);
            putBytes(key, bytes);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public <T> T getJson(String key, Class<T> clazz) {
        try {
            byte[] bytes = getBytes(key);
            if (bytes == null) return null;
            return objectMapper.readValue(bytes, clazz);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public void putString(String key, String value) {
        putBytes(key, value.getBytes(StandardCharsets.UTF_8));
    }

    public String getString(String key) {
        byte[] b = getBytes(key);
        if (b == null) return null;
        return new String(b, StandardCharsets.UTF_8);
    }
}


