package com.dadap.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.common.Category;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** F1 접수 · F2 고객 내 문의. */
class InquiryApiTest extends InquiryTestBase {

    private ResultActions postInquiry(String json) throws Exception {
        return mvc.perform(post("/api/inquiries").with(CUSTOMER).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions rate(long id, boolean helpful) throws Exception {
        return mvc.perform(post("/api/inquiries/{id}/rating", id).with(CUSTOMER)
                .contentType(MediaType.APPLICATION_JSON).content("{\"helpful\":" + helpful + "}"));
    }

    // ---- F1 접수 ----

    @Test
    @DisplayName("접수 → 201, 마스킹된 본문과 AI 분류 결과가 저장되고 NEEDS_REVIEW")
    void createMasksAndClassifies() throws Exception {
        postInquiry("{\"category\":\"DELIVERY\",\"orderNo\":\" 20261126-004821 \",\"content\":\"연락처 010-1234-5678 로 주세요\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("연락처 [전화번호] 로 주세요"))
                .andExpect(jsonPath("$.orderNo").value("20261126-004821"))
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"));

        Inquiry saved = repo.findAll().getFirst();
        assertThat(saved.customer).isEqualTo("customer1");
        assertThat(saved.content).doesNotContain("010-1234-5678");
        assertThat(saved.maskedCount).isEqualTo(1);
        assertThat(saved.aiCategory).isEqualTo(Category.DELIVERY);
        assertThat(saved.confidence).isEqualTo(0.9);
        assertThat(saved.draft).isNotNull();
    }

    @Test
    @DisplayName("확신도 낮음(애매) → NEEDS_MANUAL")
    void lowConfidenceNeedsManual() throws Exception {
        postInquiry("{\"content\":\"애매한 문의입니다\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEEDS_MANUAL"));
    }

    @Test
    @DisplayName("AI 실패(FAIL) → 201, 문의는 저장되고 NEEDS_MANUAL·draft null")
    void aiFailureStillSaves() throws Exception {
        postInquiry("{\"content\":\"FAIL 나는 문의\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEEDS_MANUAL"));

        Inquiry saved = repo.findAll().getFirst();
        assertThat(saved.draft).isNull();
        assertThat(saved.status).isEqualTo(InquiryStatus.NEEDS_MANUAL);
    }

    @Test
    @DisplayName("빈 content → 400 {message}")
    void blankContent() throws Exception {
        postInquiry("{\"content\":\"  \"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("content 2001자 → 400 {message}")
    void contentTooLong() throws Exception {
        postInquiry("{\"content\":\"" + "가".repeat(2001) + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("orderNo 31자 → 400 {message}")
    void orderNoTooLong() throws Exception {
        postInquiry("{\"orderNo\":\"" + "1".repeat(31) + "\",\"content\":\"배송 문의\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("없는 category 값 → 400 {message}")
    void unknownCategory() throws Exception {
        postInquiry("{\"category\":\"NOPE\",\"content\":\"배송 문의\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        assertThat(repo.count()).isZero();
    }

    // ---- F2 고객 ----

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
    @DisplayName("남의 문의 조회 → 404 {message}")
    void othersInquiryNotFound() throws Exception {
        long id = save("customer2", "남의 문의", InquiryStatus.NEEDS_REVIEW, Instant.now()).id;
        mvc.perform(get("/api/inquiries/{id}", id).with(CUSTOMER))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("답변 전 평가 → 409")
    void rateBeforeAnswer() throws Exception {
        long id = save("customer1", "문의", InquiryStatus.NEEDS_REVIEW, Instant.now()).id;
        rate(id, true).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("답변 후 평가 → 204, helpful 반영")
    void rateAfterAnswer() throws Exception {
        long id = save("customer1", "문의", InquiryStatus.ANSWERED, Instant.now()).id;
        rate(id, false).andExpect(status().isNoContent());
        assertThat(repo.findById(id).orElseThrow().helpful).isFalse();
    }

    @Test
    @DisplayName("남의 문의 평가 → 404")
    void rateOthers() throws Exception {
        long id = save("customer2", "문의", InquiryStatus.ANSWERED, Instant.now()).id;
        rate(id, true).andExpect(status().isNotFound());
    }
}
