package ru.kamenev.db.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ReplicatedKeyValueStoreTest {

    @Test
    void replicationWriteErrorsButReadsOk(@TempDir Path tmp) throws Exception {
        Path r0 = tmp.resolve("rep0");
        Path r1 = tmp.resolve("rep1");
        Path r2 = tmp.resolve("rep2");

        KeyValueStore s0 = DiskKeyValueStore.create(r0.toString(), false);
        KeyValueStore s1 = DiskKeyValueStore.create(r1.toString(), false);
        KeyValueStore s2 = DiskKeyValueStore.create(r2.toString(), false);
        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(s0, s1, s2));

        byte[] key = "key".getBytes();
        byte[] v1 = "v1".getBytes();
        byte[] v2 = "v2".getBytes();

        replicated.put(key, v1);
        assertArrayEquals(v1, s0.get(key));
        assertArrayEquals(v1, s1.get(key));
        assertArrayEquals(v1, s2.get(key));

        s1.close();

        assertArrayEquals(v1, replicated.get(key));

        IOException ex = assertThrows(IOException.class, () -> replicated.put(key, v2));
        assertNotNull(ex);

        assertArrayEquals(v2, s0.get(key));
        assertArrayEquals(v2, s2.get(key));

        KeyValueStore s1Reopen = DiskKeyValueStore.create(r1.toString(), false);
        assertArrayEquals(v1, s1Reopen.get(key));

        replicated.close();
        s1Reopen.close();
    }

    @Test
    void replicationHandlesAllReplicasFailure(@TempDir Path tmp) throws Exception {
        Path r0 = tmp.resolve("rep0");
        Path r1 = tmp.resolve("rep1");

        KeyValueStore s0 = DiskKeyValueStore.create(r0.toString(), false);
        KeyValueStore s1 = DiskKeyValueStore.create(r1.toString(), false);
        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(s0, s1));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        replicated.put(key, value);
        assertArrayEquals(value, replicated.get(key));

        // Закрываем все реплики
        s0.close();
        s1.close();

        // Чтение должно вернуть null (все реплики недоступны)
        assertNull(replicated.get(key));

        // Запись должна выбросить исключение
        assertThrows(IOException.class, () -> replicated.put(key, "new-value".getBytes()));

        replicated.close();
    }

    @Test
    void replicationWithSingleReplica(@TempDir Path tmp) throws Exception {
        Path r0 = tmp.resolve("rep0");
        KeyValueStore s0 = DiskKeyValueStore.create(r0.toString(), false);
        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(s0));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        replicated.put(key, value);
        assertArrayEquals(value, replicated.get(key));
        assertArrayEquals(value, s0.get(key));

        replicated.close();
    }
}


