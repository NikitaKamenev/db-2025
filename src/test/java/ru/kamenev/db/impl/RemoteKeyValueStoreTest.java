package ru.kamenev.db.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

public class RemoteKeyValueStoreTest {
    private RestTemplate restTemplate;
    private MockRestServiceServer mockServer;
    private RemoteKeyValueStore remoteStore;
    private String baseUrl = "http://localhost:8081";
    private String dbId = "testdb";

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        mockServer = MockRestServiceServer.createServer(restTemplate);
        remoteStore = new RemoteKeyValueStore(baseUrl, dbId, restTemplate);
    }

    @Test
    void putSuccessfully() throws IOException {
        String key = "test-key";
        byte[] value = "test-value".getBytes(StandardCharsets.UTF_8);
        String encodedKey = "test-key";
        String encodedDbId = "testdb";

        mockServer.expect(requestTo(baseUrl + "/internal/db/" + encodedDbId + "/kv/" + encodedKey))
                .andExpect(method(org.springframework.http.HttpMethod.PUT))
                .andExpect(header("Content-Type", MediaType.APPLICATION_OCTET_STREAM_VALUE))
                .andExpect(content().bytes(value))
                .andRespond(withSuccess());

        remoteStore.put(key.getBytes(StandardCharsets.UTF_8), value);
        mockServer.verify();
    }

    @Test
    void getSuccessfully() throws IOException {
        String key = "test-key";
        byte[] value = "test-value".getBytes(StandardCharsets.UTF_8);
        String encodedKey = "test-key";
        String encodedDbId = "testdb";

        mockServer.expect(requestTo(baseUrl + "/internal/db/" + encodedDbId + "/kv/" + encodedKey))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andRespond(withSuccess().body(value).contentType(MediaType.APPLICATION_OCTET_STREAM));

        byte[] result = remoteStore.get(key.getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(value, result);
        mockServer.verify();
    }

    @Test
    void getNotFound() throws IOException {
        String key = "nonexistent";
        String encodedKey = "nonexistent";
        String encodedDbId = "testdb";

        mockServer.expect(requestTo(baseUrl + "/internal/db/" + encodedDbId + "/kv/" + encodedKey))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        byte[] result = remoteStore.get(key.getBytes(StandardCharsets.UTF_8));
        assertNull(result);
        mockServer.verify();
    }

    @Test
    void deleteSuccessfully() throws IOException {
        String key = "test-key";
        String encodedKey = "test-key";
        String encodedDbId = "testdb";

        mockServer.expect(requestTo(baseUrl + "/internal/db/" + encodedDbId + "/kv/" + encodedKey))
                .andExpect(method(org.springframework.http.HttpMethod.DELETE))
                .andRespond(withSuccess());

        remoteStore.delete(key.getBytes(StandardCharsets.UTF_8));
        mockServer.verify();
    }

    @Test
    void putThrowsIOExceptionOnError() {
        String key = "test-key";
        byte[] value = "test-value".getBytes(StandardCharsets.UTF_8);
        String encodedKey = "test-key";
        String encodedDbId = "testdb";

        mockServer.expect(requestTo(baseUrl + "/internal/db/" + encodedDbId + "/kv/" + encodedKey))
                .andExpect(method(org.springframework.http.HttpMethod.PUT))
                .andRespond(withServerError());

        assertThrows(IOException.class, () -> {
            remoteStore.put(key.getBytes(StandardCharsets.UTF_8), value);
        });
        mockServer.verify();
    }

    @Test
    void flushSuccessfully() throws IOException {
        String encodedDbId = "testdb";

        mockServer.expect(requestTo(baseUrl + "/internal/db/" + encodedDbId + "/kv/flush"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess());

        remoteStore.flush();
        mockServer.verify();
    }

    @Test
    void compactSuccessfully() throws IOException {
        String encodedDbId = "testdb";

        mockServer.expect(requestTo(baseUrl + "/internal/db/" + encodedDbId + "/kv/compact"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess());

        remoteStore.compact();
        mockServer.verify();
    }

    @Test
    void closeDoesNotThrow() throws IOException {
        assertDoesNotThrow(() -> remoteStore.close());
    }
}

