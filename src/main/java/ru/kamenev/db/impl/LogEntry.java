package ru.kamenev.db.impl;

final class LogEntry {
	static final byte TYPE_PUT = 1;
	static final byte TYPE_DELETE = 2;

	final byte type;
	final String key;
	final byte[] value;

	LogEntry(byte type, String key, byte[] value) {
		this.type = type;
		this.key = key;
		this.value = value;
	}
} 