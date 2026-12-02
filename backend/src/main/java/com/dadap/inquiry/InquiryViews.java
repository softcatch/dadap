package com.dadap.inquiry;

import com.dadap.ai.Citation;
import com.dadap.store.Product;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** 응답 JSON. 필드명 = frontend/src/api.ts 타입. */
final class InquiryViews {
    private InquiryViews() {}

    private static String storeOf(Product p) {
        return p == null ? null : p.store.name;
    }

    private static String modelOf(Product p) {
        return p == null ? null : p.model;
    }

    /** 고객용. 상담원이 확정하기 전에는 초안은 물론 answer 필드도 내보내지 않는다. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record InquiryView(Long id, String storeName, String model, String orderNo, String content, InquiryStatus status,
                       String answer, Instant answeredAt, Instant createdAt) {
        static InquiryView of(Inquiry i) {
            return new InquiryView(i.id, storeOf(i.product), modelOf(i.product), i.orderNo, i.content, i.status, i.answer, i.answeredAt, i.createdAt);
        }
    }

    record InquiryRow(Long id, String storeName, String model, String orderNo, InquiryStatus status,
                      String contentPreview, String assignee, Instant createdAt) {
        static InquiryRow of(Inquiry i) {
            String preview = i.content.length() > 60 ? i.content.substring(0, 60) : i.content;
            // ponytail: 배정 기능이 없어 답변자를 담당으로 보여 준다. 배정이 생기면 assignee 컬럼 추가
            return new InquiryRow(i.id, storeOf(i.product), modelOf(i.product), i.orderNo, i.status, preview, i.answeredBy, i.createdAt);
        }
    }

    record InquiryDetail(Long id, String storeName, String model, String askItems, Long storeId, String orderNo, String content, InquiryStatus status,
                         String answer, Instant answeredAt, Instant createdAt,
                         String customer, int maskedCount, String draft,
                         List<Citation> citations, String aiModel, Long aiLatencyMs, String answeredBy,
                         LocalDate orderedOn, LocalDate deliveredOn, Integer daysSinceDelivery) {
        static InquiryDetail of(Inquiry i, List<Citation> citations) {
            return new InquiryDetail(i.id, storeOf(i.product), modelOf(i.product), i.product == null ? null : i.product.askItems, i.storeId, i.orderNo, i.content, i.status, i.answer, i.answeredAt,
                    i.createdAt, i.customer, i.maskedCount, i.draft, citations, i.aiModel,
                    i.aiLatencyMs, i.answeredBy, i.order == null ? null : i.order.orderedOn,
                    i.order == null ? null : i.order.deliveredOn, i.order == null ? null : i.order.daysSinceDelivery());
        }
    }

    record Stats(long receivedToday, long open, long answeredToday, Double avgFirstResponseMinutes) {}

    record PageView<T>(List<T> content, long totalElements, int page, int size) {}
}
