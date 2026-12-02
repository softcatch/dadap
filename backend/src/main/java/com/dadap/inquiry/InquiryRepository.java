package com.dadap.inquiry;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

    List<Inquiry> findByCustomerOrderByCreatedAtDesc(String customer);

    Optional<Inquiry> findByIdAndCustomer(Long id, String customer);

    // status='OPEN'은 미처리(검토 대기 + 직접 작성 대기) — 답변 완료가 아닌 것 전부.
    // 네이티브 쿼리: content가 CLOB이라 HQL lower()가 거부된다. 정렬은 여기서 고정(오래된 순).
    // ponytail: 본문 LIKE '%q%'는 인덱스를 못 탄다. 문의가 수십만 건이 되면 Oracle Text 색인으로 교체
    @Query(nativeQuery = true, value = """
            select * from inquiry
            where (:status is null or status = :status or (:status = 'OPEN' and status <> 'ANSWERED'))
              and (:q is null or lower(content) like '%' || lower(:q) || '%' or order_no like '%' || :q || '%')
            order by created_at, id""", countQuery = """
            select count(*) from inquiry
            where (:status is null or status = :status or (:status = 'OPEN' and status <> 'ANSWERED'))
              and (:q is null or lower(content) like '%' || lower(:q) || '%' or order_no like '%' || :q || '%')""")
    Page<Inquiry> search(String status, String q, Pageable pageable);

    // ponytail: 부하 재현용으로 일부러 순진하게 둔다 — product_id 인덱스 없음(full scan) + 그 상품의 답변을 전부 엔티티로 로딩.
    // 3년치(약 110만 건)가 쌓이면 무너지는지 k6로 확인한 뒤 인덱스 + 최근 N건 조회로 고친다
    List<Inquiry> findByProductIdAndStatus(Long productId, InquiryStatus status);

    long countByCreatedAtGreaterThanEqual(Instant from);

    long countByStatusIn(Collection<InquiryStatus> statuses);

    List<Inquiry> findByAnsweredAtGreaterThanEqual(Instant from);
}
