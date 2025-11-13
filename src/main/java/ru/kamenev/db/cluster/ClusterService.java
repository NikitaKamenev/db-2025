package ru.kamenev.db.cluster;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

@Service
public class ClusterService {
    private final ClusterConfig config;
    private final RestTemplate restTemplate;

    public ClusterService(ClusterConfig config, RestTemplate restTemplate) {
        this.config = config;
        this.restTemplate = restTemplate;
    }

    public boolean isMaster() {
        return config.isMaster();
    }

    public List<String> getReplicaUrls() {
        return new ArrayList<>(config.getReplicaUrls());
    }

    public int getShards() {
        return config.getShards();
    }

    public int getReplicasPerShard() {
        return config.getReplicasPerShard();
    }

    public String getMasterUrl() {
        return config.getMasterUrl();
    }

    public String getNodeId() {
        return config.getNodeId();
    }

    public RestTemplate getRestTemplate() {
        return restTemplate;
    }
}

