package ru.kamenev.db.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.kamenev.db.api.KeyValueStore;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ShardedKeyValueStoreTest {

    @Test
    void consistentSharding(@TempDir Path tmp) throws Exception {
        KeyValueStore shard0 = DiskKeyValueStore.create(tmp.resolve("shard0").toString(), false);
        KeyValueStore shard1 = DiskKeyValueStore.create(tmp.resolve("shard1").toString(), false);

        ShardedKeyValueStore sharded = new ShardedKeyValueStore(List.of(shard0, shard1));

        byte[] kA = "alpha".getBytes();
        byte[] kB = "bravo".getBytes();
        byte[] vA = "1".getBytes();
        byte[] vB = "2".getBytes();

        sharded.put(kA, vA);
        sharded.put(kB, vB);

        int hasA = ((shard0.get(kA) != null) ? 1 : 0) + ((shard1.get(kA) != null) ? 1 : 0);
        int hasB = ((shard0.get(kB) != null) ? 1 : 0) + ((shard1.get(kB) != null) ? 1 : 0);
        assertEquals(1, hasA);
        assertEquals(1, hasB);

        byte[] fromA = shard0.get(kA) != null ? shard0.get(kA) : shard1.get(kA);
        byte[] fromB = shard0.get(kB) != null ? shard0.get(kB) : shard1.get(kB);
        assertArrayEquals(vA, fromA);
        assertArrayEquals(vB, fromB);

        sharded.close();
    }
}


