package com.dadap.store;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;

/** 답변 근거 한 조각 = 문서의 표 한 행(또는 글 한 문단). 문서에서 사라지면 지우지 않고 active=false. */
@Entity
@Table(name = "policy")
public class Policy {
    /** 구매처. 네이버 문의에는 공식몰 조건을 쓰지 않는다. */
    public enum Channel { NAVER, OFFICIAL_MALL, MAKER, ANY }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "store_id") public Store store;   // null = 네이버 공통
    @Column(nullable = false, unique = true, length = 100) public String code;
    @Column(nullable = false, length = 200) public String topic;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public Channel channel;
    @Column(length = 100) public String variant;
    public boolean appliesAll;                                                              // 스토어 전체 상품
    @Column(nullable = false, length = 1300) public String text;                            // 한글 1300자 ≤ 4000바이트
    @ManyToOne(optional = false, fetch = FetchType.EAGER) @JoinColumn(name = "source_id") public Source source;
    @Column(nullable = false, length = 64) public String hash;
    public boolean active = true;

    @ManyToMany
    @JoinTable(name = "policy_product", joinColumns = @JoinColumn(name = "policy_id"), inverseJoinColumns = @JoinColumn(name = "product_id"))
    public Set<Product> products = new HashSet<>();
}
