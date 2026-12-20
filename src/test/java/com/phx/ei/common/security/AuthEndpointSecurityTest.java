package com.phx.ei.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Regression: POST /auth/register used to be public and created ADMIN accounts. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthEndpointSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void register_IsNotPublic() throws Exception {
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"x\",\"password\":\"p\",\"confirmPassword\":\"p\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_StaysPublic() throws Exception {
        // Reaches the login handler (bad credentials -> 401 from AuthService), not blocked as a protected route.
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void moderation_RequiresAdmin() throws Exception {
        mockMvc.perform(get("/moderation/reports")).andExpect(status().isUnauthorized());
    }
}
