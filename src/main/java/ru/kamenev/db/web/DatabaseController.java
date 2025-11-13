package ru.kamenev.db.web;

import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import ru.kamenev.db.access.DbAccessService;
import ru.kamenev.db.api.DatabaseRegistryService;
import ru.kamenev.db.api.Permissions;

import java.io.IOException;
import java.util.Objects;

@RestController
@RequestMapping("/databases")
public class DatabaseController {
    private final DatabaseRegistryService registry;
    private final DbAccessService accessService;

    public DatabaseController(DatabaseRegistryService registry, DbAccessService accessService) {
        this.registry = registry;
        this.accessService = accessService;
    }

    public record CreateDbRequest(@NotBlank String dbId, Boolean forceFsync) {}
    public record CreateDbResponse(String dbId) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateDbResponse createDatabase(@RequestBody CreateDbRequest req, Authentication auth) throws IOException {
        boolean superAdmin = auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SUPER_ADMIN"));
        boolean canCreate = superAdmin || accessService.hasGlobal(Objects.requireNonNull(auth).getName(), Permissions.CREATE_DB);
        if (!canCreate) throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        boolean fs = req.forceFsync() != null ? req.forceFsync() : false;
        registry.createDatabase(req.dbId(), fs);
        accessService.grant(auth.getName(), req.dbId(), Permissions.fullDbAccess());
        return new CreateDbResponse(req.dbId());
    }
}


