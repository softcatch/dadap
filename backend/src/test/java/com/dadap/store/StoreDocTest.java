package com.dadap.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dadap.store.Policy.Channel;
import com.dadap.store.StoreDoc.PolicyRow;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StoreDocTest {

    @Test
    @DisplayName("실제 문서: 스토어 20곳 · 상품 200개 · 정책은 1행 1조각, 1300자 이하, 출처·확인일 있음")
    void realDocs() throws Exception {
        // 스토어 문서는 원격에 올리지 않는다(로컬 전용). 없는 환경에서는 건너뛴다
        Assumptions.assumeTrue(java.nio.file.Files.isDirectory(Path.of("../knowledge/stores")), "knowledge/stores 없음(로컬 전용 자료)");
        var docs = StoreSeedLoader.read(Path.of("../knowledge/stores"));
        assertThat(docs.stores()).hasSize(20).allSatisfy(d -> {
            assertThat(d.products()).hasSize(10);
            assertThat(new HashSet<>(d.products().stream().map(StoreDoc.ProductRow::model).toList())).hasSize(10);
        });
        Map<String, PolicyRow> p = docs.policies().stream().map(StoreSeedLoader.Entry::row).collect(Collectors.toMap(PolicyRow::code, r -> r));
        assertThat(p.values()).allSatisfy(r -> {
            assertThat(r.text()).hasSizeBetween(1, 1300);
            assertThat(r.source().url()).startsWith("http");
            assertThat(r.source().checkedOn()).isNotNull();
        });
        assertThat(p.get("P7").models()).containsExactly("FAN STAND 3Z");
        assertThat(p.get("P8").models()).containsExactly("FAN STAND 3Z");
        assertThat(p.get("CU-WARRANTY").models()).containsExactlyInAnyOrder("CRP-LHTR0610FW", "CRP-JHP0610FG");
        assertThat(p.get("CU-JHP-ORDER").channel()).isEqualTo(Channel.OFFICIAL_MALL);
        assertThat(p.get("LG-MX-BT").variant()).isEqualTo("Bluetooth 에디션");
        assertThat(p.get("LUMENA-FAN-STAND-3Z-4-1").source().checkedOn()).isEqualTo("2026-12-01");   // 게시일 2024-02-26이 아니다
        assertThat(p.get("NP-RETURN").models()).isEmpty();
        assertThat(p.values()).noneMatch(r -> StoreDoc.UNVERIFIED.contains(r.topic()));
        assertThat(docs.pageOf("8472530106")).isEqualTo("https://brand.naver.com/lumena/products/8472530106");   // 보충 문서의 상품 화면
        assertThat(docs.pageOf(null)).isNull();
        assertThat(p.get("DELL-NAVER-13735012826").text()).contains("P714265", "교환 운임: 12,000원");   // 대체 판매처 상세
    }

    @Test
    @DisplayName("칸 수가 다른 표 · 없는 모델 · 없는 출처는 등록하지 않는다")
    void broken() {
        assertThatThrownBy(() -> StoreDoc.parse("x", "# x\n\n| a | b |\n| --- | --- |\n| 1 |\n")).hasMessageContaining("칸 수");
        assertThatThrownBy(() -> StoreDoc.parse("x", doc("| X-1 | 없는것 | 보증 | 내용 | 1 |"))).hasMessageContaining("없는 모델");
        assertThatThrownBy(() -> StoreDoc.parse("x", doc("| X-1 | M1 | 보증 | 내용 | 9 |"))).hasMessageContaining("없는 출처");
        assertThatThrownBy(() -> StoreDoc.parse("x", doc("| X-1 | 두 모델 | 보증 | 내용 | 1 |"))).hasMessageContaining("두 모델");
    }

    private static String doc(String row) {
        return """
            # x
            ## x 모델 1개

            | 모델명 또는 모델 코드 | 품목 | 문의 시 확인할 항목 | 모델 출처 | 네이버 상품 확인 |
            | --- | --- | --- | --- | --- |
            | M1 | k | a | 1 | 확인 대기 |

            ### 확인한 출처

            | 번호 | 화면 이름 | 확인일 | 출처 URL |
            | --- | --- | --- | --- |
            | 1 | 화면 | 2026-12-01 | https://x.example |

            ## 기존 확인 모델의 상세 정책

            | code | 모델 | 적용 범위 | 상담 근거 | 출처 |
            | --- | --- | --- | --- | --- |
            """ + row + "\n";
    }
}
