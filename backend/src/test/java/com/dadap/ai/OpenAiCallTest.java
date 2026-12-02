package com.dadap.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.store.ProductRepository;
import com.dadap.support.IntegrationTest;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/** 진짜 OpenAiService를 가짜 OpenAI 서버에 붙여 호출 횟수·재시도·시간 제한을 확인한다. */
@ActiveProfiles(inheritProfiles = false)
class OpenAiCallTest extends IntegrationTest {
    static final List<String> CHAT = new CopyOnWriteArrayList<>();
    static volatile String mode;
    static final HttpServer SERVER = server();

    @Autowired ProductRepository products;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.ai.openai.base-url", () -> "http://localhost:" + SERVER.getAddress().getPort() + "/v1");
        r.add("spring.ai.openai.timeout", () -> "1s");
    }

    static HttpServer server() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            s.setExecutor(Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r);
                t.setDaemon(true);
                return t;
            }));
            s.createContext("/", ex -> {
                String req = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                boolean chat = ex.getRequestURI().getPath().endsWith("/chat/completions");
                if (chat) CHAT.add(req);
                try {
                    if (chat && mode.equals("slow")) Thread.sleep(5000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                boolean fail = mode.equals("error") || !chat;   // 임베딩은 항상 실패시켜 정책만으로 가는 길도 함께 본다
                byte[] body = (fail ? "{\"error\":{\"message\":\"x\"}}" : """
                    {"id":"1","object":"chat.completion","created":1,"model":"gpt-6-luna","choices":[{"index":0,"finish_reason":"stop",
                    "message":{"role":"assistant","content":"반품은 7일 이내입니다[1]. 없는 근거[99]."}}]}""").getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(fail ? 500 : 200, body.length);
                ex.getResponseBody().write(body);
                ex.close();
            });
            s.start();
            return s;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeEach
    void reset() {
        CHAT.clear();
    }

    private org.springframework.test.web.servlet.ResultActions ask() throws Exception {
        long id = products.findAll().stream().filter(p -> p.model.equals("FAN 1")).findFirst().orElseThrow().id;
        return mvc.perform(post("/api/inquiries").with(user("customer1").roles("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.shared().writeValueAsString(Map.of("productId", id, "content", "반품 되나요? 010-1234-5678"))));
    }

    @Test
    @DisplayName("LLM 1회, 정책은 들어가고 개인정보는 안 들어가며 없는 번호는 지운다")
    void oneCall() throws Exception {
        mode = "ok";
        String id = com.jayway.jsonpath.JsonPath.read(ask().andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("NEEDS_REVIEW"))
                .andReturn().getResponse().getContentAsString(), "$.id").toString();
        assertThat(CHAT).singleElement().asString().contains("단순 변심은 7일 이내다", "단순 변심은 14일 이내다", "알파 FAN 1", "<주문>없음 (구매 전 문의)</주문>").doesNotContain("010-1234-5678", "알파몰 주문");
        mvc.perform(get("/api/admin/inquiries/" + id).with(user("agent1").roles("AGENT")))
                .andExpect(jsonPath("$.draft").value("반품은 7일 이내입니다[1]. 없는 근거."))
                .andExpect(jsonPath("$.citations.length()").value(1));
    }

    @Test
    @DisplayName("LLM 500 → 재시도 없이 1회, 201과 접수 번호")
    void noRetry() throws Exception {
        mode = "error";
        ask().andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber()).andExpect(jsonPath("$.status").value("NEEDS_MANUAL"));
        assertThat(CHAT).hasSize(1);
    }

    @Test
    @DisplayName("LLM이 시간 제한을 넘기면 끊고 1회로 끝낸다")
    void timeout() throws Exception {
        mode = "slow";
        long start = System.currentTimeMillis();
        ask().andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("NEEDS_MANUAL"));
        assertThat(System.currentTimeMillis() - start).isLessThan(4000);
        assertThat(CHAT).hasSize(1);
    }
}
