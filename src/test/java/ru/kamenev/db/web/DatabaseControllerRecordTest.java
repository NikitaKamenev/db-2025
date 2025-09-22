package ru.kamenev.db.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseControllerRecordTest {

    @Test
    void createDbRequest_ShouldCreateRecordCorrectly() {
        // Act
        DatabaseController.CreateDbRequest request = new DatabaseController.CreateDbRequest("testdb", true);

        // Assert
        assertEquals("testdb", request.dbId());
        assertTrue(request.forceFsync());
    }

    @Test
    void createDbRequest_WithNullForceFsync_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbRequest request = new DatabaseController.CreateDbRequest("testdb", null);

        // Assert
        assertEquals("testdb", request.dbId());
        assertNull(request.forceFsync());
    }

    @Test
    void createDbRequest_WithFalseForceFsync_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbRequest request = new DatabaseController.CreateDbRequest("testdb", false);

        // Assert
        assertEquals("testdb", request.dbId());
        assertFalse(request.forceFsync());
    }

    @Test
    void createDbRequest_WithEmptyDbId_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbRequest request = new DatabaseController.CreateDbRequest("", true);

        // Assert
        assertEquals("", request.dbId());
        assertTrue(request.forceFsync());
    }

    @Test
    void createDbRequest_WithNullDbId_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbRequest request = new DatabaseController.CreateDbRequest(null, true);

        // Assert
        assertNull(request.dbId());
        assertTrue(request.forceFsync());
    }

    @Test
    void createDbResponse_ShouldCreateRecordCorrectly() {
        // Act
        DatabaseController.CreateDbResponse response = new DatabaseController.CreateDbResponse("testdb");

        // Assert
        assertEquals("testdb", response.dbId());
    }

    @Test
    void createDbResponse_WithEmptyDbId_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbResponse response = new DatabaseController.CreateDbResponse("");

        // Assert
        assertEquals("", response.dbId());
    }

    @Test
    void createDbResponse_WithNullDbId_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbResponse response = new DatabaseController.CreateDbResponse(null);

        // Assert
        assertNull(response.dbId());
    }

    @Test
    void createDbResponse_WithSpecialCharacters_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbResponse response = new DatabaseController.CreateDbResponse("test-db_123");

        // Assert
        assertEquals("test-db_123", response.dbId());
    }

    @Test
    void createDbResponse_WithUnicodeCharacters_ShouldCreateRecord() {
        // Act
        DatabaseController.CreateDbResponse response = new DatabaseController.CreateDbResponse("тест-база");

        // Assert
        assertEquals("тест-база", response.dbId());
    }
}
