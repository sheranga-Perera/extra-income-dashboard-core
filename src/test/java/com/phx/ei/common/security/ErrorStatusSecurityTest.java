package com.phx.ei.common.security;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.admin.repository.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Real HTTP (not MockMvc), because the bug was the servlet error forward to /error being blocked:
 * a 404 thrown by a controller reached the client as 401, and the dashboard logs out on 401.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ErrorStatusSecurityTest {

    @Autowired private TestRestTemplate rest;
    @Autowired private AdminUserRepository adminUserRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void controllerErrorsKeepTheirStatus_AndPagesStillNeedLogin() {
        String username = "errors-" + UUID.randomUUID();
        adminUserRepository.save(new AdminUser(UUID.randomUUID(), username, passwordEncoder.encode("pw"), Role.ADMIN));
        Map<?, ?> login = rest.postForObject("/auth/login", Map.of("username", username, "password", "pw"), Map.class);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth((String) login.get("token"));

        ResponseEntity<String> unknownList = rest.exchange("/admin/metadata/not-a-list", HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertEquals(HttpStatus.NOT_FOUND, unknownList.getStatusCode());
        assertEquals("{\"message\":\"Unknown metadata list: not-a-list\"}", unknownList.getBody());

        ResponseEntity<String> unknownPath = rest.exchange("/no-such-path", HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertEquals(HttpStatus.NOT_FOUND, unknownPath.getStatusCode());

        ResponseEntity<String> noToken = rest.getForEntity("/admin/metadata/sectors", String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, noToken.getStatusCode());
    }
}
