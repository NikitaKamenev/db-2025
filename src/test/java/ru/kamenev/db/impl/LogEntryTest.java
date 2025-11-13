package ru.kamenev.db.impl;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class LogEntryTest {

    @Test
    void constructor_WithValidParameters_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 1; // PUT operation
        String key = "test-key";
        byte[] value = "test-value".getBytes();

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertArrayEquals(value, entry.value);
    }

    @Test
    void constructor_WithEmptyKey_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 2; // DELETE operation
        String key = "";
        byte[] value = new byte[0];

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertArrayEquals(value, entry.value);
    }

    @Test
    void constructor_WithNullValue_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 2; // DELETE operation
        String key = "test-key";
        byte[] value = null;

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertNull(entry.value);
    }

    @Test
    void constructor_WithLargeValue_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 1; // PUT operation
        String key = "test-key";
        byte[] value = new byte[10000];
        Arrays.fill(value, (byte) 42);

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertArrayEquals(value, entry.value);
    }

    @Test
    void constructor_WithSpecialCharactersInKey_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 1; // PUT operation
        String key = "test-key-with-special-chars!@#$%^&*()";
        byte[] value = "test-value".getBytes();

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertArrayEquals(value, entry.value);
    }

    @Test
    void constructor_WithUnicodeKey_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 1; // PUT operation
        String key = "тест-ключ-с-unicode";
        byte[] value = "тест-значение".getBytes();

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertArrayEquals(value, entry.value);
    }

    @Test
    void constructor_WithDifferentOperations_ShouldCreateLogEntry() {
        // Test PUT operation
        LogEntry putEntry = new LogEntry((byte) 1, "key1", "value1".getBytes());
        assertEquals((byte) 1, putEntry.type);

        // Test DELETE operation
        LogEntry deleteEntry = new LogEntry((byte) 2, "key2", null);
        assertEquals((byte) 2, deleteEntry.type);

        // Test COMPACT operation
        LogEntry compactEntry = new LogEntry((byte) 3, "key3", "value3".getBytes());
        assertEquals((byte) 3, compactEntry.type);
    }

    @Test
    void constructor_WithEmptyValueArray_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 1; // PUT operation
        String key = "test-key";
        byte[] value = new byte[0];

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertArrayEquals(value, entry.value);
        assertEquals(0, entry.value.length);
    }

    @Test
    void constructor_WithVeryLongKey_ShouldCreateLogEntry() {
        // Arrange
        byte operation = 1; // PUT operation
        String key = "a".repeat(1000); // Very long key
        byte[] value = "test-value".getBytes();

        // Act
        LogEntry entry = new LogEntry(operation, key, value);

        // Assert
        assertEquals(operation, entry.type);
        assertEquals(key, entry.key);
        assertArrayEquals(value, entry.value);
    }
}
