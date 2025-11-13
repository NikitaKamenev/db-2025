package ru.kamenev.db.impl;

import org.springframework.http.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import ru.kamenev.db.api.KeyValueStore;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class RemoteKeyValueStore implements KeyValueStore {
    private final String baseUrl;
    private final String dbId;
    private final RestTemplate restTemplate;

    public RemoteKeyValueStore(String baseUrl, String dbId, RestTemplate restTemplate) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.dbId = dbId;
        this.restTemplate = restTemplate;
    }

    private String encodeKey(String key) {
        return URLEncoder.encode(key, StandardCharsets.UTF_8);
    }

    @Override
    public void put(byte[] key, byte[] value) throws IOException {
        String keyStr = new String(key, StandardCharsets.UTF_8);
        String url = baseUrl + "/internal/db/" + encodeKey(dbId) + "/kv/" + encodeKey(keyStr);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        HttpEntity<byte[]> entity = new HttpEntity<>(value, headers);
        try {
            restTemplate.exchange(url, HttpMethod.PUT, entity, Void.class);
        } catch (RestClientException e) {
            throw new IOException("Failed to PUT to remote node: " + e.getMessage(), e);
        }
    }

    @Override
    public byte[] get(byte[] key) throws IOException {
        String keyStr = new String(key, StandardCharsets.UTF_8);
        String url = baseUrl + "/internal/db/" + encodeKey(dbId) + "/kv/" + encodeKey(keyStr);
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(java.util.Collections.singletonList(MediaType.APPLICATION_OCTET_STREAM));
        HttpEntity<Void> entity = new HttpEntity<>(headers);
        try {
            ResponseEntity<byte[]> response = restTemplate.exchange(url, HttpMethod.GET, entity, byte[].class);
            return response.getBody();
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) {
            return null;
        } catch (RestClientException e) {
            throw new IOException("Failed to GET from remote node: " + e.getMessage(), e);
        }
    }

    @Override
    public void delete(byte[] key) throws IOException {
        String keyStr = new String(key, StandardCharsets.UTF_8);
        String url = baseUrl + "/internal/db/" + encodeKey(dbId) + "/kv/" + encodeKey(keyStr);
        try {
            restTemplate.delete(url);
        } catch (RestClientException e) {
            throw new IOException("Failed to DELETE from remote node: " + e.getMessage(), e);
        }
    }

    @Override
    public void flush() throws IOException {
        String url = baseUrl + "/internal/db/" + encodeKey(dbId) + "/kv/flush";
        try {
            restTemplate.postForEntity(url, null, Void.class);
        } catch (RestClientException e) {
            throw new IOException("Failed to FLUSH on remote node: " + e.getMessage(), e);
        }
    }

    @Override
    public void compact() throws IOException {
        String url = baseUrl + "/internal/db/" + encodeKey(dbId) + "/kv/compact";
        try {
            restTemplate.postForEntity(url, null, Void.class);
        } catch (RestClientException e) {
            throw new IOException("Failed to COMPACT on remote node: " + e.getMessage(), e);
        }
    }

    @Override
    public void close() throws IOException {
        // Nothing to close for remote store
    }
}

