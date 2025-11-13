package ru.kamenev.db.impl;

import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.CRC32;

public class ShardedKeyValueStore implements KeyValueStore {
    private final List<KeyValueStore> shards;

    public ShardedKeyValueStore(List<KeyValueStore> shards) {
        if (shards == null || shards.isEmpty()) {
            throw new IllegalArgumentException("shards must not be empty");
        }
        this.shards = List.copyOf(shards);
    }

    private KeyValueStore shardFor(byte[] key) {
        CRC32 crc32 = new CRC32();
        crc32.update(key);
        long h = crc32.getValue();
        int idx = (int) (h % shards.size());
        return shards.get(idx);
    }

    @Override
    public void put(byte[] key, byte[] value) throws IOException {
        shardFor(key).put(key, value);
    }

    @Override
    public byte[] get(byte[] key) throws IOException {
        return shardFor(key).get(key);
    }

    @Override
    public void delete(byte[] key) throws IOException {
        shardFor(key).delete(key);
    }

    @Override
    public void flush() throws IOException {
        IOException firstError = null;
        for (KeyValueStore s : shards) {
            try {
                s.flush();
            } catch (IOException e) {
                if (firstError == null) firstError = e;
            }
        }
        if (firstError != null) throw firstError;
    }

    @Override
    public void compact() throws IOException {
        IOException firstError = null;
        for (KeyValueStore s : shards) {
            try {
                s.compact();
            } catch (IOException e) {
                if (firstError == null) firstError = e;
            }
        }
        if (firstError != null) throw firstError;
    }

    @Override
    public void close() throws IOException {
        IOException firstError = null;
        for (KeyValueStore s : shards) {
            try {
                s.close();
            } catch (IOException e) {
                if (firstError == null) firstError = e;
            }
        }
        if (firstError != null) throw firstError;
    }
}


