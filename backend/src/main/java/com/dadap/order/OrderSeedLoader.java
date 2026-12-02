package com.dadap.order;

import com.dadap.store.Product;
import com.dadap.store.ProductRepository;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 시드 고객마다 가상 주문을 넣는다(처음 한 번). 날짜는 넣는 날 기준이라 경과일이 늘 의미 있게 보인다. */
@Component
@Order(2)   // 상품(StoreSeedLoader) 다음
class OrderSeedLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(OrderSeedLoader.class);

    // 고객, 스토어, 모델, 주문 며칠 전, 수령 며칠 전(-1 = 배송 중)
    private static final Object[][] SEED = {
        {"customer1", "루메나", "FAN STAND 3Z", 12, 10},          // 반품 7일은 지났고 14일은 남음
        {"customer1", "쿠쿠전자", "CRP-JHP0610FG", 245, 243},
        {"customer1", "삼성전자", "갤럭시 S25", 5, 3},
        {"customer1", "한국엡손", "L3210", 2, 1},
        {"customer2", "소니코리아", "WH-1000XM4", 1, -1},   // customer2는 문의 없이 배송 중 주문 하나만: 남의 문의가 안 보이는 것을 빈 화면으로
    };

    private final OrderRepository orders;
    private final ProductRepository products;

    OrderSeedLoader(OrderRepository orders, ProductRepository products) {
        this.orders = orders;
        this.products = products;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (orders.count() > 0) return;
        LocalDate today = LocalDate.now(CustomerOrder.KST);
        int n = 0;
        for (Object[] s : SEED) {
            Product p = products.findAll().stream()
                    .filter(x -> x.store.name.equals(s[1]) && x.model.equals(s[2])).findFirst().orElse(null);
            if (p == null) continue;   // 그 스토어 문서가 없는 환경(테스트 자료 등)
            CustomerOrder o = new CustomerOrder();
            o.customer = (String) s[0];
            o.product = p;
            o.orderedOn = today.minusDays((int) s[3]);
            o.deliveredOn = (int) s[4] < 0 ? null : today.minusDays((int) s[4]);
            o.orderNo = o.orderedOn.toString().replace("-", "") + "-" + (101 + n++);
            orders.save(o);
        }
        log.info("가상 주문 {}건 등록", n);
    }
}
