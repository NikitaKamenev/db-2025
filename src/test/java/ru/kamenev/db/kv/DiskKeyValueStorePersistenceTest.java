package ru.kamenev.db.kv;

import org.junit.jupiter.api.Test;
import ru.kamenev.db.impl.DiskKeyValueStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

public class DiskKeyValueStorePersistenceTest {
    @Test
    void dataPersistsAcrossReopen() throws IOException {
        Path dir = Files.createTempDirectory("kvtest");
        byte[] key = "k1".getBytes(StandardCharsets.UTF_8);
        byte[] value = "v1".getBytes();

        try (DiskKeyValueStore store = DiskKeyValueStore.create(dir.toString(), true)) {
            store.put(key, value);
            store.flush();
        }

        try (DiskKeyValueStore store2 = DiskKeyValueStore.create(dir.toString(), true)) {
            byte[] got = store2.get(key);
            assertThat(got).isNotNull();
            assertThat(got).isEqualTo(value);
        }
    }
}


