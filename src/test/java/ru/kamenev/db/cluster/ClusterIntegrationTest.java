package ru.kamenev.db.cluster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.api.KeyValueStore;
import ru.kamenev.db.impl.DiskKeyValueStore;
import ru.kamenev.db.impl.ReplicatedKeyValueStore;
import ru.kamenev.db.impl.RemoteKeyValueStore;
import ru.kamenev.db.impl.ShardedKeyValueStore;
import ru.kamenev.db.registry.DatabaseRegistry;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ClusterIntegrationTest {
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
        replicaRegistry = new ReplicaRegistry(2, 2);
    }

    @Test
    void masterCreatesShardedStoreWithRemoteReplicas() throws IOException {
        clusterConfig.setRole("master");
        clusterConfig.setShards(2);
        clusterConfig.setReplicasPerShard(2);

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
            registry.resolve("testdb").ifPresent(store -> {
                try {
                    store.close();
                } catch (IOException e) {
                    // Ignore
                }
            });
        }
    }

    @Test
    void replicaCreatesLocalStoreForShard() throws IOException {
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
            assertTrue(store instanceof DiskKeyValueStore);
            
            store.close();
        } finally {
            // Закрываем все хранилища
            registry.resolve("testdb").ifPresent(store -> {
                try {
                    store.close();
                } catch (IOException e) {
                    // Ignore
                }
            });
        }
    }

    @Test
    void masterRebuildsStoreWhenReplicaHealthChanges() throws IOException {
        clusterConfig.setRole("master");
        clusterConfig.setShards(2);
        clusterConfig.setReplicasPerShard(2);

        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        replicaRegistry.registerReplica("replica3", "http://localhost:8083");
        replicaRegistry.registerReplica("replica4", "http://localhost:8084");

        DatabaseRegistry registry = new DatabaseRegistry(
            tempDir.toString(), false, 1, 1,
            clusterService, restTemplate, replicaRegistry
        );

        KeyValueStore store1 = null;
        KeyValueStore store2 = null;
        try {
            registry.createDatabase("testdb", false);
            store1 = registry.resolve("testdb").orElseThrow();

            // Помечаем по одной реплике из каждого шарда как нездоровую
            // Шард 0: replica1, replica2 -> помечаем replica1 как нездоровую
            // Шард 1: replica3, replica4 -> помечаем replica3 как нездоровую
            // Это гарантирует, что для каждого шарда останется хотя бы одна здоровая реплика
            replicaRegistry.updateReplicaHealth("replica1", false);
            replicaRegistry.updateReplicaHealth("replica3", false);

            // Перестраиваем хранилище (store1 уже закрыт внутри rebuildStore)
            registry.rebuildStore("testdb");
            store2 = registry.resolve("testdb").orElseThrow();

            assertNotNull(store2);
            assertNotSame(store1, store2);
            
            // Закрываем новое хранилище перед завершением теста
            store2.close();
            store2 = null; // Помечаем как закрытое
        } catch (Exception e) {
            if (store2 != null) {
                try {
                    store2.close();
                } catch (IOException ex) {
                    // Ignore
                }
            }
            throw e;
        } finally {
            if (store2 != null) {
                try {
                    store2.close();
                } catch (IOException e) {
                    // Ignore
                }
            }
            registry.resolve("testdb").ifPresent(store -> {
                try {
                    store.close();
                } catch (IOException e) {
                    // Ignore - может быть уже закрыто
                }
            });
            System.gc();
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Test
    void shardingDistributesKeysCorrectly() throws IOException {
        KeyValueStore shard0 = DiskKeyValueStore.create(tempDir.resolve("shard0").toString(), false);
        KeyValueStore shard1 = DiskKeyValueStore.create(tempDir.resolve("shard1").toString(), false);

        ShardedKeyValueStore sharded = new ShardedKeyValueStore(List.of(shard0, shard1));

        byte[] key1 = "key1".getBytes();
        byte[] key2 = "key2".getBytes();
        byte[] value1 = "value1".getBytes();
        byte[] value2 = "value2".getBytes();

        sharded.put(key1, value1);
        sharded.put(key2, value2);

        // Проверяем, что ключи распределены по разным шардам
        boolean key1InShard0 = shard0.get(key1) != null;
        boolean key1InShard1 = shard1.get(key1) != null;
        boolean key2InShard0 = shard0.get(key2) != null;
        boolean key2InShard1 = shard1.get(key2) != null;

        assertEquals(1, (key1InShard0 ? 1 : 0) + (key1InShard1 ? 1 : 0));
        assertEquals(1, (key2InShard0 ? 1 : 0) + (key2InShard1 ? 1 : 0));

        // Проверяем, что можем прочитать через шардированное хранилище
        assertArrayEquals(value1, sharded.get(key1));
        assertArrayEquals(value2, sharded.get(key2));

        sharded.close();
    }

    @Test
    void replicationWritesToAllReplicas() throws IOException {
        KeyValueStore rep0 = DiskKeyValueStore.create(tempDir.resolve("rep0").toString(), false);
        KeyValueStore rep1 = DiskKeyValueStore.create(tempDir.resolve("rep1").toString(), false);
        KeyValueStore rep2 = DiskKeyValueStore.create(tempDir.resolve("rep2").toString(), false);

        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(rep0, rep1, rep2));

        byte[] key = "test-key".getBytes();
        byte[] value = "test-value".getBytes();

        replicated.put(key, value);

        // Проверяем, что значение записано во все реплики
        assertArrayEquals(value, rep0.get(key));
        assertArrayEquals(value, rep1.get(key));
        assertArrayEquals(value, rep2.get(key));

        replicated.close();
    }

    @Test
    void replicationReadsFromFirstAvailable() throws IOException {
        KeyValueStore rep0 = DiskKeyValueStore.create(tempDir.resolve("rep0").toString(), false);
        KeyValueStore rep1 = DiskKeyValueStore.create(tempDir.resolve("rep1").toString(), false);

        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(rep0, rep1));

        byte[] key = "test-key".getBytes();
        byte[] value = "test-value".getBytes();

        // Записываем только в первую реплику
        rep0.put(key, value);

        // Читаем через реплицированное хранилище
        byte[] result = replicated.get(key);
        assertArrayEquals(value, result);

        replicated.close();
    }
}

