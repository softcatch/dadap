package com.dadap.repair;

import com.dadap.inquiry.Inquiry;
import com.dadap.inquiry.InquiryRepository;
import com.dadap.inquiry.InquiryStatus;
import com.dadap.repair.RepairViews.PartView;
import com.dadap.repair.RepairViews.RepairView;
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
    private final InquiryRepository inquiries;

    RepairService(RepairRepository repairs, PartRepository parts, InquiryRepository inquiries) {
        this.repairs = repairs;
        this.parts = parts;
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
