package com.dadap.repair;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.inquiry.Inquiry;
import com.dadap.inquiry.InquiryStatus;
import com.dadap.inquiry.InquiryTestBase;
import com.dadap.store.Store;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class RepairApiTest extends InquiryTestBase {
    private static final RequestPostProcessor TECH = user("tech1").roles("TECH");

    private Part part(Store store, int qty) {
        Part p = new Part();
        p.store = store;
        p.name = "날개";
        p.qty = qty;
        parts.save(p);
        if (qty > 0) movements.save(StockMovement.of(p, qty, null, "init-" + p.id, "system"));
        return p;
    }

    private Part part(int qty) {
        return part(product("FAN 1").store, qty);
    }

    private Inquiry inquiry(InquiryStatus status) {
        Inquiry i = save("customer1", "날개가 부러졌어요", status, Instant.now());
        i.product = product("FAN 1");
        i.storeId = i.product.store.id;
        return repo.save(i);
    }

    private ResultActions receive(long inquiryId, Long partId) throws Exception {
        return mvc.perform(post("/api/admin/inquiries/{id}/repair", inquiryId).with(AGENT)
                .contentType(MediaType.APPLICATION_JSON).content("{\"partId\":" + partId + "}"));
    }

    // ---- F8 접수 ----

    @Test
    @DisplayName("F8: 확정한 문의를 수리로 접수 → 201, 문의 상세와 수리 목록에 보인다")
    void receiveRepair() throws Exception {
        Inquiry i = inquiry(InquiryStatus.ANSWERED);
        receive(i.id, part(10).id).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECEIVED")).andExpect(jsonPath("$.model").value("FAN 1"));
        mvc.perform(get("/api/admin/inquiries/" + i.id).with(AGENT)).andExpect(jsonPath("$.repair.partName").value("날개"));
        mvc.perform(get("/api/repairs").with(TECH)).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("F8: 문의 1건당 수리 1건 — 두 번째는 409")
    void oncePerInquiry() throws Exception {
        Inquiry i = inquiry(InquiryStatus.ANSWERED);
        long partId = part(10).id;
        receive(i.id, partId).andExpect(status().isCreated());
        receive(i.id, partId).andExpect(status().isConflict());
        assertThat(repairs.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("F8: 확정 전 409, 없는 문의 404, 다른 스토어 부품·부품 없음 400")
    void rejects() throws Exception {
        long partId = part(10).id;
        receive(inquiry(InquiryStatus.NEEDS_REVIEW).id, partId).andExpect(status().isConflict());
        receive(99999999L, partId).andExpect(status().isNotFound());
        receive(inquiry(InquiryStatus.ANSWERED).id, part(product("COOKER 9").store, 1).id).andExpect(status().isBadRequest());
        receive(inquiry(InquiryStatus.ANSWERED).id, null).andExpect(status().isBadRequest());
        assertThat(repairs.count()).isZero();
    }

    @Test
    @DisplayName("F8: 고객은 수리 API를 못 쓰고, 상담원은 부품 조회만, 담당자는 문의함을 못 본다")
    void roles() throws Exception {
        mvc.perform(get("/api/parts").with(CUSTOMER)).andExpect(status().isForbidden());
        mvc.perform(get("/api/parts").with(AGENT)).andExpect(status().isOk());
        mvc.perform(get("/api/repairs").with(AGENT)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/inquiries").with(TECH)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/inquiries/1/repair").with(CUSTOMER)).andExpect(status().isForbidden());
    }
}
