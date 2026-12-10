package com.dadap.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import com.dadap.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class SecurityApiTest extends IntegrationTest {
    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("로그인 세션은 DB(SPRING_SESSION)에 저장돼 어느 서버로 가도 같은 쿠키로 통한다")
    void sessionStoredInDb() throws Exception {
        Cookie session = mvc.perform(formLogin("/api/login").user("customer1").password("pass1234"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        assertThat(jdbc.queryForObject("select count(*) from spring_session where principal_name = 'customer1'", Integer.class)).isPositive();
        mvc.perform(get("/api/me").cookie(session)).andExpect(status().isOk()).andExpect(jsonPath("$.username").value("customer1"));
    }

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
