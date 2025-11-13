package ru.kamenev.db.registry;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.cluster.ClusterConfig;
import ru.kamenev.db.cluster.ClusterService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class DatabaseRegistryAutodiscoverTest {
    @Test
    void autodiscoverLoadsExistingDbDirectories() throws IOException {
        Path root = Files.createTempDirectory("dbroot");
        Files.createDirectories(root.resolve("one"));
        Files.createDirectories(root.resolve("two"));

        ClusterConfig clusterConfig = mock(ClusterConfig.class);
        when(clusterConfig.isMaster()).thenReturn(false);
        when(clusterConfig.isReplica()).thenReturn(true);
        when(clusterConfig.getNodeId()).thenReturn("test");
        when(clusterConfig.getReplicaUrls()).thenReturn(java.util.List.of());
        when(clusterConfig.getShards()).thenReturn(1);
        when(clusterConfig.getReplicasPerShard()).thenReturn(1);
        
        ClusterService clusterService = new ClusterService(clusterConfig, mock(RestTemplate.class));
        RestTemplate restTemplate = mock(RestTemplate.class);
        
        DatabaseRegistry reg = new DatabaseRegistry(root.toString(), false, 1, 1, 
            clusterService, restTemplate, null);
        assertThat(reg.resolve("one")).isPresent();
        assertThat(reg.resolve("two")).isPresent();
    }
}


