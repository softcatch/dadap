package com.dadap.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SecurityApiTest extends IntegrationTest {

    @Test
    @DisplayName("로그인 성공 → 200 {username, role}")
    void loginSuccess() throws Exception {
        mvc.perform(formLogin("/api/login").user("agent1").password("pass1234"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("agent1"))
                .andExpect(jsonPath("$.role").value("AGENT"));
    }

    @Test
    @DisplayName("로그인 실패 → 401 {message}")
    void loginFailure() throws Exception {
        mvc.perform(formLogin("/api/login").user("agent1").password("wrong"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("비로그인 /api/me → 401 {message}")
    void meAnonymous() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("CUSTOMER → /api/admin/** 403 {message}")
    void customerCannotUseAdmin() throws Exception {
        mvc.perform(get("/api/admin/inquiries").with(user("customer1").roles("CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("AGENT → /api/inquiries/** 403")
    void agentCannotUseCustomerApi() throws Exception {
        mvc.perform(get("/api/inquiries/mine").with(user("agent1").roles("AGENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("AGENT → /api/admin/knowledge 403")
    void agentCannotUseKnowledge() throws Exception {
        mvc.perform(get("/api/admin/knowledge").with(user("agent1").roles("AGENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ADMIN은 AGENT 권한 포함 → /api/admin/inquiries 200")
    void adminInheritsAgent() throws Exception {
        mvc.perform(get("/api/admin/inquiries").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk());
    }
}
