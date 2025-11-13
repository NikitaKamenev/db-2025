package ru.kamenev.db.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.kamenev.db.api.KeyValueStore;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ShardedKeyValueStoreExtendedTest {

    @Test
    void consistentShardingMultipleKeys(@TempDir Path tmp) throws Exception {
        KeyValueStore shard0 = DiskKeyValueStore.create(tmp.resolve("shard0").toString(), false);
        KeyValueStore shard1 = DiskKeyValueStore.create(tmp.resolve("shard1").toString(), false);
        KeyValueStore shard2 = DiskKeyValueStore.create(tmp.resolve("shard2").toString(), false);

        ShardedKeyValueStore sharded = new ShardedKeyValueStore(List.of(shard0, shard1, shard2));

        // Записываем несколько ключей
        for (int i = 0; i < 10; i++) {
            byte[] key = ("key" + i).getBytes();
            byte[] value = ("value" + i).getBytes();
            sharded.put(key, value);
        }

        // Проверяем, что каждый ключ находится только в одном шарде
        for (int i = 0; i < 10; i++) {
            byte[] key = ("key" + i).getBytes();
            int count = 0;
            if (shard0.get(key) != null) count++;
            if (shard1.get(key) != null) count++;
            if (shard2.get(key) != null) count++;
            assertEquals(1, count, "Key " + i + " should be in exactly one shard");
        }

        sharded.close();
    }

    @Test
    void shardingDelete(@TempDir Path tmp) throws Exception {
        KeyValueStore shard0 = DiskKeyValueStore.create(tmp.resolve("shard0").toString(), false);
        KeyValueStore shard1 = DiskKeyValueStore.create(tmp.resolve("shard1").toString(), false);

        ShardedKeyValueStore sharded = new ShardedKeyValueStore(List.of(shard0, shard1));

        byte[] key = "test-key".getBytes();
        byte[] value = "test-value".getBytes();

        sharded.put(key, value);
        assertNotNull(sharded.get(key));

        sharded.delete(key);
        assertNull(sharded.get(key));

        // Проверяем, что ключ удален из соответствующего шарда
        assertNull(shard0.get(key));
        assertNull(shard1.get(key));

        sharded.close();
    }

    @Test
    void shardingFlushAndCompact(@TempDir Path tmp) throws Exception {
        KeyValueStore shard0 = DiskKeyValueStore.create(tmp.resolve("shard0").toString(), false);
        KeyValueStore shard1 = DiskKeyValueStore.create(tmp.resolve("shard1").toString(), false);

        ShardedKeyValueStore sharded = new ShardedKeyValueStore(List.of(shard0, shard1));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        sharded.put(key, value);

        // Flush и compact не должны выбрасывать исключений
        assertDoesNotThrow(() -> sharded.flush());
        assertDoesNotThrow(() -> sharded.compact());

        sharded.close();
    }

    @Test
    void shardingWithSingleShard(@TempDir Path tmp) throws Exception {
        KeyValueStore shard0 = DiskKeyValueStore.create(tmp.resolve("shard0").toString(), false);

        ShardedKeyValueStore sharded = new ShardedKeyValueStore(List.of(shard0));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        sharded.put(key, value);
        assertArrayEquals(value, sharded.get(key));
        assertArrayEquals(value, shard0.get(key));

        sharded.close();
    }
}

