package ru.kamenev.db.registry;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.api.KeyValueStore;
import ru.kamenev.db.cluster.ClusterService;
import ru.kamenev.db.cluster.ReplicaRegistry;
import ru.kamenev.db.impl.DiskKeyValueStore;
import ru.kamenev.db.impl.RemoteKeyValueStore;
import ru.kamenev.db.impl.ReplicatedKeyValueStore;
import ru.kamenev.db.impl.ShardedKeyValueStore;
import ru.kamenev.db.api.DatabaseRegistryService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

@Service
public class DatabaseRegistry implements DatabaseRegistryService {
    private final Map<String, KeyValueStore> stores = new HashMap<>();
    private final Path rootDir;
    private final boolean defaultForceFsync;
    private final int defaultShards;
    private final int defaultReplicas;
    private final ClusterService clusterService;
    private final RestTemplate restTemplate;
    private final ReplicaRegistry replicaRegistry;

    public DatabaseRegistry(@Value("${app.db.rootDir:./dbs}") String rootDirectory,
                            @Value("${app.db.defaultForceFsync:false}") boolean defaultForceFsync,
                            @Value("${app.db.shards:1}") int defaultShards,
                            @Value("${app.db.replicas:1}") int defaultReplicas,
                            ClusterService clusterService,
                            RestTemplate restTemplate,
                            @org.springframework.beans.factory.annotation.Autowired(required = false) ReplicaRegistry replicaRegistry) throws IOException {
        this.rootDir = Path.of(rootDirectory);
        this.defaultForceFsync = defaultForceFsync;
        this.defaultShards = Math.max(1, defaultShards);
        this.defaultReplicas = Math.max(1, defaultReplicas);
        this.clusterService = clusterService;
        this.restTemplate = restTemplate;
        this.replicaRegistry = replicaRegistry;
        Files.createDirectories(rootDir);
        autodiscover();
    }

    private void autodiscover() throws IOException {
        try (Stream<Path> stream = Files.list(rootDir)) {
            stream.filter(Files::isDirectory).forEach(dir -> {
                String dbId = dir.getFileName().toString();
                try {
                    registerStoreAuto(dbId, dir);
                } catch (Exception e) {
                    System.err.println("Failed to load database " + dbId + ": " + e.getMessage());
                }
            });
        }
    }

    @Override
    public synchronized void createDatabase(String dbId, boolean forceFsync) throws IOException {
        Path dir = rootDir.resolve(dbId);
        Files.createDirectories(dir);
        
        if (clusterService.isMaster()) {
            KeyValueStore composite = buildMasterStore(dbId, dir, forceFsync);
            stores.put(dbId, composite);
        } else {
            int shardIndex = getShardIndexForReplica();
            Path shardDir = dir.resolve("shard-" + shardIndex);
            Files.createDirectories(shardDir);
            registerDiskStore(dbId, shardDir.toString(), forceFsync);
        }
    }
    
    private int getShardIndexForReplica() {
        String nodeId = clusterService.getNodeId();
        List<String> replicaUrls;
        int shards;
        int replicasPerShard;

        if (replicaRegistry != null) {
            replicaUrls = replicaRegistry.getAllReplicas();
            shards = replicaRegistry.getShards();
            replicasPerShard = replicaRegistry.getReplicasPerShard();
        } else {
            replicaUrls = clusterService.getReplicaUrls();
            shards = clusterService.getShards();
            replicasPerShard = clusterService.getReplicasPerShard();

            if (shards <= 0) {
                shards = defaultShards;
            }
            if (replicasPerShard <= 0) {
                replicasPerShard = defaultReplicas;
            }
        }

        int replicaIndex = -1;
        if (nodeId != null) {
            // Пытаемся найти по номеру в nodeId
            if (nodeId.matches(".*\\d+")) {
                try {
                    String numStr = nodeId.replaceAll("\\D", "");
                    int nodeNum = Integer.parseInt(numStr);
                    replicaIndex = nodeNum - 1;
                } catch (NumberFormatException e) {
                    // Fallback
                }
            }

            if (replicaIndex == -1 || replicaIndex < 0 || replicaIndex >= replicaUrls.size()) {
                for (int i = 0; i < replicaUrls.size(); i++) {
                    String url = replicaUrls.get(i);
                    if (url.contains(nodeId) || (nodeId.contains(String.valueOf(i + 1)) && url.contains(":" + (8081 + i)))) {
                        replicaIndex = i;
                        break;
                    }
                }
            }
        }
        
        if (replicaIndex < 0 || (replicaUrls.size() > 0 && replicaIndex >= replicaUrls.size())) {
            replicaIndex = 0;
        }
        
        // Вычисляем шард: replicaIndex / replicasPerShard
        return (replicaIndex / replicasPerShard) % shards;
    }
    
    private KeyValueStore buildMasterStore(String dbId, Path baseDir, boolean forceFsync) throws IOException {
        int shardsCount;
        int replicasPerShard;
        List<String> replicaUrls;
        
        if (replicaRegistry != null) {
            shardsCount = replicaRegistry.getShards();
            replicasPerShard = replicaRegistry.getReplicasPerShard();
            replicaUrls = replicaRegistry.getHealthyReplicas();
        } else {
            shardsCount = clusterService.getShards() > 0 ? clusterService.getShards() : defaultShards;
            replicasPerShard = clusterService.getReplicasPerShard() > 0 ? clusterService.getReplicasPerShard() : defaultReplicas;
            replicaUrls = clusterService.getReplicaUrls();
            
            if (replicaUrls.isEmpty()) {
                LOG.warn("No replicas configured for database {}, using local composite store with {} shards and {} replicas per shard", 
                        dbId, shardsCount, replicasPerShard);
                return buildCompositeStore(baseDir, shardsCount, replicasPerShard, forceFsync);
            }
        }
        
        if (replicaUrls.isEmpty()) {
            LOG.warn("No healthy replicas available for database {}, using local composite store with {} shards and {} replicas per shard", 
                    dbId, shardsCount, replicasPerShard);
            return buildCompositeStore(baseDir, shardsCount, replicasPerShard, forceFsync);
        }
        
        List<KeyValueStore> shardStores = new ArrayList<>(shardsCount);
        for (int s = 0; s < shardsCount; s++) {
            Path shardDir = baseDir.resolve("shard-" + s);
            Files.createDirectories(shardDir);
            
            List<KeyValueStore> replicas = new ArrayList<>();
            
            // Распределяем реплики по шардам
            // Для шарда s используем реплики с индексами: s * replicasPerShard до (s + 1) * replicasPerShard
            int startIdx = s * replicasPerShard;
            int endIdx = Math.min(startIdx + replicasPerShard, replicaUrls.size());
            
            for (int r = startIdx; r < endIdx; r++) {
                String replicaUrl = replicaUrls.get(r);
                replicas.add(new RemoteKeyValueStore(replicaUrl, dbId, restTemplate));
            }
            
            if (replicas.isEmpty()) {
                LOG.warn("No replicas available for shard {} of database {}, using local storage", s, dbId);
                replicas.add(DiskKeyValueStore.create(shardDir.toString(), forceFsync));
            } else if (replicas.size() == 1) {
                shardStores.add(replicas.get(0));
            } else {
                shardStores.add(new ReplicatedKeyValueStore(replicas));
            }
        }
        
        return shardStores.size() == 1 ? shardStores.get(0) : new ShardedKeyValueStore(shardStores);
    }

    public synchronized void rebuildStore(String dbId) throws IOException {
        if (!clusterService.isMaster() || replicaRegistry == null) {
            return;
        }
        
        KeyValueStore existingStore = stores.get(dbId);
        if (existingStore == null) {
            return;
        }
        
        Path dir = rootDir.resolve(dbId);
        if (!Files.exists(dir)) {
            return;
        }
        
        try {
            try {
                existingStore.close();
            } catch (IOException e) {
                LOG.warn("Error closing existing store for database {}: {}", dbId, e.getMessage());
            }

            KeyValueStore newStore = buildMasterStore(dbId, dir, defaultForceFsync);
            stores.put(dbId, newStore);
            LOG.info("Rebuilt store for database {} with current replica health status", dbId);
        } catch (IOException e) {
            LOG.error("Failed to rebuild store for database {}: {}", dbId, e.getMessage(), e);
            throw e;
        }
    }

    public synchronized void registerDiskStore(String dbId, String dataDir, boolean forceFsync) throws IOException {
        if (stores.containsKey(dbId)) return;
        try {
            DiskKeyValueStore store = DiskKeyValueStore.create(dataDir, forceFsync);
            stores.put(dbId, store);
        } catch (Exception e) {
            throw new IOException("Failed to create DiskKeyValueStore for " + dbId + " in " + dataDir + ": " + e.getMessage(), e);
        }
    }

    private void registerStoreAuto(String dbId, Path dbDir) throws IOException {
        if (stores.containsKey(dbId)) return;
        
        if (clusterService.isMaster()) {
            // На мастер-ноде пытаемся восстановить структуру с удаленными репликами
            try (Stream<Path> children = Files.list(dbDir)) {
                var shardDirs = children.filter(Files::isDirectory)
                    .filter(p -> p.getFileName().toString().startsWith("shard-"))
                    .toList();
                if (!shardDirs.isEmpty()) {
                    KeyValueStore composite = buildMasterStore(dbId, dbDir, defaultForceFsync);
                    stores.put(dbId, composite);
                    return;
                }
            }
            KeyValueStore composite = buildMasterStore(dbId, dbDir, defaultForceFsync);
            stores.put(dbId, composite);
        } else {
            int shardIndex = getShardIndexForReplica();
            Path shardDir = dbDir.resolve("shard-" + shardIndex);
            if (Files.exists(shardDir)) {
                registerDiskStore(dbId, shardDir.toString(), defaultForceFsync);
            } else {
                Files.createDirectories(shardDir);
                registerDiskStore(dbId, shardDir.toString(), defaultForceFsync);
            }
        }
    }

    private List<KeyValueStore> discoverReplicas(Path shardDir, boolean forceFsync) throws IOException {
        try (Stream<Path> repStream = Files.list(shardDir)) {
            var repDirs = repStream.filter(Files::isDirectory)
                .filter(p -> p.getFileName().toString().startsWith("rep-"))
                .toList();
            List<KeyValueStore> replicas = new ArrayList<>();
            if (!repDirs.isEmpty()) {
                for (Path repDir : repDirs) {
                    replicas.add(DiskKeyValueStore.create(repDir.toString(), forceFsync));
                }
            } else {
                replicas.add(DiskKeyValueStore.create(shardDir.toString(), forceFsync));
            }
            return replicas;
        }
    }

    private KeyValueStore buildCompositeStore(Path baseDir, int shardsCount, int replicasCount, boolean forceFsync) throws IOException {
        List<KeyValueStore> shardStores = new ArrayList<>(shardsCount);
        for (int s = 0; s < shardsCount; s++) {
            Path shardDir = baseDir.resolve("shard-" + s);
            Files.createDirectories(shardDir);
            
            // Пытаемся обнаружить существующие локальные реплики
            List<KeyValueStore> replicas = discoverReplicas(shardDir, forceFsync);
            
            if (replicasCount <= 1 || replicas.size() == 1) {
                shardStores.add(replicas.get(0));
            } else if (replicas.size() > 1) {
                shardStores.add(new ReplicatedKeyValueStore(replicas));
            } else {
                replicas = new ArrayList<>(replicasCount);
                for (int r = 0; r < replicasCount; r++) {
                    Path repDir = shardDir.resolve("rep-" + r);
                    Files.createDirectories(repDir);
                    replicas.add(DiskKeyValueStore.create(repDir.toString(), forceFsync));
                }
                shardStores.add(new ReplicatedKeyValueStore(replicas));
            }
        }
        return shardStores.size() == 1 ? shardStores.get(0) : new ShardedKeyValueStore(shardStores);
    }

    @Override
    public Optional<KeyValueStore> resolve(String dbId) {
        return Optional.ofNullable(stores.get(dbId));
    }

    public synchronized void rebuildAllStores() throws IOException {
        if (!clusterService.isMaster() || replicaRegistry == null) {
            return;
        }
        
        Set<String> dbIds = new HashSet<>(stores.keySet());
        for (String dbId : dbIds) {
            try {
                rebuildStore(dbId);
            } catch (IOException e) {
                LOG.error("Failed to rebuild store for database {}: {}", dbId, e.getMessage());
            }
        }
    }
    
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(DatabaseRegistry.class);
}


