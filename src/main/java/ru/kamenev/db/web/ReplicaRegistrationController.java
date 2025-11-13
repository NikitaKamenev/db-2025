package ru.kamenev.db.web;

import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ru.kamenev.db.cluster.ReplicaRegistry;

@RestController
@RequestMapping("/internal/cluster")
public class ReplicaRegistrationController {
    private final ReplicaRegistry replicaRegistry;

    public ReplicaRegistrationController(ReplicaRegistry replicaRegistry) {
        this.replicaRegistry = replicaRegistry;
    }

    public record RegisterReplicaRequest(@NotBlank String nodeId, @NotBlank String url) {}

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerReplica(@RequestBody RegisterReplicaRequest request) {
        replicaRegistry.registerReplica(request.nodeId(), request.url());
    }

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("ok");
    }

    public record HealthResponse(String status) {}
}

