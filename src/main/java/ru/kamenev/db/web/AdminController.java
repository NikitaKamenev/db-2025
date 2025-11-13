package ru.kamenev.db.web;

import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.kamenev.db.api.AccessService;
import ru.kamenev.db.api.DatabaseRegistryService;
import ru.kamenev.db.api.UserService;

import java.io.IOException;

@RestController
@RequestMapping("/admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminController {
    private final UserService users;
    private final AccessService accessService;
    private final DatabaseRegistryService registry;

    public AdminController(UserService users, AccessService accessService, DatabaseRegistryService registry) {
        this.users = users;
        this.accessService = accessService;
        this.registry = registry;
    }

    public record CreateUserRequest(@NotBlank String username, @NotBlank String password) {}

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public void createUser(@RequestBody CreateUserRequest req) {
        users.createUser(req.username(), req.password());
    }

    public record ToggleUserRequest(@NotBlank String username, boolean active) {}

    @PostMapping("/users/toggle")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void toggleUser(@RequestBody ToggleUserRequest req) {
        users.setActive(req.username(), req.active());
    }

    public record CreateDbRequest(@NotBlank String dbId, Boolean forceFsync) {}

    @PostMapping("/databases")
    @ResponseStatus(HttpStatus.CREATED)
    public void createDatabase(@RequestBody CreateDbRequest req) throws IOException {
        boolean fs = req.forceFsync() != null ? req.forceFsync() : false;
        registry.createDatabase(req.dbId(), fs);
    }

    public record GrantRequest(@NotBlank String username, int permissionsMask) {}

    @PostMapping("/databases/{dbId}/access")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void grant(@PathVariable("dbId") String dbId, @RequestBody GrantRequest req) {
        accessService.grant(req.username(), dbId, req.permissionsMask());
    }

    @PostMapping("/access/global")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void grantGlobal(@RequestBody GrantRequest req) {
        accessService.grant(req.username(), "_global", req.permissionsMask());
    }

    @DeleteMapping("/databases/{dbId}/access/{username}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable("dbId") String dbId, @PathVariable("username") String username) {
        accessService.revoke(username, dbId);
    }
}


