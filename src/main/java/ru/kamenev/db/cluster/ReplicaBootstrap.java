package ru.kamenev.db.cluster;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.web.ReplicaRegistrationController;

@Component
@ConditionalOnProperty(name = "app.cluster.role", havingValue = "replica")
public class ReplicaBootstrap {
    private static final Logger LOG = LoggerFactory.getLogger(ReplicaBootstrap.class);
    
    private final ClusterConfig config;
    private final RestTemplate restTemplate;
    private final String serverPort;

    public ReplicaBootstrap(ClusterConfig config, RestTemplate restTemplate,
                           @org.springframework.beans.factory.annotation.Value("${server.port:8080}") String serverPort) {
        this.config = config;
        this.restTemplate = restTemplate;
        this.serverPort = serverPort;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void registerWithMaster() {
        String masterUrl = config.getMasterUrl();
        if (masterUrl == null || masterUrl.isEmpty()) {
            LOG.warn("Master URL not configured, skipping registration");
            return;
        }

        String replicaUrl = config.getReplicaUrl();
        if (replicaUrl == null || replicaUrl.isEmpty()) {
            replicaUrl = "http://localhost:" + serverPort;
            LOG.debug("Replica URL not configured, using localhost: {}", replicaUrl);
        }
        
        String registerUrl = masterUrl + "/internal/cluster/register";
        
        ReplicaRegistrationController.RegisterReplicaRequest request = 
            new ReplicaRegistrationController.RegisterReplicaRequest(config.getNodeId(), replicaUrl);

        int maxRetries = 5;
        for (int i = 0; i < maxRetries; i++) {
            try {
                restTemplate.postForEntity(registerUrl, request, Void.class);
                LOG.info("Successfully registered with master at {}", masterUrl);
                return;
            } catch (Exception e) {
                if (i == maxRetries - 1) {
                    LOG.error("Failed to register with master at {} after {} attempts: {}", 
                        masterUrl, maxRetries, e.getMessage());
                } else {
                    LOG.warn("Failed to register with master (attempt {}/{}), retrying...", 
                        i + 1, maxRetries);
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }
    }
}

