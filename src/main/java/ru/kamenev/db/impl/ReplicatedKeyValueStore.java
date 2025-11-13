package ru.kamenev.db.impl;

import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReplicatedKeyValueStore implements KeyValueStore {
    private final List<KeyValueStore> replicas;

    public ReplicatedKeyValueStore(List<KeyValueStore> replicas) {
        if (replicas == null || replicas.isEmpty()) {
            throw new IllegalArgumentException("replicas must not be empty");
        }
        this.replicas = List.copyOf(replicas);
    }

    @Override
    public void put(byte[] key, byte[] value) throws IOException {
        IOException firstError = null;
        for (KeyValueStore s : replicas) {
            try {
                s.put(key, value);
            } catch (IOException e) {
                if (firstError == null) firstError = e;
            }
        }
        if (firstError != null) throw firstError;
    }

    @Override
    public byte[] get(byte[] key) throws IOException {
        IOException lastError = null;
        for (KeyValueStore s : replicas) {
            try {
                byte[] v = s.get(key);
                if (v != null) return v;
            } catch (IOException e) {
                lastError = e;
            }
        }
        if (lastError != null && replicas.size() == 1) throw lastError;
        return null;
    }

    @Override
    public void delete(byte[] key) throws IOException {
        IOException firstError = null;
        for (KeyValueStore s : replicas) {
            try {
                s.delete(key);
            } catch (IOException e) {
                if (firstError == null) firstError = e;
            }
        }
        if (firstError != null) throw firstError;
    }

    @Override
    public void flush() throws IOException {
        IOException firstError = null;
        for (KeyValueStore s : replicas) {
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
        for (KeyValueStore s : replicas) {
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
        for (KeyValueStore s : replicas) {
            try {
                s.close();
            } catch (IOException e) {
                if (firstError == null) firstError = e;
            }
        }
        if (firstError != null) throw firstError;
    }
}


