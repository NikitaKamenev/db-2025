package ru.kamenev.db.cluster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.UnorderedRequestExpectationManager;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.api.KeyValueStore;
import ru.kamenev.db.impl.ShardedKeyValueStore;
import ru.kamenev.db.registry.DatabaseRegistry;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

public class FullClusterIntegrationTest {
    @TempDir
    Path tempDir;

    private ClusterConfig clusterConfig;
    private ClusterService clusterService;
    private RestTemplate restTemplate;
    private ReplicaRegistry replicaRegistry;
    private MockRestServiceServer mockServer;

    @BeforeEach
    void setUp() {
        clusterConfig = new ClusterConfig();
        clusterConfig.setRole("master");
        clusterConfig.setShards(2);
        clusterConfig.setReplicasPerShard(2);
        
        restTemplate = new RestTemplate();
        mockServer = MockRestServiceServer.bindTo(restTemplate)
                .build(new UnorderedRequestExpectationManager());
        clusterService = new ClusterService(clusterConfig, restTemplate);
        replicaRegistry = new ReplicaRegistry(2, 2);
    }

    @Test
    void masterShardingAndReplicationFlow() throws IOException {
        // Регистрируем 4 реплики
        replicaRegistry.registerReplica("replica1", "http://localhost:8081");
        replicaRegistry.registerReplica("replica2", "http://localhost:8082");
        replicaRegistry.registerReplica("replica3", "http://localhost:8083");
        replicaRegistry.registerReplica("replica4", "http://localhost:8084");

        DatabaseRegistry registry = new DatabaseRegistry(
            tempDir.toString(), false, 1, 1,
            clusterService, restTemplate, replicaRegistry
        );

        registry.createDatabase("testdb", false);
        KeyValueStore store = registry.resolve("testdb").orElseThrow();

        assertNotNull(store);
        assertTrue(store instanceof ShardedKeyValueStore);

        // Настраиваем моки для реплик
        setupReplicaMocks();

        // Тестируем запись и чтение
        byte[] key1 = "key1".getBytes();
        byte[] key2 = "key2".getBytes();
        byte[] value1 = "value1".getBytes();
        byte[] value2 = "value2".getBytes();

        store.put(key1, value1);
        store.put(key2, value2);

        // Проверяем чтение
        byte[] result1 = store.get(key1);
        byte[] result2 = store.get(key2);

        assertNotNull(result1);
        assertNotNull(result2);

        try {
            store.close();
        } finally {
            registry.resolve("testdb").ifPresent(s -> {
                try {
                    s.close();
                } catch (IOException e) {
                    // Ignore
                }
            });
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
    void replicaFailureAndRecovery() throws IOException {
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
        KeyValueStore store3 = null;
        try {
            registry.createDatabase("testdb", false);
            store1 = registry.resolve("testdb").orElseThrow();

            // Помечаем по одной реплике из каждого шарда как нездоровую
            // Шард 0: replica1, replica2 -> помечаем replica1 как нездоровую
            // Шард 1: replica3, replica4 -> помечаем replica3 как нездоровую
            // Это гарантирует, что для каждого шарда останется хотя бы одна здоровая реплика
            replicaRegistry.updateReplicaHealth("replica1", false);
            replicaRegistry.updateReplicaHealth("replica3", false);

            // Перестраиваем хранилище
            registry.rebuildStore("testdb");
            store2 = registry.resolve("testdb").orElseThrow();

            assertNotNull(store2);
            assertNotSame(store1, store2);

            // Восстанавливаем реплики
            replicaRegistry.updateReplicaHealth("replica1", true);
            replicaRegistry.updateReplicaHealth("replica3", true);

            // Снова перестраиваем
            registry.rebuildStore("testdb");
            store3 = registry.resolve("testdb").orElseThrow();

            assertNotNull(store3);
            
            // Закрываем все хранилища перед завершением теста
            if (store3 != null) {
                store3.close();
            }
        } finally {
            if (store3 != null) {
                try {
                    store3.close();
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

    private void setupReplicaMocks() {
        int shards = 2;
        int replicasPerShard = 2;
        
        // Вычисляем шард для каждого ключа (как в ShardedKeyValueStore)
        byte[] key1 = "key1".getBytes();
        byte[] key2 = "key2".getBytes();
        
        int shard1 = getShardForKey(key1, shards);
        int shard2 = getShardForKey(key2, shards);
        
        // Определяем реплики для каждого шарда
        // Шард 0: replica1 (8081), replica2 (8082)
        // Шард 1: replica3 (8083), replica4 (8084)
        String[] replicaUrls = {
            "http://localhost:8081", // Шард 0, реплика 0
            "http://localhost:8082", // Шард 0, реплика 1
            "http://localhost:8083", // Шард 1, реплика 0
            "http://localhost:8084"  // Шард 1, реплика 1
        };
        
        // Настраиваем моки для PUT и GET для каждого ключа на соответствующих репликах
        setupMocksForKey("key1", "value1", shard1, replicaUrls, replicasPerShard);
        setupMocksForKey("key2", "value2", shard2, replicaUrls, replicasPerShard);
    }
    
    private int getShardForKey(byte[] key, int shards) {
        CRC32 crc32 = new CRC32();
        crc32.update(key);
        long h = crc32.getValue();
        return (int) (h % shards);
    }
    
    private void setupMocksForKey(String key, String value, int shard, String[] replicaUrls, int replicasPerShard) {
        String encodedDbId = URLEncoder.encode("testdb", StandardCharsets.UTF_8);
        String encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8);
        
        // Определяем индексы реплик для данного шарда
        int startIdx = shard * replicasPerShard;
        int endIdx = startIdx + replicasPerShard;
        
        // Настраиваем моки для всех реплик этого шарда
        // PUT запросы идут на все реплики шарда
        for (int i = startIdx; i < endIdx; i++) {
            String replicaUrl = replicaUrls[i];
            String url = replicaUrl + "/internal/db/" + encodedDbId + "/kv/" + encodedKey;
            
            // Мок для PUT - запрос идет на все реплики
            mockServer.expect(requestTo(url))
                    .andExpect(method(org.springframework.http.HttpMethod.PUT))
                    .andRespond(withSuccess());
        }
        
        // GET запросы могут идти в любом порядке, и чтение останавливается после первого успешного ответа
        // Настраиваем моки так, чтобы первая реплика всегда возвращала значение,
        // а остальные могут быть вызваны или нет
        for (int i = startIdx; i < endIdx; i++) {
            String replicaUrl = replicaUrls[i];
            String url = replicaUrl + "/internal/db/" + encodedDbId + "/kv/" + encodedKey;
            
            // Мок для GET - все реплики могут вернуть значение, но чтение остановится после первого
            mockServer.expect(requestTo(url))
                    .andExpect(method(org.springframework.http.HttpMethod.GET))
                    .andRespond(withSuccess().body(value.getBytes()));
        }
    }
}

