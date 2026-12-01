package com.dadap.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StoreDocTest {

    @Test
    @DisplayName("실제 문서: 스토어 20곳 · 상품 200개, 스토어 안에서 모델 중복 없음")
    void realDocs() throws Exception {
        List<StoreDoc> docs = StoreSeedLoader.read(Path.of("../knowledge/stores"));
        assertThat(docs).hasSize(20);
        assertThat(docs).allSatisfy(d -> {
            assertThat(d.products()).hasSize(10);
            assertThat(new HashSet<>(d.products().stream().map(StoreDoc.ProductRow::model).toList())).hasSize(10);
        });
        StoreDoc lumena = docs.stream().filter(d -> d.code().equals("lumena")).findFirst().orElseThrow();
        assertThat(lumena.name()).isEqualTo("루메나");
        assertThat(lumena.products()).anySatisfy(p -> {
            assertThat(p.model()).isEqualTo("FAN STAND 3Z");
            assertThat(p.sku()).isEqualTo("8472530106");
        });
    }

    @Test
    @DisplayName("칸 수가 다른 표는 등록하지 않는다")
    void brokenTable() {
        assertThatThrownBy(() -> StoreDoc.parse("x", "# x\n\n| a | b |\n| --- | --- |\n| 1 |\n"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("칸 수");
    }
}
