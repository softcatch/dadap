package com.dadap.inquiry;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.repair.PartRepository;
import com.dadap.repair.RepairRepository;
import com.dadap.repair.StockMovementRepository;
import com.dadap.store.Product;
import com.dadap.store.ProductRepository;
import com.dadap.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 문의 테스트 공용: 매 테스트 전 inquiry 테이블 비우기, 로그인 사용자, 저장 헬퍼. */
public abstract class InquiryTestBase extends IntegrationTest {
    protected static final RequestPostProcessor CUSTOMER = user("customer1").roles("CUSTOMER");
    protected static final RequestPostProcessor AGENT = user("agent1").roles("AGENT");

    @Autowired protected InquiryRepository repo;
    @Autowired protected ProductRepository products;
    @Autowired protected PartRepository parts;
    @Autowired protected RepairRepository repairs;
    @Autowired protected StockMovementRepository movements;

    @BeforeEach
    protected void clean() {
        movements.deleteAll();
        repairs.deleteAll();
        parts.deleteAll();
        repo.deleteAll();
    }

    /** src/test/resources/knowledge/stores의 상품. */
    protected Product product(String model) {
        return products.findAll().stream().filter(p -> p.model.equals(model)).findFirst().orElseThrow();
    }

    String body(String content) {
        return "{\"productId\":" + product("FAN 1").id + ",\"content\":\"" + content + "\"}";
    }

    /** 다른 사용자 문의·시각 지정이 필요한 경우 리포지토리로 직접 저장. */
    protected Inquiry save(String customer, String content, InquiryStatus status, Instant createdAt) {
        Inquiry i = new Inquiry();
        i.customer = customer;
        i.content = content;
        i.status = status;
        i.createdAt = createdAt;
        return repo.save(i);
    }

    /** customer1로 API 접수 후 id 반환. */
    long create(String json) throws Exception {
        String body = mvc.perform(post("/api/inquiries").with(CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
