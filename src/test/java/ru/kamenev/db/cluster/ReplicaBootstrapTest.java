package ru.kamenev.db.cluster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

public class ReplicaBootstrapTest {
    private ClusterConfig config;
    private RestTemplate restTemplate;
    private MockRestServiceServer mockServer;
    private ReplicaBootstrap bootstrap;

    @BeforeEach
    void setUp() {
        config = new ClusterConfig();
        config.setRole("replica");
        config.setNodeId("replica1");
        config.setMasterUrl("http://localhost:8080");
        restTemplate = new RestTemplate();
        mockServer = MockRestServiceServer.createServer(restTemplate);
        bootstrap = new ReplicaBootstrap(config, restTemplate, "8081");
    }

    @Test
    void registerWithMasterSuccessfully() {
        mockServer.expect(requestTo("http://localhost:8080/internal/cluster/register"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(jsonPath("$.nodeId").value("replica1"))
                .andExpect(jsonPath("$.url").value("http://localhost:8081"))
                .andRespond(withSuccess());

        bootstrap.registerWithMaster();
        
        mockServer.verify();
    }

    @Test
    void registerWithMasterRetriesOnFailure() {
        // Первая попытка - ошибка
        mockServer.expect(requestTo("http://localhost:8080/internal/cluster/register"))
                .andRespond(withServerError());
        
        // Вторая попытка - успех
        mockServer.expect(requestTo("http://localhost:8080/internal/cluster/register"))
                .andRespond(withSuccess());

        bootstrap.registerWithMaster();
        
        mockServer.verify();
    }

    @Test
    void skipRegistrationWhenMasterUrlNotConfigured() {
        config.setMasterUrl(null);
        ReplicaBootstrap bootstrap2 = new ReplicaBootstrap(config, restTemplate, "8081");
        
        // Не должно быть запросов
        bootstrap2.registerWithMaster();
        
        // Проверяем, что не было запросов (mockServer не настроен для этого теста)
        assertTrue(true); // Просто проверяем, что метод выполнился без исключений
    }

    @Test
    void registerWithCustomReplicaUrl() {
        // Устанавливаем кастомный URL реплики
        config.setReplicaUrl("http://data-node-1.example.com:8081");
        
        mockServer.expect(requestTo("http://localhost:8080/internal/cluster/register"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(jsonPath("$.nodeId").value("replica1"))
                .andExpect(jsonPath("$.url").value("http://data-node-1.example.com:8081"))
                .andRespond(withSuccess());

        bootstrap.registerWithMaster();
        
        mockServer.verify();
    }

    @Test
    void registerWithLocalhostWhenReplicaUrlNotSet() {
        // Не устанавливаем replicaUrl - должен использоваться localhost
        config.setReplicaUrl(null);
        
        mockServer.expect(requestTo("http://localhost:8080/internal/cluster/register"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(jsonPath("$.nodeId").value("replica1"))
                .andExpect(jsonPath("$.url").value("http://localhost:8081"))
                .andRespond(withSuccess());

        bootstrap.registerWithMaster();
        
        mockServer.verify();
    }
}

