package com.dadap.repair;

import static org.assertj.core.api.Assertions.assertThat;

import com.dadap.inquiry.InquiryTestBase;
import com.dadap.store.Store;
import com.dadap.store.StoreRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PartSeedTest extends InquiryTestBase {
    @Autowired PartSeedLoader loader;
    @Autowired StoreRepository stores;

    @AfterEach
    void cleanUp() {
        clean();
        stores.findByCode("lumena").ifPresent(stores::delete);
    }

    @Test
    @DisplayName("D1: 없는 부품만 넣고, 다시 시작해도 재고를 되돌리지 않으며, 현재고 = 이력 합계")
    void seedsOnlyMissing() {
        Store s = new Store();
        s.code = "lumena";
        s.name = "루메나";
        stores.save(s);
        loader.run(null);
        Part wing = parts.findAll().stream().filter(p -> p.qty == 10).findFirst().orElseThrow();
        wing.qty = 4;
        parts.save(wing);
        movements.save(StockMovement.of(wing, -6, null, "used", "test"));
        loader.run(null);
        assertThat(parts.findAll()).hasSize(2).allSatisfy(p -> assertThat(p.qty).isEqualTo(
                movements.findAll().stream().filter(m -> m.part.id.equals(p.id)).mapToInt(m -> m.delta).sum()));
        assertThat(parts.findById(wing.id).orElseThrow().qty).isEqualTo(4);
    }
}
