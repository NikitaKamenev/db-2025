package ru.kamenev.db.cluster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ReplicaRegistryTest {
    private ReplicaRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new ReplicaRegistry(2, 2); // 2 shards, 2 replicas per shard
    }

    @Test
    void registerReplica() {
        registry.registerReplica("replica1", "http://localhost:8081");
        registry.registerReplica("replica2", "http://localhost:8082");

        List<String> allReplicas = registry.getAllReplicas();
        assertEquals(2, allReplicas.size());
        assertTrue(allReplicas.contains("http://localhost:8081"));
        assertTrue(allReplicas.contains("http://localhost:8082"));
    }

    @Test
    void getHealthyReplicas() {
        registry.registerReplica("replica1", "http://localhost:8081");
        registry.registerReplica("replica2", "http://localhost:8082");

        List<String> healthy = registry.getHealthyReplicas();
        assertEquals(2, healthy.size());

        registry.updateReplicaHealth("replica1", false);
        healthy = registry.getHealthyReplicas();
        assertEquals(1, healthy.size());
        assertTrue(healthy.contains("http://localhost:8082"));
        assertFalse(healthy.contains("http://localhost:8081"));
    }

    @Test
    void updateReplicaHealth() {
        registry.registerReplica("replica1", "http://localhost:8081");
        registry.updateReplicaHealth("replica1", false);

        List<String> healthy = registry.getHealthyReplicas();
        assertEquals(0, healthy.size());

        registry.updateReplicaHealth("replica1", true);
        healthy = registry.getHealthyReplicas();
        assertEquals(1, healthy.size());
    }

    @Test
    void removeReplica() {
        registry.registerReplica("replica1", "http://localhost:8081");
        registry.registerReplica("replica2", "http://localhost:8082");

        assertEquals(2, registry.getAllReplicas().size());

        registry.removeReplica("replica1");
        List<String> allReplicas = registry.getAllReplicas();
        assertEquals(1, allReplicas.size());
        assertTrue(allReplicas.contains("http://localhost:8082"));
    }

    @Test
    void findNodeIdByUrl() {
        registry.registerReplica("replica1", "http://localhost:8081");
        registry.registerReplica("replica2", "http://localhost:8082");

        String nodeId = registry.findNodeIdByUrl("http://localhost:8081");
        assertEquals("replica1", nodeId);

        nodeId = registry.findNodeIdByUrl("http://localhost:8082");
        assertEquals("replica2", nodeId);

        nodeId = registry.findNodeIdByUrl("http://localhost:9999");
        assertNull(nodeId);
    }

    @Test
    void getShardsAndReplicasPerShard() {
        ReplicaRegistry reg = new ReplicaRegistry(3, 4);
        assertEquals(3, reg.getShards());
        assertEquals(4, reg.getReplicasPerShard());
    }
}

