package com.dadap.repair;

import com.dadap.store.StoreRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 시연용 가상 부품. 처음 재고도 입고 이력으로 넣어 "현재고 = 이력 합계"가 처음부터 맞게 한다. */
@Component
@Order(2)   // 스토어 등록 다음
public class PartSeedLoader implements ApplicationRunner {
    private final StoreRepository stores;
    private final PartRepository parts;
    private final StockMovementRepository movements;

    public PartSeedLoader(StoreRepository stores, PartRepository parts, StockMovementRepository movements) {
        this.stores = stores;
        this.parts = parts;
        this.movements = movements;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (parts.count() > 0) return;
        seed("lumena", "FAN STAND 3Z 날개 (가상)", 10);
        seed("cuckoo", "6인용 내솥 (가상)", 5);
    }

    private void seed(String storeCode, String name, int qty) {
        stores.findByCode(storeCode).ifPresent(store -> {
            Part p = new Part();
            p.store = store;
            p.name = name;
            p.qty = qty;
            parts.save(p);
            movements.save(StockMovement.of(p, qty, null, "seed-" + storeCode, "system"));
        });
    }
}
