package com.dadap.inquiry;

import com.dadap.ai.Citation;
import com.dadap.common.Category;
import com.dadap.store.Product;
import java.time.Instant;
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

    record InquiryView(Long id, String storeName, String model, Category category, String orderNo, String content, InquiryStatus status,
                       String answer, Instant answeredAt, Boolean helpful, Instant createdAt) {
        static InquiryView of(Inquiry i) {
            return new InquiryView(i.id, storeOf(i.product), modelOf(i.product), i.category, i.orderNo, i.content, i.status, i.answer, i.answeredAt, i.helpful, i.createdAt);
        }
    }

    record InquiryRow(Long id, String storeName, String model, InquiryStatus status, Category aiCategory, Category finalCategory, Double confidence,
                      String contentPreview, String assignee, Instant createdAt) {
        static InquiryRow of(Inquiry i) {
            String preview = i.content.length() > 60 ? i.content.substring(0, 60) : i.content;
            // ponytail: 배정 기능이 없어 답변자를 담당으로 보여 준다. 배정이 생기면 assignee 컬럼 추가
            return new InquiryRow(i.id, storeOf(i.product), modelOf(i.product), i.status, i.aiCategory, i.finalCategory, i.confidence, preview, i.answeredBy, i.createdAt);
        }
    }

    record InquiryDetail(Long id, String storeName, String model, String askItems, Category category, String orderNo, String content, InquiryStatus status,
                         String answer, Instant answeredAt, Boolean helpful, Instant createdAt,
                         String customer, Category aiCategory, Category finalCategory, Double confidence, int maskedCount, String draft,
                         List<Citation> citations, String aiModel, Long aiLatencyMs, String answeredBy) {
        static InquiryDetail of(Inquiry i, List<Citation> citations) {
            return new InquiryDetail(i.id, storeOf(i.product), modelOf(i.product), i.product == null ? null : i.product.askItems, i.category, i.orderNo, i.content, i.status, i.answer, i.answeredAt, i.helpful,
                    i.createdAt, i.customer, i.aiCategory, i.finalCategory, i.confidence, i.maskedCount, i.draft, citations, i.aiModel,
                    i.aiLatencyMs, i.answeredBy);
        }
    }

    record Stats(long receivedToday, long open, long answeredToday, Double avgFirstResponseMinutes) {}

    record PageView<T>(List<T> content, long totalElements, int page, int size) {}
}
