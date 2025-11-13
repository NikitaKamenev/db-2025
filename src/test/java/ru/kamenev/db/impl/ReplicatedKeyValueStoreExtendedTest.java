package ru.kamenev.db.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ReplicatedKeyValueStoreExtendedTest {

    @Test
    void replicationReadsFromFirstAvailable(@TempDir Path tmp) throws Exception {
        Path r0 = tmp.resolve("rep0");
        Path r1 = tmp.resolve("rep1");
        Path r2 = tmp.resolve("rep2");

        KeyValueStore s0 = DiskKeyValueStore.create(r0.toString(), false);
        KeyValueStore s1 = DiskKeyValueStore.create(r1.toString(), false);
        KeyValueStore s2 = DiskKeyValueStore.create(r2.toString(), false);
        
        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(s0, s1, s2));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        // Записываем только в первую реплику
        s0.put(key, value);

        // Читаем через реплицированное хранилище - должно найти в первой реплике
        assertArrayEquals(value, replicated.get(key));

        // Закрываем первую реплику
        s0.close();

        // Теперь должно читать из второй реплики (но там нет данных)
        assertNull(replicated.get(key));

        replicated.close();
        s1.close();
        s2.close();
    }

    @Test
    void replicationWritesToAllReplicas(@TempDir Path tmp) throws Exception {
        Path r0 = tmp.resolve("rep0");
        Path r1 = tmp.resolve("rep1");
        Path r2 = tmp.resolve("rep2");

        KeyValueStore s0 = DiskKeyValueStore.create(r0.toString(), false);
        KeyValueStore s1 = DiskKeyValueStore.create(r1.toString(), false);
        KeyValueStore s2 = DiskKeyValueStore.create(r2.toString(), false);
        
        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(s0, s1, s2));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        replicated.put(key, value);

        // Проверяем, что значение записано во все реплики
        assertArrayEquals(value, s0.get(key));
        assertArrayEquals(value, s1.get(key));
        assertArrayEquals(value, s2.get(key));

        replicated.close();
    }

    @Test
    void replicationDeleteFromAllReplicas(@TempDir Path tmp) throws Exception {
        Path r0 = tmp.resolve("rep0");
        Path r1 = tmp.resolve("rep1");

        KeyValueStore s0 = DiskKeyValueStore.create(r0.toString(), false);
        KeyValueStore s1 = DiskKeyValueStore.create(r1.toString(), false);
        
        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(s0, s1));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        replicated.put(key, value);
        assertArrayEquals(value, s0.get(key));
        assertArrayEquals(value, s1.get(key));

        replicated.delete(key);

        // Проверяем, что удаление выполнено во всех репликах
        assertNull(s0.get(key));
        assertNull(s1.get(key));
        assertNull(replicated.get(key));

        replicated.close();
    }

    @Test
    void replicationFlushAndCompact(@TempDir Path tmp) throws Exception {
        Path r0 = tmp.resolve("rep0");
        Path r1 = tmp.resolve("rep1");

        KeyValueStore s0 = DiskKeyValueStore.create(r0.toString(), false);
        KeyValueStore s1 = DiskKeyValueStore.create(r1.toString(), false);
        
        ReplicatedKeyValueStore replicated = new ReplicatedKeyValueStore(List.of(s0, s1));

        byte[] key = "key".getBytes();
        byte[] value = "value".getBytes();

        replicated.put(key, value);
        
        // Flush и compact не должны выбрасывать исключений
        assertDoesNotThrow(() -> replicated.flush());
        assertDoesNotThrow(() -> replicated.compact());

        replicated.close();
    }
}

