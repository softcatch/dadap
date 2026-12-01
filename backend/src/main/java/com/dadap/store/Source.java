package com.dadap.store;

import jakarta.persistence.*;
import java.time.LocalDate;

/** 정책의 출처 화면. 같은 화면은 한 번만 저장한다. */
@Entity
@Table(name = "source")
public class Source {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "store_id") public Store store;   // null = 네이버 공통
    @Column(length = 50) public String ref;                                                // 문서 안의 출처 번호
    @Column(nullable = false, length = 300) public String screen;
    @Column(nullable = false) public LocalDate checkedOn;
    @Column(nullable = false, length = 500) public String url;
}
