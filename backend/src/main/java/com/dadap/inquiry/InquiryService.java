package com.dadap.inquiry;

import com.dadap.ai.AiResult;
import com.dadap.ai.AiService;
import com.dadap.ai.Citation;
import com.dadap.ai.Evidence;
import com.dadap.ai.EvidenceFinder;
import com.dadap.ai.Masked;
import com.dadap.ai.Masker;
import com.dadap.inquiry.InquiryViews.InquiryDetail;
import com.dadap.inquiry.InquiryViews.InquiryRow;
import com.dadap.inquiry.InquiryViews.InquiryView;
import com.dadap.inquiry.InquiryViews.PageView;
import com.dadap.inquiry.InquiryViews.Stats;
import com.dadap.order.CustomerOrder;
import com.dadap.order.OrderRepository;
import com.dadap.store.Product;
import com.dadap.store.ProductRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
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
 * 트랜잭션을 걸지 않는다 — AI 호출(수 초) 동안 DB 커넥션을 잡지 않으려고 각 save()가 자기 트랜잭션을 쓴다.
 * ponytail: 같은 문의를 상담원 둘이 동시에 수정하면 나중 저장이 이긴다. 동시 처리가 잦아지면 @Version 낙관적 락
 */
@Service
class InquiryService {
    private static final Logger log = LoggerFactory.getLogger(InquiryService.class);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final InquiryRepository repo;
    private final ProductRepository products;
    private final Masker masker;
    private final EvidenceFinder evidence;
    private final AiService ai;
    private final JsonMapper json;
    private final MeterRegistry meters;
    private final OrderRepository orders;

    InquiryService(InquiryRepository repo, ProductRepository products, Masker masker,
                   EvidenceFinder evidence, AiService ai, JsonMapper json,
                   MeterRegistry meters, OrderRepository orders) {
        this.repo = repo;
        this.products = products;
        this.masker = masker;
        this.evidence = evidence;
        this.ai = ai;
        this.json = json;
        this.meters = meters;
        this.orders = orders;
    }

    // ---- 고객 ----

    /** 구매 전 문의는 상품, 구매 후 문의는 본인 주문을 가리킨다. 남의 주문은 없는 것처럼 404. */
    InquiryView create(String customer, Long productId, Long orderId, String content) {
        if ((productId == null) == (orderId == null))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "상품 또는 주문 중 하나를 선택해 주세요");
        CustomerOrder order = orderId == null ? null : orders.findByIdAndCustomer(orderId, customer)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다"));
        Product product = order != null ? order.product : products.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "없는 상품입니다"));
        Masked masked = masker.mask(content);
        Inquiry i = new Inquiry();
        i.customer = customer;
        i.order = order;
        i.orderNo = order == null ? null : order.orderNo;
        i.product = product;
        i.storeId = product.store.id;
        i.content = masked.text();
        i.maskedCount = masked.count();
        draft(i);
        return InquiryView.of(repo.save(i));
    }

    List<InquiryView> mine(String customer) {
        return repo.findByCustomerOrderByCreatedAtDesc(customer).stream().map(InquiryView::of).toList();
    }

    InquiryView mineOne(String customer, long id) {
        return InquiryView.of(owned(customer, id));
    }

    // ---- 상담원 ----

    PageView<InquiryRow> search(String status, String q, int page, int size) {
        String keyword = q == null || q.isBlank() ? null : q.strip();
        Page<Inquiry> p = repo.search(status, keyword, PageRequest.of(page, size));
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

    InquiryDetail redraft(long id) {
        Inquiry i = find(id);
        if (i.status == InquiryStatus.ANSWERED) throw conflict("이미 답변한 문의는 초안을 다시 만들 수 없습니다");
        draft(i);
        return detail(repo.save(i));
    }

    InquiryDetail answer(long id, String agent, String answer) {
        Inquiry i = find(id);
        if (i.status == InquiryStatus.ANSWERED) throw conflict("이미 답변한 문의입니다");
        i.status = InquiryStatus.ANSWERED;
        i.answer = answer;
        i.answeredBy = agent;
        i.answeredAt = Instant.now();
        InquiryDetail d = detail(repo.save(i));
        meters.timer("dadap.confirm").record(Duration.between(i.createdAt, i.answeredAt));   // KPI 접수 → 확정
        return d;
    }

    // ---- 내부 ----

    /** AI 실패는 문의 저장을 막지 않는다 — 상담원이 직접 쓴다. */
    private void draft(Inquiry i) {
        long start = System.nanoTime();
        String result = "failure";
        try {
            String label = i.product == null ? "상품 미지정" : i.product.store.name + " " + i.product.model;
            var found = new ArrayList<>(evidence.find(i.product, i.content));
            found.addAll(pastAnswers(i.product));
            start = System.nanoTime();
            AiResult r = ai.draft(i.content, label, i.order == null ? null : i.order.facts(), found);
            i.draft = r.draft();
            i.citations = json.writeValueAsString(r.citations());
            i.aiModel = r.model();
            i.aiLatencyMs = r.latencyMs();
            i.status = InquiryStatus.NEEDS_REVIEW;
            result = "success";
        } catch (RuntimeException e) {
            // 예외 메시지에는 LLM 요청·응답 본문이 섞일 수 있어 종류만 남긴다
            log.warn("AI 처리 실패 → 직접 작성 대기: {}", e.getClass().getSimpleName());
            i.draft = null;
            i.citations = null;
            i.aiModel = null;
            i.aiLatencyMs = null;
            i.status = InquiryStatus.NEEDS_MANUAL;
        } finally {
            // KPI 초안 성공률·LLM 소요 시간
            meters.timer("dadap.draft", "result", result).record(Duration.ofNanos(System.nanoTime() - start));
        }
    }

    /** 같은 상품에 실제로 보낸 답변 중 최근 3건을 초안 근거로 쓴다. 전부 읽어 메모리에서 자른다(→ InquiryRepository 주석). */
    private List<Evidence> pastAnswers(Product p) {
        if (p == null) return List.of();
        return repo.findByProductIdAndStatus(p.id, InquiryStatus.ANSWERED).stream()
                .sorted(Comparator.comparing((Inquiry a) -> a.answeredAt).reversed())
                .limit(3)
                .map(a -> new Evidence(null, "같은 상품 과거 답변", LocalDate.ofInstant(a.answeredAt, SEOUL).toString(), a.answer, null, null, null))
                .toList();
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
