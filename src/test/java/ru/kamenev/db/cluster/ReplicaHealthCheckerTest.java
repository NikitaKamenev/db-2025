package ru.kamenev.db.cluster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.cluster.ClusterService;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

public class ReplicaHealthCheckerTest {
    private ReplicaRegistry replicaRegistry;
    private RestTemplate restTemplate;
    private MockRestServiceServer mockServer;
    private ClusterConfig clusterConfig;
    private ClusterService clusterService;
    private ReplicaHealthChecker healthChecker;

    @BeforeEach
    void setUp() {
        replicaRegistry = new ReplicaRegistry(2, 2);
        restTemplate = new RestTemplate();
        mockServer = MockRestServiceServer.createServer(restTemplate);
        clusterConfig = new ClusterConfig();
        clusterService = new ClusterService(clusterConfig, restTemplate);
    }

    @Test
    void checkHealthyReplica() {
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        
        ru.kamenev.db.api.DatabaseRegistryService mockRegistry = 
            org.mockito.Mockito.mock(ru.kamenev.db.api.DatabaseRegistryService.class);
        healthChecker = new ReplicaHealthChecker(replicaRegistry, restTemplate, clusterConfig, mockRegistry);
        
        mockServer.expect(requestTo("http://localhost:8081/internal/cluster/health"))
                .andRespond(withSuccess()
                        .body("{\"status\":\"ok\"}")
                        .contentType(MediaType.APPLICATION_JSON));

        healthChecker.checkReplicasHealth();
        
        mockServer.verify();
        assertTrue(replicaRegistry.getHealthyReplicas().contains("http://localhost:8081"));
    }

    @Test
    void checkUnhealthyReplica() {
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        
        ru.kamenev.db.api.DatabaseRegistryService mockRegistry = 
            org.mockito.Mockito.mock(ru.kamenev.db.api.DatabaseRegistryService.class);
        healthChecker = new ReplicaHealthChecker(replicaRegistry, restTemplate, clusterConfig, mockRegistry);
        
        mockServer.expect(requestTo("http://localhost:8081/internal/cluster/health"))
                .andRespond(withServerError());

        healthChecker.checkReplicasHealth();
        
        mockServer.verify();
        assertFalse(replicaRegistry.getHealthyReplicas().contains("http://localhost:8081"));
    }

    @Test
    void checkMultipleReplicas() {
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        replicaRegistry.registerReplica("replica3", "http://localhost:8083");
        
        ru.kamenev.db.api.DatabaseRegistryService mockRegistry = 
            org.mockito.Mockito.mock(ru.kamenev.db.api.DatabaseRegistryService.class);
        healthChecker = new ReplicaHealthChecker(replicaRegistry, restTemplate, clusterConfig, mockRegistry);
        
        mockServer.expect(requestTo("http://localhost:8081/internal/cluster/health"))
                .andRespond(withSuccess()
                        .body("{\"status\":\"ok\"}")
                        .contentType(MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo("http://localhost:8082/internal/cluster/health"))
                .andRespond(withSuccess()
                        .body("{\"status\":\"ok\"}")
                        .contentType(MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo("http://localhost:8083/internal/cluster/health"))
                .andRespond(withServerError());

        healthChecker.checkReplicasHealth();
        
        mockServer.verify();
        assertEquals(2, replicaRegistry.getHealthyReplicas().size());
        assertTrue(replicaRegistry.getHealthyReplicas().contains("http://localhost:8081"));
        assertTrue(replicaRegistry.getHealthyReplicas().contains("http://localhost:8082"));
        assertFalse(replicaRegistry.getHealthyReplicas().contains("http://localhost:8083"));
    }

    @Test
    void rebuildDatabasesOnHealthChange() throws Exception {
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        
        // Используем реальный DatabaseRegistry для проверки перестройки
        java.nio.file.Path tempDir = java.nio.file.Files.createTempDirectory("test-db");
        ru.kamenev.db.registry.DatabaseRegistry realRegistry = 
            new ru.kamenev.db.registry.DatabaseRegistry(
                tempDir.toString(),
                false, 1, 1,
                clusterService, restTemplate, replicaRegistry
            );
        
        realRegistry.createDatabase("testdb", false);
        
        ReplicaHealthChecker checker = new ReplicaHealthChecker(
            replicaRegistry, restTemplate, clusterConfig, realRegistry
        );
        
        mockServer.expect(requestTo("http://localhost:8081/internal/cluster/health"))
                .andRespond(withSuccess()
                        .body("{\"status\":\"ok\"}")
                        .contentType(MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo("http://localhost:8082/internal/cluster/health"))
                .andRespond(withSuccess()
                        .body("{\"status\":\"ok\"}")
                        .contentType(MediaType.APPLICATION_JSON));

        // Первая проверка - все реплики здоровы
        checker.checkReplicasHealth();
        mockServer.verify();
        mockServer.reset();

        // Вторая проверка - одна реплика отказывает
        mockServer.expect(requestTo("http://localhost:8081/internal/cluster/health"))
                .andRespond(withSuccess()
                        .body("{\"status\":\"ok\"}")
                        .contentType(MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo("http://localhost:8082/internal/cluster/health"))
                .andRespond(withServerError());

        checker.checkReplicasHealth();
        
        mockServer.verify();
        
        // Проверяем, что база все еще доступна после перестройки
        assertTrue(realRegistry.resolve("testdb").isPresent());

        try {
            realRegistry.resolve("testdb").ifPresent(store -> {
                try {
                    store.close();
                } catch (IOException e) {
                    // Ignore
                }
            });
        } finally {
            try {
                java.nio.file.Files.walk(tempDir)
                    .sorted(java.util.Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            java.nio.file.Files.delete(path);
                        } catch (IOException e) {
                            // Ignore
                        }
                    });
            } catch (IOException e) {
                // Ignore
            }
        }
    }
}

