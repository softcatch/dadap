package com.dadap.repair;

import com.dadap.inquiry.Inquiry;
import com.dadap.inquiry.InquiryRepository;
import com.dadap.inquiry.InquiryStatus;
import com.dadap.repair.RepairViews.PartView;
import com.dadap.repair.RepairViews.RepairView;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RepairService {
    private final RepairRepository repairs;
    private final PartRepository parts;
    private final StockMovementRepository movements;
    private final InquiryRepository inquiries;

    RepairService(RepairRepository repairs, PartRepository parts, StockMovementRepository movements, InquiryRepository inquiries) {
        this.repairs = repairs;
        this.parts = parts;
        this.movements = movements;
        this.inquiries = inquiries;
    }

    /** 동시에 두 번 눌러도 inquiry_id UNIQUE가 막는다(→ 409). */
    @Transactional
    public RepairView receive(long inquiryId, long partId) {
        Inquiry i = inquiries.findById(inquiryId).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "문의를 찾을 수 없습니다"));
        if (i.status != InquiryStatus.ANSWERED) throw error(HttpStatus.CONFLICT, "답변을 확정한 문의만 수리로 접수할 수 있습니다");
        if (repairs.findByInquiryId(inquiryId).isPresent()) throw error(HttpStatus.CONFLICT, "이미 수리로 접수한 문의입니다");
        Part part = parts.findById(partId).filter(p -> p.store.id.equals(i.storeId))
                .orElseThrow(() -> error(HttpStatus.BAD_REQUEST, "이 스토어의 부품이 아닙니다"));
        Repair r = new Repair();
        r.inquiry = i;
        r.part = part;
        return RepairView.of(repairs.saveAndFlush(r));
    }

    /**
     * 완료 · 재고 1개 차감 · 사용 이력을 한 트랜잭션에 넣는다. 재고가 없으면 보류(WAITING_PART), 이미 완료면 아무것도 하지 않는다.
     * ponytail: 읽고-확인하고-쓰는 방식이라 순차 실행만 보장한다. 동시 완료는 U1에서 조건부 UPDATE로 바꾼다
     */
    @Transactional
    public RepairView complete(long repairId, String actor) {
        Repair r = repairs.findById(repairId).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "수리를 찾을 수 없습니다"));
        if (r.status == Repair.Status.COMPLETED) return RepairView.of(r);
        if (r.part.qty < 1) {
            r.status = Repair.Status.WAITING_PART;
            return RepairView.of(r);
        }
        r.part.qty -= 1;
        r.status = Repair.Status.COMPLETED;
        r.completedBy = actor;
        r.completedAt = Instant.now();
        movements.save(StockMovement.of(r.part, -1, r.id, null, actor));
        return RepairView.of(r);
    }

    /** 같은 requestId를 다시 보내면 더하지 않고 현재 재고를 돌려준다. 동시에 두 번 오면 UNIQUE가 막는다(→ 409). */
    @Transactional
    public PartView receipt(long partId, int qty, String requestId, String actor) {
        Part p = parts.findById(partId).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "부품을 찾을 수 없습니다"));
        var before = movements.findByRequestId(requestId);
        if (before.isPresent()) {
            if (before.get().part.id.equals(partId) && before.get().delta == qty) return PartView.of(p);
            throw error(HttpStatus.CONFLICT, "다른 입고에 쓴 요청 번호입니다");
        }
        // ponytail: 동시 입고·완료는 U1에서 조건부 UPDATE로 바꾼다
        p.qty += qty;
        movements.save(StockMovement.of(p, qty, null, requestId, actor));
        return PartView.of(p);
    }

    @Transactional(readOnly = true)
    public List<RepairView> list() {
        return repairs.findAllByOrderByCreatedAtAsc().stream().map(RepairView::of).toList();
    }

    @Transactional(readOnly = true)
    public List<PartView> parts() {
        return parts.findAll().stream().map(PartView::of)
                .sorted(Comparator.comparing(PartView::storeName).thenComparing(PartView::name)).toList();
    }

    static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
