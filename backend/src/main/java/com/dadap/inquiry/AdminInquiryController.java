package com.dadap.inquiry;

import com.dadap.common.Category;
import com.dadap.inquiry.InquiryViews.InquiryDetail;
import com.dadap.inquiry.InquiryViews.InquiryRow;
import com.dadap.inquiry.InquiryViews.PageView;
import com.dadap.inquiry.InquiryViews.Stats;
import jakarta.validation.Valid;
import java.util.Arrays;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 상담원 검수·발송 API (AGENT·ADMIN). 계약: docs/overview.md §6. */
@RestController
@RequestMapping("/api/admin/inquiries")
class AdminInquiryController {
    /** 미처리 = 답변 완료가 아닌 것(검토 대기 + 수동 분류 필요). 문의함 기본 필터. */
    static final String OPEN = "OPEN";
    private final InquiryService service;

    AdminInquiryController(InquiryService service) {
        this.service = service;
    }

    record CategoryRequest(@NotNull(message = "유형을 선택해 주세요") Category category) {}

    record AnswerRequest(@NotBlank(message = "답변 내용을 입력해 주세요")
                         @Size(max = 3000, message = "답변은 3000자 이하로 입력해 주세요") String answer) {}

    @GetMapping
    PageView<InquiryRow> list(@RequestParam(required = false) String status,
                              @RequestParam(required = false) Category category,
                              @RequestParam(required = false) String q,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size) {
        if (status != null && !status.equals(OPEN) && Arrays.stream(InquiryStatus.values()).noneMatch(s -> s.name().equals(status)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다");
        return service.search(status, category, q, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/stats")
    Stats stats() {
        return service.stats();
    }

    @GetMapping("/{id}")
    InquiryDetail detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PatchMapping("/{id}")
    InquiryDetail changeCategory(@PathVariable long id, @Valid @RequestBody CategoryRequest req) {
        return service.changeCategory(id, req.category());
    }

    @PostMapping("/{id}/redraft")
    InquiryDetail redraft(@PathVariable long id) {
        return service.redraft(id);
    }

    @PostMapping("/{id}/answer")
    InquiryDetail answer(Authentication auth, @PathVariable long id, @Valid @RequestBody AnswerRequest req) {
        return service.answer(id, auth.getName(), req.answer());
    }
}
