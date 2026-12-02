package com.dadap.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.ai.AiService;
import com.dadap.order.CustomerOrder;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 구매 후 문의: 본인 주문에서만 시작하고, 상품·주문번호·경과일은 서버가 채운다. */
class OrderInquiryTest extends InquiryTestBase {
    static final RequestPostProcessor CUSTOMER2 = user("customer2").roles("CUSTOMER");
    @MockitoSpyBean(name = "fakeAiService") AiService ai;

    CustomerOrder order(String customer, int deliveredDaysAgo) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        CustomerOrder o = new CustomerOrder();
        o.customer = customer;
        o.product = product("FAN 1");
        o.orderNo = "T-" + System.nanoTime() % 1_000_000_000;
        o.orderedOn = today.minusDays(deliveredDaysAgo + 2);
        o.deliveredOn = today.minusDays(deliveredDaysAgo);
        return orders.save(o);
    }

    ResultActions ask(RequestPostProcessor who, String json) throws Exception {
        return mvc.perform(post("/api/inquiries").with(who).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    @DisplayName("내 주문 목록에는 본인 주문만, 수령 후 경과일과 함께 나온다")
    void myOrders() throws Exception {
        order("customer1", 10);
        order("customer2", 3);
        mvc.perform(get("/api/orders/mine").with(CUSTOMER)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].model").value("FAN 1"))
                .andExpect(jsonPath("$[0].daysSinceDelivery").value(10));
    }

    @Test
    @DisplayName("주문으로 문의하면 상품·주문번호를 서버가 채우고, LLM에는 경과일만 간다 (구매 후)")
    void fromOrder() throws Exception {
        CustomerOrder o = order("customer1", 10);
        ask(CUSTOMER, "{\"orderId\":" + o.id + ",\"content\":\"단순 변심 반품 되나요?\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.model").value("FAN 1"))
                .andExpect(jsonPath("$.orderNo").value(o.orderNo));
        verify(ai).draft(any(), eq("알파 FAN 1"), eq(o.facts()), any());
        assertThat(o.facts()).contains("수령 후 10일").doesNotContain("customer1");
        long id = repo.findAll().getFirst().id;
        mvc.perform(get("/api/admin/inquiries/" + id).with(AGENT)).andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNo").value(o.orderNo))
                .andExpect(jsonPath("$.daysSinceDelivery").value(10));
    }

    @Test
    @DisplayName("남의 주문으로는 문의할 수 없다 → 404, 저장 안 함")
    void othersOrder() throws Exception {
        CustomerOrder o = order("customer1", 3);
        ask(CUSTOMER2, "{\"orderId\":" + o.id + ",\"content\":\"반품\"}")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("주문을 찾을 수 없습니다"));
        assertThat(repo.count()).isZero();
    }

    @Test
    @DisplayName("상품과 주문을 둘 다 보내면 400")
    void both() throws Exception {
        CustomerOrder o = order("customer1", 3);
        ask(CUSTOMER, "{\"orderId\":" + o.id + ",\"productId\":" + o.product.id + ",\"content\":\"반품\"}").andExpect(status().isBadRequest());
        assertThat(repo.count()).isZero();
    }

    @Test
    @DisplayName("상담원은 주문 목록 API를 쓸 수 없다")
    void agentCannotListOrders() throws Exception {
        mvc.perform(get("/api/orders/mine").with(AGENT)).andExpect(status().isForbidden());
    }
}
