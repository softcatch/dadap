package com.dadap.inquiry;

import com.dadap.common.Category;
import com.dadap.inquiry.InquiryViews.InquiryView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** 고객 문의 API (CUSTOMER, 본인 문의만). 계약: docs/overview.md §6. */
@RestController
@RequestMapping("/api/inquiries")
class InquiryController {
    private final InquiryService service;

    InquiryController(InquiryService service) {
        this.service = service;
    }

    record CreateRequest(Category category,
                         @Size(max = 30, message = "주문번호는 30자 이하로 입력해 주세요") String orderNo,
                         @NotBlank(message = "문의 내용을 입력해 주세요")
                         @Size(max = 2000, message = "문의 내용은 2000자 이하로 입력해 주세요") String content) {}

    record RatingRequest(@NotNull(message = "평가 값(helpful)이 필요합니다") Boolean helpful) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    InquiryView create(Authentication auth, @Valid @RequestBody CreateRequest req) {
        return service.create(auth.getName(), req.category(), req.orderNo(), req.content());
    }

    @GetMapping("/mine")
    List<InquiryView> mine(Authentication auth) {
        return service.mine(auth.getName());
    }

    @GetMapping("/{id}")
    InquiryView one(Authentication auth, @PathVariable long id) {
        return service.mineOne(auth.getName(), id);
    }

    @PostMapping("/{id}/rating")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rate(Authentication auth, @PathVariable long id, @Valid @RequestBody RatingRequest req) {
        service.rate(auth.getName(), id, req.helpful());
    }
}
