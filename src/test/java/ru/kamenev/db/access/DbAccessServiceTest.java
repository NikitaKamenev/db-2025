package ru.kamenev.db.access;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.cluster.ClusterConfig;
import ru.kamenev.db.cluster.ClusterService;
import ru.kamenev.db.meta.MetaStoreService;
import ru.kamenev.db.registry.DatabaseRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class DbAccessServiceTest {
    @Test
    void grantAndCheckMaskWorks() throws Exception {
        ClusterConfig clusterConfig = mock(ClusterConfig.class);
        when(clusterConfig.isMaster()).thenReturn(false);
        when(clusterConfig.isReplica()).thenReturn(true);
        when(clusterConfig.getNodeId()).thenReturn("test");
        when(clusterConfig.getReplicaUrls()).thenReturn(java.util.List.of());
        when(clusterConfig.getShards()).thenReturn(1);
        when(clusterConfig.getReplicasPerShard()).thenReturn(1);
        
        ClusterService clusterService = new ClusterService(clusterConfig, mock(RestTemplate.class));
        RestTemplate restTemplate = mock(RestTemplate.class);
        
        DatabaseRegistry registry = new DatabaseRegistry("./target/test-dbs", false, 1, 1,
            clusterService, restTemplate, null);
        MetaStoreService meta = new MetaStoreService(registry, new com.fasterxml.jackson.databind.ObjectMapper());
        DbAccessService svc = new DbAccessService(meta);
        svc.grant("u","db", DbAccessService.PERM_READ | DbAccessService.PERM_WRITE);
        assertThat(svc.has("u","db", DbAccessService.PERM_READ)).isTrue();
        assertThat(svc.has("u","db", DbAccessService.PERM_DELETE)).isFalse();
        svc.revoke("u","db");
        assertThat(svc.has("u","db", DbAccessService.PERM_READ)).isFalse();
    }
}


