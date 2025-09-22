package ru.kamenev.db.api;

import java.io.Closeable;
import java.io.IOException;

public interface KeyValueStore extends Closeable {
	void put(byte[] key, byte[] value) throws IOException;
	byte[] get(byte[] key) throws IOException;
	void delete(byte[] key) throws IOException;
	void flush() throws IOException;
	void compact() throws IOException;
} 