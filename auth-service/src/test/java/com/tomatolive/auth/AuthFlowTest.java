package com.tomatolive.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthFlowTest {
    @Container @ServiceConnection static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource static void keys(DynamicPropertyRegistry registry) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        String publicKey = pem("PUBLIC KEY", pair.getPublic().getEncoded());
        String privateKey = pem("PRIVATE KEY", pair.getPrivate().getEncoded());
        registry.add("jwt.public-key", () -> publicKey);
        registry.add("jwt.private-key", () -> privateKey);
    }

    private static String pem(String label, byte[] der) throws IOException {
        var file = Files.createTempFile("jwt", ".pem");
        Files.writeString(file, "-----BEGIN " + label + "-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(der)
                + "\n-----END " + label + "-----\n");
        return file.toUri().toString();
    }

    @Autowired TestRestTemplate http;

    @Test void registerLoginAndRejectAdmin() {
        var customer = Map.of("email", "c@example.test", "password", "long-enough-password", "role", "CUSTOMER");
        assertEquals(201, http.postForEntity("/api/auth/register", customer, Map.class).getStatusCode().value());
        assertEquals(409, http.postForEntity("/api/auth/register", customer, Map.class).getStatusCode().value());
        var tokens = http.postForEntity("/api/auth/login", customer, Map.class).getBody();
        var headers = new org.springframework.http.HttpHeaders();
        headers.setBearerAuth((String) tokens.get("accessToken"));
        var me = http.exchange("/api/auth/me", org.springframework.http.HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(headers), Map.class);
        assertEquals(200, me.getStatusCode().value());
        assertEquals(401, http.getForEntity("/api/auth/me", String.class).getStatusCode().value());
        var admin = Map.of("email", "a@example.test", "password", "long-enough-password", "role", "ADMIN");
        assertEquals(403, http.postForEntity("/api/auth/register", admin, Map.class).getStatusCode().value());
    }
}
