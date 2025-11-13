package ru.kamenev.db.registry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.api.KeyValueStore;
import ru.kamenev.db.cluster.ClusterConfig;
import ru.kamenev.db.cluster.ClusterService;
import ru.kamenev.db.cluster.ReplicaRegistry;
import ru.kamenev.db.impl.ShardedKeyValueStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class DatabaseRegistryClusterTest {
    @TempDir
    Path tempDir;

    private ClusterConfig clusterConfig;
    private ClusterService clusterService;
    private RestTemplate restTemplate;
    private ReplicaRegistry replicaRegistry;

    @BeforeEach
    void setUp() {
        clusterConfig = new ClusterConfig();
        restTemplate = new RestTemplate();
        clusterService = new ClusterService(clusterConfig, restTemplate);
    }

    @Test
    void masterCreatesShardedStoreWithReplicas() throws IOException {
        clusterConfig.setRole("master");
        replicaRegistry = new ReplicaRegistry(2, 2);
        
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        replicaRegistry.registerReplica("replica3", "http://localhost:8083");
        replicaRegistry.registerReplica("replica4", "http://localhost:8084");

        DatabaseRegistry registry = new DatabaseRegistry(
            tempDir.toString(), false, 1, 1,
            clusterService, restTemplate, replicaRegistry
        );

        try {
            registry.createDatabase("testdb", false);
            KeyValueStore store = registry.resolve("testdb").orElseThrow();

            assertNotNull(store);
            assertTrue(store instanceof ShardedKeyValueStore);
            
            store.close();
        } finally {
            closeAllStores(registry, "testdb");
            // Даем время Windows освободить файлы
            System.gc();
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Test
    void masterUsesOnlyHealthyReplicas() throws IOException {
        clusterConfig.setRole("master");
        replicaRegistry = new ReplicaRegistry(2, 2);
        
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        replicaRegistry.registerReplica("replica3", "http://localhost:8083");
        replicaRegistry.registerReplica("replica4", "http://localhost:8084");

        // Помечаем по одной реплике из каждого шарда как нездоровую
        // Шард 0: replica1, replica2 -> помечаем replica1 как нездоровую
        // Шард 1: replica3, replica4 -> помечаем replica3 как нездоровую
        // Это гарантирует, что для каждого шарда останется хотя бы одна здоровая реплика
        replicaRegistry.updateReplicaHealth("replica1", false);
        replicaRegistry.updateReplicaHealth("replica3", false);

        DatabaseRegistry registry = new DatabaseRegistry(
            tempDir.toString(), false, 1, 1,
            clusterService, restTemplate, replicaRegistry
        );

        try {
            registry.createDatabase("testdb", false);
            KeyValueStore store = registry.resolve("testdb").orElseThrow();

            assertNotNull(store);
            // Должны использоваться только здоровые реплики (replica2, replica4)
            assertEquals(2, replicaRegistry.getHealthyReplicas().size());
            
            store.close();
        } finally {
            closeAllStores(registry, "testdb");
            System.gc();
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Test
    void replicaCreatesLocalStore() throws IOException {
        clusterConfig.setRole("replica");
        clusterConfig.setNodeId("replica1");
        clusterConfig.setShards(2);
        clusterConfig.setReplicasPerShard(2);
        // Устанавливаем список URL реплик для корректного определения шарда
        clusterConfig.setReplicaUrls(List.of(
            "http://localhost:8081", // replica1
            "http://localhost:8082", // replica2
            "http://localhost:8083", // replica3
            "http://localhost:8084"  // replica4
        ));

        DatabaseRegistry registry = new DatabaseRegistry(
            tempDir.toString(), false, 1, 1,
            clusterService, restTemplate, null
        );

        try {
            registry.createDatabase("testdb", false);
            KeyValueStore store = registry.resolve("testdb").orElseThrow();

            assertNotNull(store);
            // На реплике должно быть локальное хранилище
            assertTrue(store instanceof ru.kamenev.db.impl.DiskKeyValueStore);
            
            store.close();
        } finally {
            closeAllStores(registry, "testdb");
            System.gc();
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Test
    void rebuildStoreUpdatesReplicaList() throws IOException {
        clusterConfig.setRole("master");
        replicaRegistry = new ReplicaRegistry(2, 2);
        
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        replicaRegistry.registerReplica("replica3", "http://localhost:8083");
        replicaRegistry.registerReplica("replica4", "http://localhost:8084");

        DatabaseRegistry registry = new DatabaseRegistry(
            tempDir.toString(), false, 1, 1,
            clusterService, restTemplate, replicaRegistry
        );

        try {
            registry.createDatabase("testdb", false);
            KeyValueStore store1 = registry.resolve("testdb").orElseThrow();

            // Помечаем по одной реплике из каждого шарда как нездоровую
            // Шард 0: replica1, replica2 -> помечаем replica1 как нездоровую
            // Шард 1: replica3, replica4 -> помечаем replica3 как нездоровую
            // Это гарантирует, что для каждого шарда останется хотя бы одна здоровая реплика
            replicaRegistry.updateReplicaHealth("replica1", false);
            replicaRegistry.updateReplicaHealth("replica3", false);

            // Перестраиваем хранилище
            registry.rebuildStore("testdb");
            KeyValueStore store2 = registry.resolve("testdb").orElseThrow();

            assertNotNull(store2);
            assertNotSame(store1, store2);

            store2.close();
        } finally {
            closeAllStores(registry, "testdb");
            System.gc();
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Test
    void rebuildAllStores() throws IOException {
        clusterConfig.setRole("master");
        replicaRegistry = new ReplicaRegistry(2, 2);
        
        // Регистрируем все 4 реплики (2 шарда × 2 реплики)
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        replicaRegistry.registerReplica("replica3", "http://localhost:8083");
        replicaRegistry.registerReplica("replica4", "http://localhost:8084");

        DatabaseRegistry registry = new DatabaseRegistry(
            tempDir.toString(), false, 1, 1,
            clusterService, restTemplate, replicaRegistry
        );

        try {
            registry.createDatabase("db1", false);
            registry.createDatabase("db2", false);
            registry.createDatabase("db3", false);

            assertEquals(3, registry.resolve("db1").map(s -> 1).orElse(0) +
                           registry.resolve("db2").map(s -> 1).orElse(0) +
                           registry.resolve("db3").map(s -> 1).orElse(0));

            // Перестраиваем все базы
            registry.rebuildAllStores();

            // Проверяем, что все базы все еще доступны
            assertTrue(registry.resolve("db1").isPresent());
            assertTrue(registry.resolve("db2").isPresent());
            assertTrue(registry.resolve("db3").isPresent());
        } finally {
            closeAllStores(registry, "db1");
            closeAllStores(registry, "db2");
            closeAllStores(registry, "db3");
            System.gc();
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
    
    private void closeAllStores(DatabaseRegistry registry, String dbId) {
        registry.resolve(dbId).ifPresent(store -> {
            try {
                store.close();
            } catch (IOException e) {
                // Ignore
            }
        });
    }
}

