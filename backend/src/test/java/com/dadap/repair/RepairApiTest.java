package com.dadap.repair;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class RepairApiTest extends InquiryTestBase {
    private static final RequestPostProcessor TECH = user("tech1").roles("TECH");

    @MockitoSpyBean StockMovementRepository movementSpy;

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

    // ---- F9 완료 ----

    private long repair(Part part) throws Exception {
        Inquiry i = inquiry(InquiryStatus.ANSWERED);
        receive(i.id, part.id).andExpect(status().isCreated());
        return repairs.findByInquiryId(i.id).orElseThrow().id;
    }

    private ResultActions complete(long id) throws Exception {
        return mvc.perform(post("/api/repairs/{id}/complete", id).with(TECH));
    }

    private int qty(Part p) {
        return parts.findById(p.id).orElseThrow().qty;
    }

    private int ledger(Part p) {
        return movements.findAll().stream().filter(m -> m.part.id.equals(p.id)).mapToInt(m -> m.delta).sum();
    }

    @Test
    @DisplayName("F9: 완료하면 상태·재고·이력이 함께 바뀐다")
    void completeRepair() throws Exception {
        Part p = part(3);
        long id = repair(p);
        complete(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedBy").value("tech1")).andExpect(jsonPath("$.completedAt").isNotEmpty());
        assertThat(qty(p)).isEqualTo(2).isEqualTo(ledger(p));
        assertThat(movements.findAll()).anySatisfy(m -> {
            assertThat(m.repairId).isEqualTo(id);
            assertThat(m.delta).isEqualTo(-1);
            assertThat(m.actor).isEqualTo("tech1");
        });
    }

    @Test
    @DisplayName("F9: 두 번 순차로 완료해도 1개만 차감")
    void completeTwice() throws Exception {
        Part p = part(3);
        long id = repair(p);
        complete(id).andExpect(status().isOk());
        complete(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        assertThat(qty(p)).isEqualTo(2).isEqualTo(ledger(p));
    }

    @Test
    @DisplayName("F9: 재고 0이면 409, 보류 상태는 남고 차감·이력은 없다")
    void noStock() throws Exception {
        Part p = part(0);
        long id = repair(p);
        complete(id).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("재고가 없어 완료를 보류했습니다"));
        assertThat(repairs.findById(id).orElseThrow().status).isEqualTo(Repair.Status.WAITING_PART);
        assertThat(qty(p)).isZero();
        assertThat(movements.count()).isZero();
    }

    @Test
    @DisplayName("F9: 이력 저장이 실패하면 상태·재고도 모두 되돌아간다")
    void rollback() throws Exception {
        Part p = part(3);
        long id = repair(p);
        doThrow(new IllegalStateException("이력 저장 실패")).when(movementSpy).save(any());
        complete(id).andExpect(status().isInternalServerError());
        Repair r = repairs.findById(id).orElseThrow();
        assertThat(r.status).isEqualTo(Repair.Status.RECEIVED);
        assertThat(r.completedAt).isNull();
        assertThat(qty(p)).isEqualTo(3).isEqualTo(ledger(p));
    }

    @Test
    @DisplayName("F9: 상담원·고객은 완료할 수 없고 없는 수리는 404")
    void completeRoles() throws Exception {
        mvc.perform(post("/api/repairs/1/complete").with(AGENT)).andExpect(status().isForbidden());
        mvc.perform(post("/api/repairs/1/complete").with(CUSTOMER)).andExpect(status().isForbidden());
        complete(99999999L).andExpect(status().isNotFound());
    }

    // ---- F10 입고 ----

    private ResultActions receipt(long partId, String qty, String requestId) throws Exception {
        return mvc.perform(post("/api/parts/{id}/receipts", partId).with(TECH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"qty\":" + qty + ",\"requestId\":\"" + requestId + "\"}"));
    }

    @Test
    @DisplayName("F10: 입고하면 수량과 이력이 함께 늘고, 완료까지 섞어도 현재고 = 이력 합계")
    void receiptKeepsLedger() throws Exception {
        Part p = part(0);
        long id = repair(p);
        complete(id).andExpect(status().isConflict());
        receipt(p.id, "5", "r-1").andExpect(status().isOk()).andExpect(jsonPath("$.qty").value(5));
        complete(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));   // 보류였던 수리도 입고 후 완료
        assertThat(qty(p)).isEqualTo(4).isEqualTo(ledger(p));
    }

    @Test
    @DisplayName("F10: 같은 요청 번호를 다시 보내도 한 번만 더한다. 다른 내용이면 409")
    void receiptIdempotent() throws Exception {
        Part p = part(1);
        receipt(p.id, "5", "r-2").andExpect(status().isOk());
        receipt(p.id, "5", "r-2").andExpect(status().isOk()).andExpect(jsonPath("$.qty").value(6));
        receipt(p.id, "7", "r-2").andExpect(status().isConflict());
        assertThat(qty(p)).isEqualTo(6).isEqualTo(ledger(p));
    }

    @Test
    @DisplayName("F10: 0·음수·너무 큰 수·빈 요청 번호는 400, 없는 부품 404, 상담원은 403")
    void receiptRejects() throws Exception {
        Part p = part(1);
        for (String q : new String[]{"0", "-3", "10001", "1.5e99"}) receipt(p.id, q, "r").andExpect(status().isBadRequest());
        receipt(p.id, "1", " ").andExpect(status().isBadRequest());
        receipt(99999999L, "1", "r").andExpect(status().isNotFound());
        mvc.perform(post("/api/parts/" + p.id + "/receipts").with(AGENT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"qty\":1,\"requestId\":\"r\"}")).andExpect(status().isForbidden());
        assertThat(qty(p)).isEqualTo(1).isEqualTo(ledger(p));
    }
}
