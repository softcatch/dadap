package com.dadap.inquiry;

import com.dadap.common.Category;
import com.dadap.store.Product;
import jakarta.persistence.*;
import java.time.Instant;

/** 계약: docs/overview.md §7. 필드 추가·변경은 메인 세션에 보고. 로직은 에이전트 A. */
@Entity
@Table(name = "inquiry", indexes = {
        @Index(name = "ix_inquiry_status_created", columnList = "status, createdAt"),
        @Index(name = "ix_inquiry_customer_created", columnList = "customer, createdAt")})
public class Inquiry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, length = 50) public String customer;
    @ManyToOne(fetch = FetchType.EAGER) @JoinColumn(name = "product_id") public Product product;   // null = 상품 연결 전 옛 문의
    public Long storeId;                                                          // 서버가 상품에서 채운다
    @Enumerated(EnumType.STRING) @Column(length = 20) public Category category;   // 고객이 고른 유형(옛 문의)
    @Column(length = 30) public String orderNo;
    @Lob @Column(nullable = false) public String content;                         // 마스킹된 본문만 저장
    public int maskedCount;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public InquiryStatus status;
    @Enumerated(EnumType.STRING) @Column(length = 20) public Category aiCategory;
    @Enumerated(EnumType.STRING) @Column(length = 20) public Category finalCategory;   // 상담원 확정 유형(null = 미확정)
    public Double confidence;
    @Lob public String draft;
    @Lob public String citations;                                                 // Citation[] JSON
    @Column(length = 50) public String aiModel;
    public Long aiLatencyMs;

    @Lob public String answer;
    @Column(length = 50) public String answeredBy;
    public Instant answeredAt;
    public Boolean helpful;
    @Column(nullable = false) public Instant createdAt = Instant.now();
}
