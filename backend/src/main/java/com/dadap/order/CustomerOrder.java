package com.dadap.order;

import com.dadap.store.Product;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** 고객의 주문(가상). 구매 후 문의는 주문을 가리키고, 상품·주문일·수령일은 여기서 가져온다. */
@Entity
@Table(name = "customer_order", indexes = @Index(name = "ix_order_customer", columnList = "customer, orderedOn"))
public class CustomerOrder {
    static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 30) public String orderNo;
    @Column(nullable = false, length = 50) public String customer;
    @ManyToOne(optional = false, fetch = FetchType.EAGER) @JoinColumn(name = "product_id") public Product product;
    @Column(nullable = false) public LocalDate orderedOn;
    public LocalDate deliveredOn;                                   // null = 배송 중

    /** 수령 후 지난 날짜(수령일 = 0일). 배송 중이면 null. */
    public Integer daysSinceDelivery() {
        return deliveredOn == null ? null : (int) ChronoUnit.DAYS.between(deliveredOn, LocalDate.now(KST));
    }

    /** LLM에 줄 주문 사실. 개인정보(이름·연락처·주소)는 넣지 않는다. */
    public String facts() {
        return "주문일 " + orderedOn + (deliveredOn == null ? " · 배송 중(미수령)" : " · 수령일 " + deliveredOn + " · 수령 후 " + daysSinceDelivery() + "일");
    }
}
