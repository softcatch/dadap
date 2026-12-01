package com.dadap.inquiry;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dadap.common.Category;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** F3 상담원 검수·발송. */
class AdminInquiryApiTest extends InquiryTestBase {

    private ResultActions answer(long id, String text) throws Exception {
        return mvc.perform(post("/api/admin/inquiries/{id}/answer", id).with(AGENT)
                .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"" + text + "\"}"));
    }

    // ---- 목록 ----

    @Test
    @DisplayName("목록: status 필터 + 오래된 순")
    void listByStatusOldestFirst() throws Exception {
        Instant now = Instant.now();
        save("c", "나중", InquiryStatus.NEEDS_REVIEW, now);
        save("c", "먼저", InquiryStatus.NEEDS_REVIEW, now.minusSeconds(60));
        save("c", "답변됨", InquiryStatus.ANSWERED, now.minusSeconds(120));

        mvc.perform(get("/api/admin/inquiries").param("status", "NEEDS_REVIEW").with(AGENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].contentPreview").value("먼저"))
                .andExpect(jsonPath("$.content[1].contentPreview").value("나중"));
    }

    @Test
    @DisplayName("목록: status=OPEN은 검토 대기 + 수동 분류 필요 (문의함 기본값)")
    void listOpen() throws Exception {
        Instant now = Instant.now();
        save("c", "검토", InquiryStatus.NEEDS_REVIEW, now);
        save("c", "수동", InquiryStatus.NEEDS_MANUAL, now.minusSeconds(60));
        save("c", "답변됨", InquiryStatus.ANSWERED, now.minusSeconds(120));

        mvc.perform(get("/api/admin/inquiries").param("status", "OPEN").with(AGENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].contentPreview").value("수동"))
                .andExpect(jsonPath("$.content[1].contentPreview").value("검토"));
    }

    @Test
    @DisplayName("목록: 없는 status는 400")
    void listBadStatus() throws Exception {
        mvc.perform(get("/api/admin/inquiries").param("status", "DONE").with(AGENT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("목록: category 필터는 AI 분류 기준")
    void listByCategory() throws Exception {
        Inquiry pay = save("c", "결제", InquiryStatus.NEEDS_REVIEW, Instant.now());
        pay.aiCategory = Category.PAYMENT;
        repo.save(pay);
        save("c", "기타", InquiryStatus.NEEDS_REVIEW, Instant.now());

        mvc.perform(get("/api/admin/inquiries").param("category", "PAYMENT").with(AGENT))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].aiCategory").value("PAYMENT"));
    }

    @Test
    @DisplayName("목록: category 필터는 상담원 확정 유형이 있으면 그걸 기준으로")
    void listByFinalCategory() throws Exception {
        Inquiry fixed = save("c", "확정", InquiryStatus.NEEDS_REVIEW, Instant.now());
        fixed.aiCategory = Category.PAYMENT;
        fixed.finalCategory = Category.DELIVERY;
        repo.save(fixed);

        mvc.perform(get("/api/admin/inquiries").param("category", "PAYMENT").with(AGENT))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/admin/inquiries").param("category", "DELIVERY").with(AGENT))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].aiCategory").value("PAYMENT"))
                .andExpect(jsonPath("$.content[0].finalCategory").value("DELIVERY"));
    }

    @Test
    @DisplayName("목록: q 검색은 대소문자 무시")
    void listByKeywordIgnoreCase() throws Exception {
        save("c", "Refund please", InquiryStatus.NEEDS_REVIEW, Instant.now());
        save("c", "배송 문의", InquiryStatus.NEEDS_REVIEW, Instant.now());

        mvc.perform(get("/api/admin/inquiries").param("q", "REFUND").with(AGENT))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].contentPreview").value("Refund please"));
    }

    @Test
    @DisplayName("목록: q 검색은 주문번호도 찾는다")
    void listByOrderNo() throws Exception {
        Inquiry i = save("c", "배송이 안 와요", InquiryStatus.NEEDS_REVIEW, Instant.now());
        i.orderNo = "20261127-001532";
        repo.save(i);
        save("c", "다른 문의", InquiryStatus.NEEDS_REVIEW, Instant.now());

        mvc.perform(get("/api/admin/inquiries").param("q", "20261127-001532").with(AGENT))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].contentPreview").value("배송이 안 와요"));
    }

    @Test
    @DisplayName("목록: 페이지 나누기")
    void listPaging() throws Exception {
        Instant now = Instant.now();
        for (int n = 0; n < 3; n++) save("c", "문의" + n, InquiryStatus.NEEDS_REVIEW, now.plusSeconds(n));

        mvc.perform(get("/api/admin/inquiries").param("page", "1").param("size", "2").with(AGENT))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].contentPreview").value("문의2"));
    }

    @Test
    @DisplayName("목록: contentPreview는 60자로 자른다")
    void previewIs60Chars() throws Exception {
        save("c", "가".repeat(100), InquiryStatus.NEEDS_REVIEW, Instant.now());
        mvc.perform(get("/api/admin/inquiries").with(AGENT))
                .andExpect(jsonPath("$.content[0].contentPreview").value("가".repeat(60)));
    }

    // ---- 통계 ----

    @Test
    @DisplayName("stats: 오늘 접수 · 미처리 · 오늘 답변 · 평균 첫 응답 분")
    void stats() throws Exception {
        ZoneId seoul = ZoneId.of("Asia/Seoul");
        Instant today = LocalDate.now(seoul).atStartOfDay(seoul).toInstant();
        Inquiry answered = save("c", "답변됨", InquiryStatus.ANSWERED, today);
        answered.answeredAt = today.plus(Duration.ofMinutes(30));
        repo.save(answered);
        save("c", "검토 대기", InquiryStatus.NEEDS_REVIEW, today);
        save("c", "어제 수동", InquiryStatus.NEEDS_MANUAL, today.minus(Duration.ofDays(1)));

        mvc.perform(get("/api/admin/inquiries/stats").with(AGENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receivedToday").value(2))
                .andExpect(jsonPath("$.open").value(2))
                .andExpect(jsonPath("$.answeredToday").value(1))
                .andExpect(jsonPath("$.avgFirstResponseMinutes").value(30.0));
    }

    // ---- 상세·수정 ----

    @Test
    @DisplayName("상세: citations 배열")
    void detailHasCitations() throws Exception {
        long id = create("{\"content\":\"배송 문의\"}");
        mvc.perform(get("/api/admin/inquiries/{id}", id).with(AGENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer").value("customer1"))
                .andExpect(jsonPath("$.citations.length()").value(1))
                .andExpect(jsonPath("$.citations[0].no").value(1))
                .andExpect(jsonPath("$.citations[0].title").value("가짜 정책 문서"));
    }

    @Test
    @DisplayName("PATCH category → NEEDS_MANUAL이 NEEDS_REVIEW로")
    void changeCategoryPromotesManual() throws Exception {
        long id = create("{\"content\":\"애매한 문의\"}");
        mvc.perform(patch("/api/admin/inquiries/{id}", id).with(AGENT)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"category\":\"PAYMENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalCategory").value("PAYMENT"))
                .andExpect(jsonPath("$.aiCategory").value("ETC"))
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"));
    }

    @Test
    @DisplayName("PATCH category 후 redraft → 상담원 확정 유형 유지")
    void redraftKeepsFinalCategory() throws Exception {
        long id = create("{\"content\":\"배송 문의\"}");
        mvc.perform(patch("/api/admin/inquiries/{id}", id).with(AGENT)
                .contentType(MediaType.APPLICATION_JSON).content("{\"category\":\"PAYMENT\"}"));
        mvc.perform(post("/api/admin/inquiries/{id}/redraft", id).with(AGENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalCategory").value("PAYMENT"));
    }

    // ---- 다시 생성 ----

    @Test
    @DisplayName("redraft: ANSWERED면 409")
    void redraftAnswered() throws Exception {
        long id = save("c", "문의", InquiryStatus.ANSWERED, Instant.now()).id;
        mvc.perform(post("/api/admin/inquiries/{id}/redraft", id).with(AGENT)).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("redraft: AI 실패(FAIL 본문) → NEEDS_MANUAL·draft null")
    void redraftFailure() throws Exception {
        Inquiry i = save("c", "FAIL 문의", InquiryStatus.NEEDS_REVIEW, Instant.now());
        i.draft = "이전 초안";
        repo.save(i);

        mvc.perform(post("/api/admin/inquiries/{id}/redraft", i.id).with(AGENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_MANUAL"))
                .andExpect(jsonPath("$.draft").isEmpty());
    }

    // ---- 발송 ----

    @Test
    @DisplayName("answer → ANSWERED · answeredBy · answeredAt")
    void answerMarksAnswered() throws Exception {
        long id = create("{\"content\":\"배송 문의\"}");
        answer(id, "내일 도착합니다")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANSWERED"))
                .andExpect(jsonPath("$.answer").value("내일 도착합니다"))
                .andExpect(jsonPath("$.answeredBy").value("agent1"))
                .andExpect(jsonPath("$.answeredAt").isNotEmpty());
    }

    @Test
    @DisplayName("두 번째 answer → 409")
    void answerTwice() throws Exception {
        long id = create("{\"content\":\"배송 문의\"}");
        answer(id, "첫 답변").andExpect(status().isOk());
        answer(id, "두 번째").andExpect(status().isConflict());
    }

    @Test
    @DisplayName("빈 answer → 400 {message}")
    void blankAnswer() throws Exception {
        long id = create("{\"content\":\"배송 문의\"}");
        answer(id, " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
    }
}
