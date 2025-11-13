package ru.kamenev.db.cluster;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "app.cluster")
public class ClusterConfig {
    private String role = "replica"; // master or replica
    private String nodeId;
    private String masterUrl;
    private String replicaUrl;
    private List<String> replicaUrls = List.of();
    private int shards = 1;
    private int replicasPerShard = 1;
    private long healthCheckInterval = 5000;

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getNodeId() {
        return nodeId;
    }

    public void setNodeId(String nodeId) {
        this.nodeId = nodeId;
    }

    public String getMasterUrl() {
        return masterUrl;
    }

    public void setMasterUrl(String masterUrl) {
        this.masterUrl = masterUrl;
    }

    public String getReplicaUrl() {
        return replicaUrl;
    }

    public void setReplicaUrl(String replicaUrl) {
        this.replicaUrl = replicaUrl;
    }

    public List<String> getReplicaUrls() {
        return replicaUrls;
    }

    public void setReplicaUrls(List<String> replicaUrls) {
        this.replicaUrls = replicaUrls;
    }

    public int getShards() {
        return shards;
    }

    public void setShards(int shards) {
        this.shards = shards;
    }

    public int getReplicasPerShard() {
        return replicasPerShard;
    }

    public void setReplicasPerShard(int replicasPerShard) {
        this.replicasPerShard = replicasPerShard;
    }

    public boolean isMaster() {
        return "master".equalsIgnoreCase(role);
    }

    public boolean isReplica() {
        return "replica".equalsIgnoreCase(role);
    }

    public long getHealthCheckInterval() {
        return healthCheckInterval;
    }

    public void setHealthCheckInterval(long healthCheckInterval) {
        this.healthCheckInterval = healthCheckInterval;
    }
}

