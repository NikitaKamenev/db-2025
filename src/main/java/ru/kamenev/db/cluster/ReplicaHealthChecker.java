package ru.kamenev.db.cluster;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.api.DatabaseRegistryService;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@ConditionalOnProperty(name = "app.cluster.role", havingValue = "master")
public class ReplicaHealthChecker {
    private static final Logger LOG = LoggerFactory.getLogger(ReplicaHealthChecker.class);
    
    private final ReplicaRegistry replicaRegistry;
    private final RestTemplate restTemplate;
    private final ClusterConfig clusterConfig;
    private final DatabaseRegistryService databaseRegistry;
    private final Set<String> previousHealthyReplicas = new HashSet<>();

    public ReplicaHealthChecker(ReplicaRegistry replicaRegistry, RestTemplate restTemplate, 
                               ClusterConfig clusterConfig, DatabaseRegistryService databaseRegistry) {
        this.replicaRegistry = replicaRegistry;
        this.restTemplate = restTemplate;
        this.clusterConfig = clusterConfig;
        this.databaseRegistry = databaseRegistry;
    }

    @Scheduled(fixedDelayString = "${app.cluster.healthCheckInterval:5000}")
    public void checkReplicasHealth() {
        if (replicaRegistry.getAllReplicas().isEmpty()) {
            return;
        }
        List<String> allReplicas = replicaRegistry.getAllReplicas();
        Set<String> currentHealthyReplicas = new HashSet<>();
        
        for (String replicaUrl : allReplicas) {
            try {
                String healthUrl = replicaUrl + "/internal/cluster/health";
                restTemplate.getForObject(healthUrl, Map.class);

                String nodeId = findNodeIdByUrl(replicaUrl);
                if (nodeId != null) {
                    replicaRegistry.updateReplicaHealth(nodeId, true);
                    currentHealthyReplicas.add(replicaUrl);
                }
            } catch (RestClientException e) {
                LOG.warn("Replica {} is unhealthy: {}", replicaUrl, e.getMessage());
                String nodeId = findNodeIdByUrl(replicaUrl);
                if (nodeId != null) {
                    replicaRegistry.updateReplicaHealth(nodeId, false);
                }
            }
        }

        if (!currentHealthyReplicas.equals(previousHealthyReplicas)) {
            LOG.info("Replica health status changed. Previous healthy: {}, Current healthy: {}", 
                previousHealthyReplicas.size(), currentHealthyReplicas.size());
            previousHealthyReplicas.clear();
            previousHealthyReplicas.addAll(currentHealthyReplicas);

            rebuildAllDatabases();
        }
    }
    
    private void rebuildAllDatabases() {
        if (databaseRegistry instanceof ru.kamenev.db.registry.DatabaseRegistry) {
            try {
                ((ru.kamenev.db.registry.DatabaseRegistry) databaseRegistry).rebuildAllStores();
            } catch (IOException e) {
                LOG.error("Failed to rebuild databases after replica health change: {}", e.getMessage(), e);
            }
        }
    }

    private String findNodeIdByUrl(String url) {
        return replicaRegistry.findNodeIdByUrl(url);
    }
}

