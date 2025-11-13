package ru.kamenev.db.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ShardedReplicatedCompositeTest {

    @Test
    void shardedReplicationWithFailures(@TempDir Path tmp) throws Exception {
        KeyValueStore s00 = DiskKeyValueStore.create(tmp.resolve("shard0/rep0").toString(), false);
        KeyValueStore s01 = DiskKeyValueStore.create(tmp.resolve("shard0/rep1").toString(), false);
        KeyValueStore s10 = DiskKeyValueStore.create(tmp.resolve("shard1/rep0").toString(), false);
        KeyValueStore s11 = DiskKeyValueStore.create(tmp.resolve("shard1/rep1").toString(), false);

        KeyValueStore shard0 = new ReplicatedKeyValueStore(List.of(s00, s01));
        KeyValueStore shard1 = new ReplicatedKeyValueStore(List.of(s10, s11));
        ShardedKeyValueStore db = new ShardedKeyValueStore(List.of(shard0, shard1));

        byte[] key = "some-key-in-shard".getBytes();
        byte[] v1 = "v1".getBytes();
        byte[] v2 = "v2".getBytes();

        db.put(key, v1);
        assertArrayEquals(v1, db.get(key));

        s01.close();
        s11.close();

        assertArrayEquals(v1, db.get(key));

        IOException ex = assertThrows(IOException.class, () -> db.put(key, v2));
        assertNotNull(ex);

        boolean inShard0 = s00.get(key) != null || reopen(tmp.resolve("shard0/rep1")).get(key) != null;
        if (inShard0) {
            assertArrayEquals(v2, s00.get(key));
        } else {
            assertArrayEquals(v2, s10.get(key));
        }

        db.close();
    }

    @Test
    void shardedReplicationMultipleKeys(@TempDir Path tmp) throws Exception {
        KeyValueStore s00 = DiskKeyValueStore.create(tmp.resolve("shard0/rep0").toString(), false);
        KeyValueStore s01 = DiskKeyValueStore.create(tmp.resolve("shard0/rep1").toString(), false);
        KeyValueStore s10 = DiskKeyValueStore.create(tmp.resolve("shard1/rep0").toString(), false);
        KeyValueStore s11 = DiskKeyValueStore.create(tmp.resolve("shard1/rep1").toString(), false);

        KeyValueStore shard0 = new ReplicatedKeyValueStore(List.of(s00, s01));
        KeyValueStore shard1 = new ReplicatedKeyValueStore(List.of(s10, s11));
        ShardedKeyValueStore db = new ShardedKeyValueStore(List.of(shard0, shard1));

        // Записываем несколько ключей
        byte[] key1 = "key1".getBytes();
        byte[] key2 = "key2".getBytes();
        byte[] key3 = "key3".getBytes();
        byte[] v1 = "value1".getBytes();
        byte[] v2 = "value2".getBytes();
        byte[] v3 = "value3".getBytes();

        db.put(key1, v1);
        db.put(key2, v2);
        db.put(key3, v3);

        // Проверяем, что все значения можно прочитать
        assertArrayEquals(v1, db.get(key1));
        assertArrayEquals(v2, db.get(key2));
        assertArrayEquals(v3, db.get(key3));

        // Проверяем, что значения реплицированы
        assertArrayEquals(v1, s00.get(key1));
        assertArrayEquals(v1, s01.get(key1));

        db.close();
    }

    @Test
    void shardedReplicationDelete(@TempDir Path tmp) throws Exception {
        KeyValueStore s00 = DiskKeyValueStore.create(tmp.resolve("shard0/rep0").toString(), false);
        KeyValueStore s01 = DiskKeyValueStore.create(tmp.resolve("shard0/rep1").toString(), false);
        KeyValueStore s10 = DiskKeyValueStore.create(tmp.resolve("shard1/rep0").toString(), false);
        KeyValueStore s11 = DiskKeyValueStore.create(tmp.resolve("shard1/rep1").toString(), false);

        KeyValueStore shard0 = new ReplicatedKeyValueStore(List.of(s00, s01));
        KeyValueStore shard1 = new ReplicatedKeyValueStore(List.of(s10, s11));
        ShardedKeyValueStore db = new ShardedKeyValueStore(List.of(shard0, shard1));

        byte[] key = "test-key".getBytes();
        byte[] value = "test-value".getBytes();

        db.put(key, value);
        assertArrayEquals(value, db.get(key));

        db.delete(key);
        assertNull(db.get(key));

        // Проверяем, что удаление реплицировано
        assertNull(s00.get(key));
        assertNull(s01.get(key));

        db.close();
    }

    private KeyValueStore reopen(Path dir) throws IOException {
        Files.createDirectories(dir);
        return DiskKeyValueStore.create(dir.toString(), false);
    }
}


