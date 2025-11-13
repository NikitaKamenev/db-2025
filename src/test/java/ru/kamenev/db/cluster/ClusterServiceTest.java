package ru.kamenev.db.cluster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ClusterServiceTest {
    private ClusterConfig config;
    private ClusterService service;
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        config = new ClusterConfig();
        restTemplate = new RestTemplate();
        service = new ClusterService(config, restTemplate);
    }

    @Test
    void isMaster() {
        config.setRole("master");
        assertTrue(service.isMaster());

        config.setRole("replica");
        assertFalse(service.isMaster());
    }

    @Test
    void getReplicaUrls() {
        config.setReplicaUrls(List.of("http://localhost:8081", "http://localhost:8082"));
        List<String> urls = service.getReplicaUrls();
        assertEquals(2, urls.size());
        assertTrue(urls.contains("http://localhost:8081"));
        assertTrue(urls.contains("http://localhost:8082"));
    }

    @Test
    void getShardsAndReplicasPerShard() {
        config.setShards(3);
        config.setReplicasPerShard(2);
        assertEquals(3, service.getShards());
        assertEquals(2, service.getReplicasPerShard());
    }

    @Test
    void getMasterUrl() {
        config.setMasterUrl("http://localhost:8080");
        assertEquals("http://localhost:8080", service.getMasterUrl());
    }

    @Test
    void getNodeId() {
        config.setNodeId("replica1");
        assertEquals("replica1", service.getNodeId());
    }
}

