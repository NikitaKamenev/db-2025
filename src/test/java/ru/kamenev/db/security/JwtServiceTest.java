package ru.kamenev.db.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class JwtServiceTest {
    @Test
    void generateAndParse() {
        String secret = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVm";
        JwtService svc = new JwtService(secret, 3600);
        String token = svc.generateToken("alice", Map.of("roles", "ROLE_USER"));
        Claims claims = svc.parse(token);
        assertThat(claims.getSubject()).isEqualTo("alice");
        assertThat(claims.get("roles")).isEqualTo("ROLE_USER");
        assertThat(claims.getExpiration()).isNotNull();
    }
}


