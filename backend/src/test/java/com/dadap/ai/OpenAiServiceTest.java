package com.dadap.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dadap.ai.OpenAiService.Classification;
import com.dadap.ai.OpenAiService.Draft;
import com.dadap.common.Category;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.document.Document;

class OpenAiServiceTest {

    /** OracleVectorStore처럼 metadata 값을 JSON 텍스트로 넣는다(문자열은 따옴표 포함). */
    private static Document doc(int docId, String title, String section, String text, Double score) {
        return Document.builder().text(text).score(score)
            .metadata(Map.of("docId", docId, "title", "\"" + title + "\"", "section", "\"" + section + "\""))
            .build();
    }

    private final List<Document> docs = List.of(
        doc(1, "운영정책", "반품 기간", "수령 후 7일 이내 반품할 수 있습니다.", 0.91),
        doc(2, "전자상거래법", "제17조", "청약철회는 7일 이내.", null));

    @Test
    @DisplayName("근거 범위 밖 [n]은 본문에서 지우고 citations에는 인용된 번호만 남긴다")
    void dropsOutOfRange() {
        Draft d = OpenAiService.cite("안녕하세요. 반품은 7일 이내 가능합니다[1]. 배송비는 3천 원입니다[5]. 기타[0].", docs);

        assertThat(d.text()).isEqualTo("안녕하세요. 반품은 7일 이내 가능합니다[1]. 배송비는 3천 원입니다. 기타.");
        assertThat(d.citations()).singleElement().satisfies(c -> {
            assertThat(c.no()).isEqualTo(1);
            assertThat(c.docId()).isEqualTo(1L);
            assertThat(c.title()).isEqualTo("운영정책");
            assertThat(c.section()).isEqualTo("반품 기간");
            assertThat(c.snippet()).isEqualTo("수령 후 7일 이내 반품할 수 있습니다.");
            assertThat(c.score()).isEqualTo(0.91);
        });
    }

    @Test
    @DisplayName("같은 번호를 여러 번 인용해도 citations에는 한 번, 번호 순으로")
    void duplicates() {
        Draft d = OpenAiService.cite("가[2]. 나[1]. 다[2].", docs);
        assertThat(d.text()).isEqualTo("가[2]. 나[1]. 다[2].");
        assertThat(d.citations()).extracting(Citation::no).containsExactly(1, 2);
        assertThat(d.citations().get(1).score()).isZero();   // score 없으면 0
    }

    @Test
    @DisplayName("근거가 0건이면 [n]은 모두 지워지고 citations는 빈 배열")
    void noEvidence() {
        Draft d = OpenAiService.cite("확인 후 안내드리겠습니다[1].", List.of());
        assertThat(d.text()).isEqualTo("확인 후 안내드리겠습니다.");
        assertThat(d.citations()).isEmpty();
    }

    @Test
    @DisplayName("int 범위를 넘는 번호도 예외 없이 지운다")
    void hugeNumber() {
        assertThat(OpenAiService.cite("가[99999999999].", docs).text()).isEqualTo("가.");
    }

    @Test
    @DisplayName("snippet은 근거 본문 앞 120자까지")
    void snippetLimit() {
        Draft d = OpenAiService.cite("본문[1]", List.of(doc(3, "t", "s", "가".repeat(300), 0.5)));
        assertThat(d.citations().get(0).snippet()).isEqualTo("가".repeat(120));
    }

    @Test
    @DisplayName("확신도는 0~1로 자른다")
    void clampsConfidence() {
        assertThat(OpenAiService.checked(new Classification(Category.RETURN, 1.7)).confidence()).isEqualTo(1);
        assertThat(OpenAiService.checked(new Classification(Category.RETURN, -0.3)).confidence()).isEqualTo(0);
        assertThat(OpenAiService.checked(new Classification(Category.RETURN, 0.42)).confidence()).isEqualTo(0.42);
    }

    @Test
    @DisplayName("분류 결과가 비었거나 유형이 없으면 예외(호출 측이 NEEDS_MANUAL 처리)")
    void emptyClassification() {
        assertThatThrownBy(() -> OpenAiService.checked(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> OpenAiService.checked(new Classification(null, 0.9))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("LLM이 목록에 없는 유형을 내면 응답 변환 단계에서 예외")
    void unknownCategory() {
        var converter = new BeanOutputConverter<>(Classification.class);   // entity(Classification.class)가 쓰는 변환기
        assertThat(converter.convert("{\"category\":\"PAYMENT\",\"confidence\":0.8}"))
            .isEqualTo(new Classification(Category.PAYMENT, 0.8));
        assertThatThrownBy(() -> converter.convert("{\"category\":\"SHIPPING\",\"confidence\":0.8}"))
            .isInstanceOf(RuntimeException.class);
    }
}
