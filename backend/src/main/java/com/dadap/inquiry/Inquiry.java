package com.dadap.inquiry;

import com.dadap.order.CustomerOrder;
import com.dadap.store.Product;
import jakarta.persistence.*;
import java.time.Instant;

/** 고객 문의. 본문은 마스킹된 것만 저장한다. */
@Entity
@Table(name = "inquiry", indexes = {
        @Index(name = "ix_inquiry_status_created", columnList = "status, createdAt"),
        @Index(name = "ix_inquiry_customer_created", columnList = "customer, createdAt"),
        @Index(name = "ix_inquiry_product_answered", columnList = "product_id, status, answeredAt")})   // 같은 상품 최근 답변 (이슈 #1)
public class Inquiry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, length = 50) public String customer;
    @ManyToOne(fetch = FetchType.EAGER) @JoinColumn(name = "product_id") public Product product;   // null = 상품 연결 전 옛 문의
    @ManyToOne(fetch = FetchType.EAGER) @JoinColumn(name = "order_id") public CustomerOrder order;   // null = 구매 전 문의
    public Long storeId;                                                          // 서버가 상품에서 채운다
    @Column(length = 30) public String orderNo;
    @Lob @Column(nullable = false) public String content;                         // 마스킹된 본문만 저장
    public int maskedCount;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public InquiryStatus status;
    @Lob public String draft;
    @Lob public String citations;                                                 // Citation[] JSON
    @Column(length = 50) public String aiModel;
    public Long aiLatencyMs;

    @Lob public String answer;
    @Column(length = 50) public String answeredBy;
    public Instant answeredAt;
    @Column(nullable = false) public Instant createdAt = Instant.now();

    // 낙관적 락: 읽은 뒤 누가 먼저 바꿨으면 저장이 실패한다(동시 확정, 다시 만들기 중 확정). 기존 행은 0부터
    @Version @Column(nullable = false, columnDefinition = "number(19) default 0") public long version;
}
