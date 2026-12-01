package com.dadap.inquiry;

import com.dadap.ai.AiResult;
import com.dadap.ai.AiService;
import com.dadap.ai.Citation;
import com.dadap.ai.Masked;
import com.dadap.ai.Masker;
import com.dadap.common.Category;
import com.dadap.inquiry.InquiryViews.InquiryDetail;
import com.dadap.inquiry.InquiryViews.InquiryRow;
import com.dadap.inquiry.InquiryViews.InquiryView;
import com.dadap.inquiry.InquiryViews.PageView;
import com.dadap.inquiry.InquiryViews.Stats;
import com.dadap.store.Product;
import com.dadap.store.ProductRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * F1~F3. 트랜잭션을 걸지 않는다 — AI 호출(수 초) 동안 DB 커넥션을 잡지 않으려고 각 save()가 자기 트랜잭션을 쓴다.
 * ponytail: 같은 문의를 상담원 둘이 동시에 수정하면 나중 저장이 이긴다. 동시 처리가 잦아지면 @Version 낙관적 락
 */
@Service
class InquiryService {
    private static final Logger log = LoggerFactory.getLogger(InquiryService.class);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final double MANUAL_THRESHOLD = 0.6;

    private final InquiryRepository repo;
    private final ProductRepository products;
    private final Masker masker;
    private final AiService ai;
    private final JsonMapper json;

    InquiryService(InquiryRepository repo, ProductRepository products, Masker masker, AiService ai, JsonMapper json) {
        this.repo = repo;
        this.products = products;
        this.masker = masker;
        this.ai = ai;
        this.json = json;
    }

    // ---- 고객 ----

    InquiryView create(String customer, long productId, String content) {
        Product product = products.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "없는 상품입니다"));
        Masked masked = masker.mask(content);
        Inquiry i = new Inquiry();
        i.customer = customer;
        i.product = product;
        i.storeId = product.store.id;
        i.content = masked.text();
        i.maskedCount = masked.count();
        analyze(i, null);
        return InquiryView.of(repo.save(i));
    }

    List<InquiryView> mine(String customer) {
        return repo.findByCustomerOrderByCreatedAtDesc(customer).stream().map(InquiryView::of).toList();
    }

    InquiryView mineOne(String customer, long id) {
        return InquiryView.of(owned(customer, id));
    }

    void rate(String customer, long id, boolean helpful) {
        Inquiry i = owned(customer, id);
        if (i.status != InquiryStatus.ANSWERED) throw conflict("답변이 완료된 문의만 평가할 수 있습니다");
        i.helpful = helpful;
        repo.save(i);
    }

    // ---- 상담원 ----

    PageView<InquiryRow> search(String status, Category category, String q, int page, int size) {
        String keyword = q == null || q.isBlank() ? null : q.strip();
        Page<Inquiry> p = repo.search(status, category == null ? null : category.name(),
                keyword, PageRequest.of(page, size));
        return new PageView<>(p.getContent().stream().map(InquiryRow::of).toList(), p.getTotalElements(), page, size);
    }

    Stats stats() {
        Instant today = LocalDate.now(SEOUL).atStartOfDay(SEOUL).toInstant();
        // ponytail: 오늘 답변 건을 메모리로 가져와 평균을 낸다. 하루 답변이 수만 건이면 DB 집계 쿼리로
        List<Inquiry> answered = repo.findByAnsweredAtGreaterThanEqual(today);
        Double avg = answered.isEmpty() ? null : Math.round(answered.stream()
                .mapToLong(i -> Duration.between(i.createdAt, i.answeredAt).toSeconds())
                .average().orElseThrow() / 60.0 * 10) / 10.0;
        return new Stats(repo.countByCreatedAtGreaterThanEqual(today),
                repo.countByStatusIn(Set.of(InquiryStatus.NEEDS_REVIEW, InquiryStatus.NEEDS_MANUAL)),
                answered.size(), avg);
    }

    InquiryDetail detail(long id) {
        return detail(find(id));
    }

    InquiryDetail changeCategory(long id, Category category) {
        Inquiry i = find(id);
        i.finalCategory = category;
        if (i.status == InquiryStatus.NEEDS_MANUAL) i.status = InquiryStatus.NEEDS_REVIEW;
        return detail(repo.save(i));
    }

    InquiryDetail redraft(long id) {
        Inquiry i = find(id);
        if (i.status == InquiryStatus.ANSWERED) throw conflict("이미 답변한 문의는 초안을 다시 만들 수 없습니다");
        // 상담원 확정 유형 > AI 이전 판단 > 고객 선택 순으로 힌트를 준다
        analyze(i, i.finalCategory != null ? i.finalCategory : i.aiCategory != null ? i.aiCategory : i.category);
        return detail(repo.save(i));
    }

    InquiryDetail answer(long id, String agent, String answer) {
        Inquiry i = find(id);
        if (i.status == InquiryStatus.ANSWERED) throw conflict("이미 답변한 문의입니다");
        i.status = InquiryStatus.ANSWERED;
        i.answer = answer;
        i.answeredBy = agent;
        i.answeredAt = Instant.now();
        return detail(repo.save(i));
    }

    // ---- 내부 ----

    /** AI 실패는 문의 저장을 막지 않는다 — 수동 분류로 넘긴다. */
    private void analyze(Inquiry i, Category hint) {
        try {
            AiResult r = ai.analyze(i.content, hint);
            i.aiCategory = r.category();
            i.confidence = r.confidence();
            i.draft = r.draft();
            i.citations = json.writeValueAsString(r.citations() == null ? List.of() : r.citations());
            i.aiModel = r.model();
            i.aiLatencyMs = r.latencyMs();
            i.status = r.confidence() < MANUAL_THRESHOLD ? InquiryStatus.NEEDS_MANUAL : InquiryStatus.NEEDS_REVIEW;
        } catch (RuntimeException e) {
            // 예외 메시지에는 LLM 요청·응답 본문이 섞일 수 있어 종류만 남긴다
            log.warn("AI 처리 실패 → 직접 작성 대기: {}", e.getClass().getSimpleName());
            i.draft = null;
            i.citations = null;
            i.status = InquiryStatus.NEEDS_MANUAL;
        }
    }

    private InquiryDetail detail(Inquiry i) {
        List<Citation> cs = i.citations == null ? List.of() : List.of(json.readValue(i.citations, Citation[].class));
        return InquiryDetail.of(i, cs);
    }

    private Inquiry find(long id) {
        return repo.findById(id).orElseThrow(InquiryService::notFound);
    }

    private Inquiry owned(String customer, long id) {
        return repo.findByIdAndCustomer(id, customer).orElseThrow(InquiryService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "문의를 찾을 수 없습니다");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
