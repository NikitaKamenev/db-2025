package ru.kamenev.db.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.kamenev.db.api.KeyValueStore;
import ru.kamenev.db.api.DatabaseRegistryService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/internal/db/{dbId}/kv")
public class InternalKeyValueController {
    private final DatabaseRegistryService registry;

    public InternalKeyValueController(DatabaseRegistryService registry) {
        this.registry = registry;
    }

    private KeyValueStore requireStore(String dbId) {
        if (registry.resolve(dbId).isEmpty()) {
            try {
                registry.createDatabase(dbId, false);
            } catch (IOException e) {
                throw new RuntimeException("Failed to create database " + dbId, e);
            }
        }
        return registry.resolve(dbId).orElseThrow(() -> new IllegalArgumentException("Unknown dbId"));
    }

    @GetMapping(value = "/{key}")
    public ResponseEntity<byte[]> get(@PathVariable("dbId") String dbId, @PathVariable("key") String key) throws IOException {
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        byte[] val = requireStore(dbId).get(keyBytes);
        if (val == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(val);
    }

    @PutMapping(value = "/{key}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void put(@PathVariable("dbId") String dbId, @PathVariable("key") String key, @RequestBody byte[] value) throws IOException {
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        requireStore(dbId).put(keyBytes, value);
    }

    @DeleteMapping(value = "/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("dbId") String dbId, @PathVariable("key") String key) throws IOException {
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        requireStore(dbId).delete(keyBytes);
    }

    @PostMapping("/flush")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void flush(@PathVariable("dbId") String dbId) throws IOException {
        requireStore(dbId).flush();
    }

    @PostMapping("/compact")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void compact(@PathVariable("dbId") String dbId) throws IOException {
        requireStore(dbId).compact();
    }
}

