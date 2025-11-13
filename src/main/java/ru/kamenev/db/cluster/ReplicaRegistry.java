package ru.kamenev.db.cluster;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "app.cluster.role", havingValue = "master")
public class ReplicaRegistry {
    private static final Logger LOG = LoggerFactory.getLogger(ReplicaRegistry.class);
    
    private final Map<String, ReplicaInfo> replicas = new ConcurrentHashMap<>();
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private final int shards;
    private final int replicasPerShard;

    public ReplicaRegistry(@org.springframework.beans.factory.annotation.Value("${app.cluster.shards:2}") int shards,
                          @org.springframework.beans.factory.annotation.Value("${app.cluster.replicasPerShard:2}") int replicasPerShard) {
        this.shards = shards;
        this.replicasPerShard = replicasPerShard;
    }

    public void registerReplica(String nodeId, String url) {
        lock.writeLock().lock();
        try {
            ReplicaInfo info = new ReplicaInfo(nodeId, url, System.currentTimeMillis(), true);
            replicas.put(nodeId, info);
            LOG.info("Registered replica: {} at {}", nodeId, url);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void updateReplicaHealth(String nodeId, boolean healthy) {
        lock.writeLock().lock();
        try {
            ReplicaInfo info = replicas.get(nodeId);
            if (info != null) {
                info.healthy = healthy;
                info.lastHealthCheck = System.currentTimeMillis();
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public List<String> getHealthyReplicas() {
        lock.readLock().lock();
        try {
            return replicas.values().stream()
                    .filter(ReplicaInfo::isHealthy)
                    .map(info -> info.url)
                    .sorted()
                    .toList();
        } finally {
            lock.readLock().unlock();
        }
    }

    public List<String> getAllReplicas() {
        lock.readLock().lock();
        try {
            return replicas.values().stream()
                    .map(info -> info.url)
                    .sorted()
                    .toList();
        } finally {
            lock.readLock().unlock();
        }
    }

    public void removeReplica(String nodeId) {
        lock.writeLock().lock();
        try {
            replicas.remove(nodeId);
            LOG.info("Removed replica: {}", nodeId);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public int getShards() {
        return shards;
    }

    public int getReplicasPerShard() {
        return replicasPerShard;
    }

    public String findNodeIdByUrl(String url) {
        lock.readLock().lock();
        try {
            return replicas.values().stream()
                    .filter(info -> info.url.equals(url))
                    .map(info -> info.nodeId)
                    .findFirst()
                    .orElse(null);
        } finally {
            lock.readLock().unlock();
        }
    }

    private static class ReplicaInfo {
        final String nodeId;
        final String url;
        long lastHealthCheck;
        boolean healthy;

        ReplicaInfo(String nodeId, String url, long lastHealthCheck, boolean healthy) {
            this.nodeId = nodeId;
            this.url = url;
            this.lastHealthCheck = lastHealthCheck;
            this.healthy = healthy;
        }

        boolean isHealthy() {
            return healthy;
        }
    }
}

