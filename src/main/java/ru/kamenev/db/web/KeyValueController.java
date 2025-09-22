package ru.kamenev.db.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import ru.kamenev.db.api.KeyValueStore;
import ru.kamenev.db.access.DbAccessService;
import ru.kamenev.db.api.DatabaseRegistryService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/db/{dbId}/kv")
public class KeyValueController {
    private final DatabaseRegistryService registry;
    private final DbAccessService accessService;

    public KeyValueController(DatabaseRegistryService registry, DbAccessService accessService) {
        this.registry = registry;
        this.accessService = accessService;
    }

    private KeyValueStore requireStore(String dbId) {
        return registry.resolve(dbId).orElseThrow(() -> new IllegalArgumentException("Unknown dbId"));
    }

    private boolean hasRoleSuperAdmin(Authentication auth) {
        if (auth == null) return false;
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }

    private void requirePermission(String username, String dbId, int perm, boolean isSuperAdmin) {
        if (isSuperAdmin) return;
        if (!accessService.has(username, dbId, perm)) throw new org.springframework.security.access.AccessDeniedException("Forbidden");
    }

    @GetMapping(value = "/{key}")
    public ResponseEntity<byte[]> get(@PathVariable("dbId") String dbId, @PathVariable("key") String key, Authentication auth) throws IOException {
        boolean superAdmin = hasRoleSuperAdmin(auth);
        requirePermission(auth.getName(), dbId, DbAccessService.PERM_READ, superAdmin);
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        byte[] val = requireStore(dbId).get(keyBytes);
        if (val == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(val);
    }

    @PutMapping(value = "/{key}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void put(@PathVariable("dbId") String dbId, @PathVariable("key") String key, @RequestBody byte[] value, Authentication auth) throws IOException {
        boolean superAdmin = hasRoleSuperAdmin(auth);
        requirePermission(auth.getName(), dbId, DbAccessService.PERM_WRITE, superAdmin);
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        requireStore(dbId).put(keyBytes, value);
    }

    @DeleteMapping(value = "/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("dbId") String dbId, @PathVariable("key") String key, Authentication auth) throws IOException {
        boolean superAdmin = hasRoleSuperAdmin(auth);
        requirePermission(auth.getName(), dbId, DbAccessService.PERM_DELETE, superAdmin);
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        requireStore(dbId).delete(keyBytes);
    }

    @PostMapping("/flush")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void flush(@PathVariable("dbId") String dbId, Authentication auth) throws IOException {
        boolean superAdmin = hasRoleSuperAdmin(auth);
        requirePermission(auth.getName(), dbId, DbAccessService.PERM_ADMIN, superAdmin);
        requireStore(dbId).flush();
    }

    @PostMapping("/compact")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void compact(@PathVariable("dbId") String dbId, Authentication auth) throws IOException {
        boolean superAdmin = hasRoleSuperAdmin(auth);
        requirePermission(auth.getName(), dbId, DbAccessService.PERM_ADMIN, superAdmin);
        requireStore(dbId).compact();
    }
}