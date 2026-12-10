package com.dadap.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.ai.AiService;
import com.dadap.ai.Evidence;
import com.dadap.ai.EvidenceFinder;
import com.dadap.ai.LawSearch;
import com.dadap.store.Product;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;

/** 접수 · 고객 내 문의. */
class InquiryApiTest extends InquiryTestBase {
    @MockitoSpyBean(name = "fakeAiService") AiService ai;
    @MockitoSpyBean(name = "fakeLawSearch") LawSearch laws;
    @MockitoSpyBean EvidenceFinder finder;
    private final ArgumentCaptor<List<Evidence>> evidence = ArgumentCaptor.captor();

    private ResultActions postInquiry(String json) throws Exception {
        return mvc.perform(post("/api/inquiries").with(CUSTOMER).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    // ---- 접수 ----

    @Test
    @DisplayName("접수 → 201, 마스킹된 본문과 초안이 저장되고 NEEDS_REVIEW")
    void createMasksAndDrafts() throws Exception {
        postInquiry(body("연락처 010-1234-5678 로 주세요"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("연락처 [전화번호] 로 주세요"))
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"));

        Inquiry saved = repo.findAll().getFirst();
        assertThat(saved.customer).isEqualTo("customer1");
        assertThat(saved.content).doesNotContain("010-1234-5678");
        assertThat(saved.maskedCount).isEqualTo(1);
        assertThat(saved.draft).isNotNull();
    }

    @Test
    @DisplayName("AI 실패(FAIL) → 201, 문의는 저장되고 NEEDS_MANUAL·draft null")
    void aiFailureStillSaves() throws Exception {
        postInquiry(body("FAIL 나는 문의"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEEDS_MANUAL"));

        Inquiry saved = repo.findAll().getFirst();
        assertThat(saved.draft).isNull();
        assertThat(saved.status).isEqualTo(InquiryStatus.NEEDS_MANUAL);
    }

    @Test
    @DisplayName("빈 content → 400 {message}")
    void blankContent() throws Exception {
        postInquiry(body("  ")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("content 2001자 → 400 {message}")
    void contentTooLong() throws Exception {
        postInquiry(body("가".repeat(2001)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("F2: 개인정보 5종 원문이 DB·응답·LLM 요청·로그에 없다")
    void noPiiAnywhere(CapturedOutput log) throws Exception {
        List<String> pii = List.of("010-1234-5678", "02-123-4567", "kim@example.com", "900101-1234567", "1234-5678-9012-3456");
        String res = postInquiry(body("FAIL 주문 20261126-004821, 대표번호 1800-5402 / " + String.join(" / ", pii)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(ai).draft(sent.capture(), any(), any(), any());
        Inquiry saved = repo.findAll().getFirst();
        assertThat(saved.maskedCount).isEqualTo(5);
        assertThat(saved.content).contains("20261126-004821", "1800-5402");
        for (String p : pii) assertThat(List.of(saved.content, res, sent.getValue(), log.getAll())).noneMatch(t -> t.contains(p));
    }

    @Test
    @DisplayName("F1: productId만 보내면 스토어·모델을 서버가 채운다 (요청의 스토어 값은 무시)")
    void serverFillsStoreAndModel() throws Exception {
        Product p = product("FAN 1");
        postInquiry("{\"productId\":" + p.id + ",\"storeId\":999,\"model\":\"다른 모델\",\"content\":\"날개가 부러졌어요\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.storeName").value("알파"))
                .andExpect(jsonPath("$.model").value("FAN 1"));
        assertThat(repo.findAll().getFirst().storeId).isEqualTo(p.store.id);
    }

    @Test
    @DisplayName("F1: 상품·주문 둘 다 없음 · 없는 상품 → 400, 저장 안 함")
    void badProduct() throws Exception {
        postInquiry("{\"content\":\"문의\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("상품 또는 주문 중 하나를 선택해 주세요"));
        postInquiry("{\"productId\":999999,\"content\":\"문의\"}").andExpect(status().isBadRequest());
        assertThat(repo.count()).isZero();
    }

    @Test
    @DisplayName("F1: 상품 목록은 스토어 문서에서 온다")
    void productList() throws Exception {
        mvc.perform(get("/api/products").with(CUSTOMER)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].storeName").value("베타"));
    }

    @Test
    @DisplayName("F3: 이 상품의 정책 전부와 법령을 LLM에 한 번만 준다 (P7·P8 함께, 다른 모델·공식몰 제외)")
    void ragEvidence() throws Exception {
        doReturn(List.of(new Evidence(null, "전자상거래법", "제17조", "7일 이내", "https://law", "법", "2026-11-27"))).when(laws).find(any());
        postInquiry(body("단순 변심 반품 기한이 며칠인가요?")).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("NEEDS_REVIEW"));

        verify(ai, times(1)).draft(any(), eq("알파 FAN 1"), isNull(), evidence.capture());   // 구매 전 문의: 주문 사실 없음
        assertThat(evidence.getValue()).extracting(Evidence::code).contains("P7", "P8", "NP-RETURN").doesNotContain("AL-PRO-MALL", "AL-PRO-LITE");
        assertThat(evidence.getValue()).extracting(Evidence::section).contains("제17조");
    }

    @Test
    @DisplayName("같은 상품에 보낸 답변 중 최근 3건을 근거로 쓴다 (다른 상품·미답변 제외)")
    void pastAnswersOfSameProduct() throws Exception {
        Instant now = Instant.now();
        for (int day = 1; day <= 4; day++) answered(product("FAN 1"), "FAN 1 답변 " + day + "일 전", now.minusSeconds(day * 86400L));
        answered(products.findAll().stream().filter(p -> !p.model.equals("FAN 1")).findFirst().orElseThrow(), "다른 상품 답변", now);
        Inquiry open = save("customer9", "미답변", InquiryStatus.NEEDS_REVIEW, now);
        open.product = product("FAN 1");
        open.answer = "검토 중 메모";
        open.answeredAt = now;
        repo.save(open);

        postInquiry(body("반품 되나요?")).andExpect(status().isCreated());
        verify(ai).draft(any(), any(), any(), evidence.capture());
        assertThat(evidence.getValue()).filteredOn(e -> e.title().equals("같은 상품 과거 답변")).extracting(Evidence::text)
                .containsExactly("FAN 1 답변 1일 전", "FAN 1 답변 2일 전", "FAN 1 답변 3일 전");
    }

    private void answered(Product p, String answer, Instant at) {
        Inquiry i = save("customer9", "옛 문의", InquiryStatus.ANSWERED, at);
        i.product = p;
        i.answer = answer;
        i.answeredAt = at;
        repo.save(i);
    }

    @Test
    @DisplayName("F3: 벡터 검색이 실패하면 정책만으로 초안을 만든다")
    void lawSearchFails() throws Exception {
        doThrow(new IllegalStateException("임베딩 실패")).when(laws).find(any());
        postInquiry(body("반품 되나요?")).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("NEEDS_REVIEW"));
        verify(ai).draft(any(), any(), any(), evidence.capture());
        assertThat(evidence.getValue()).hasSize(8);
    }

    @Test
    @DisplayName("F5: LLM과 벡터가 모두 실패해도 201과 접수 번호, 상담원은 직접 써서 확정할 수 있다")
    void allAiDownStillAnswerable() throws Exception {
        doThrow(new IllegalStateException("벡터 실패")).when(laws).find(any());
        String id = JsonPath.read(postInquiry(body("FAIL 문의")).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber())
                .andReturn().getResponse().getContentAsString(), "$.id").toString();

        mvc.perform(get("/api/admin/inquiries").param("status", "NEEDS_MANUAL").with(AGENT)).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(post("/api/admin/inquiries/" + id + "/answer").with(AGENT).contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"직접 쓴 답변\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ANSWERED"));
        mvc.perform(get("/api/inquiries/" + id).with(CUSTOMER)).andExpect(jsonPath("$.answer").value("직접 쓴 답변"));
    }

    @Test
    @DisplayName("F5: 정책 조회가 실패해도 문의는 저장된다")
    void policyLookupFails() throws Exception {
        doThrow(new IllegalStateException("DB 조회 실패")).when(finder).find(any(), any());
        postInquiry(body("문의")).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("NEEDS_MANUAL"));
        assertThat(repo.count()).isEqualTo(1);
    }

    // ---- 확정 전 숨김 ----

    @Test
    @DisplayName("F6: 확정 전에는 접수 응답·목록·상세 어디에도 초안·근거·답변이 없고, 확정 후 답변만 보인다")
    void hiddenUntilConfirmed() throws Exception {
        List<String> secret = List.of("draft", "citations", "answer", "answeredAt", "aiModel", "askItems");
        String created = postInquiry(body("반품 되나요?")).andReturn().getResponse().getContentAsString();
        Inquiry i = repo.findAll().getFirst();
        assertThat(i.draft).isNotBlank();
        String list = mvc.perform(get("/api/inquiries/mine").with(CUSTOMER)).andReturn().getResponse().getContentAsString();
        String one = mvc.perform(get("/api/inquiries/" + i.id).with(CUSTOMER)).andReturn().getResponse().getContentAsString();
        for (String res : List.of(created, list, one)) for (String f : secret) assertThat(res).doesNotContain("\"" + f + "\"");

        mvc.perform(post("/api/admin/inquiries/" + i.id + "/answer").with(AGENT).contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"확정 답변\"}"));
        mvc.perform(get("/api/inquiries/" + i.id).with(CUSTOMER))
                .andExpect(jsonPath("$.answer").value("확정 답변")).andExpect(jsonPath("$.answeredAt").isNotEmpty())
                .andExpect(jsonPath("$.draft").doesNotExist()).andExpect(jsonPath("$.citations").doesNotExist());
    }

    // ---- 고객 ----

    @Test
    @DisplayName("mine → 본인 문의만 최신순")
    void mineOnlyOwnNewestFirst() throws Exception {
        Instant now = Instant.now();
        save("customer1", "예전 문의", InquiryStatus.NEEDS_REVIEW, now.minusSeconds(60));
        save("customer1", "최근 문의", InquiryStatus.NEEDS_REVIEW, now);
        save("customer2", "남의 문의", InquiryStatus.NEEDS_REVIEW, now);

        mvc.perform(get("/api/inquiries/mine").with(CUSTOMER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].content").value("최근 문의"))
                .andExpect(jsonPath("$[1].content").value("예전 문의"));
    }

    @Test
    @DisplayName("F7: 남의 문의는 확정된 것도 404, 없는 번호와 응답이 같다(존재 여부를 알 수 없다)")
    void othersLookLikeMissing() throws Exception {
        long id = JsonPath.<Number>read(postInquiry(body("내 문의")).andReturn().getResponse().getContentAsString(), "$.id").longValue();
        mvc.perform(post("/api/admin/inquiries/" + id + "/answer").with(AGENT).contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"확정\"}"))
                .andExpect(status().isOk());
        var other = user("customer2").roles("CUSTOMER");
        String others = mvc.perform(get("/api/inquiries/" + id).with(other)).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String missing = mvc.perform(get("/api/inquiries/99999999").with(other)).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertThat(others).isEqualTo(missing);
        mvc.perform(get("/api/inquiries/mine").with(other)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/inquiries/" + id).with(CUSTOMER)).andExpect(status().isOk());
        mvc.perform(get("/api/inquiries/" + id)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("남의 문의 조회 → 404 {message}")
    void othersInquiryNotFound() throws Exception {
        long id = save("customer2", "남의 문의", InquiryStatus.NEEDS_REVIEW, Instant.now()).id;
        mvc.perform(get("/api/inquiries/{id}", id).with(CUSTOMER))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
    }
}
