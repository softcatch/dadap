package com.dadap.store;

import jakarta.persistence.*;

@Entity
@Table(name = "product", uniqueConstraints = @UniqueConstraint(columnNames = {"store_id", "model"}))
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER) @JoinColumn(name = "store_id") public Store store;
    @Column(nullable = false, length = 100) public String model;
    @Column(length = 50) public String sku;                    // 네이버 상품번호(확인된 것만)
    @Column(length = 300) public String url;                   // 네이버 상품 화면(확인된 것만)
    @Column(length = 200) public String kind;                  // 품목
    @Column(length = 500) public String askItems;              // 상담원이 물어볼 항목. 근거가 아니므로 LLM에 주지 않는다
}
