package com.dadap.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.dadap.store.ProductRepository;
import com.dadap.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

@ExtendWith(OutputCaptureExtension.class)
class RequestIdTest extends IntegrationTest {
    @Autowired ProductRepository products;

    @Test
    @DisplayName("O5: 같은 요청의 로그(실패 경고 포함)와 응답에 같은 번호가 있고, 본문·비밀번호·검색어는 없다")
    void traced(CapturedOutput log) throws Exception {
        long id = products.findAll().getFirst().id;
        String rid = mvc.perform(post("/api/inquiries").with(user("customer1").roles("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":" + id + ",\"content\":\"FAIL 비밀스러운본문\"}")).andReturn().getResponse().getHeader("X-Request-Id");
        mvc.perform(post("/api/login").param("username", "agent1").param("password", "wrong-secret-pw"));
        mvc.perform(get("/api/admin/inquiries").param("q", "비밀검색어").with(user("agent1").roles("AGENT")));

        assertThat(log.getAll().lines().filter(l -> l.contains(rid)))
                .anyMatch(l -> l.contains("AI 처리 실패")).anyMatch(l -> l.contains("POST /api/inquiries 201"));
        assertThat(log.getAll()).doesNotContain("비밀스러운본문", "wrong-secret-pw", "비밀검색어");
    }

    @Test
    @DisplayName("O5: 앞단이 준 번호를 이어받고, 이상한 번호는 새로 만든다. 401도 추적된다")
    void inherits() throws Exception {
        assertThat(rid("abcd-1234-efgh")).isEqualTo("abcd-1234-efgh");
        assertThat(rid("가짜\n로그")).isNotNull().doesNotContain("\n");
        assertThat(rid("a".repeat(65))).hasSize(36);
    }

    private String rid(String given) throws Exception {
        return mvc.perform(get("/api/me").header("X-Request-Id", given)).andReturn().getResponse().getHeader("X-Request-Id");
    }
}
