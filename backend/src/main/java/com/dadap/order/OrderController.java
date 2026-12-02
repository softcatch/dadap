package com.dadap.order;

import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 로그인한 고객 본인의 주문만. 구매 후 문의는 여기서 시작한다. */
@RestController
@RequestMapping("/api/orders")
class OrderController {
    private final OrderRepository orders;

    OrderController(OrderRepository orders) {
        this.orders = orders;
    }

    record OrderView(Long id, String orderNo, Long productId, String storeName, String model, String url,
                     LocalDate orderedOn, LocalDate deliveredOn, Integer daysSinceDelivery) {}

    @GetMapping("/mine")
    List<OrderView> mine(Authentication auth) {
        return orders.findByCustomerOrderByOrderedOnDescIdDesc(auth.getName()).stream()
                .map(o -> new OrderView(o.id, o.orderNo, o.product.id, o.product.store.name, o.product.model, o.product.url,
                        o.orderedOn, o.deliveredOn, o.daysSinceDelivery())).toList();
    }
}
