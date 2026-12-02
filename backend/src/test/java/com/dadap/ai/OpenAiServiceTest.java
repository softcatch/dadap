package com.dadap.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.dadap.ai.OpenAiService.Draft;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OpenAiServiceTest {

    private static Evidence ev(String code, String title, String section, String text) {
        return new Evidence(code, title, section, text, "https://x", "화면", "2026-12-01");
    }

    private final List<Evidence> docs = List.of(
        ev("P7", "운영정책", "반품 기간", "수령 후 7일 이내 반품할 수 있습니다."),
        ev(null, "전자상거래법", "제17조", "청약철회는 7일 이내."));

    @Test
    @DisplayName("근거 범위 밖 [n]은 본문에서 지우고 citations에는 인용된 번호만 남긴다")
    void dropsOutOfRange() {
        Draft d = OpenAiService.cite("안녕하세요. 반품은 7일 이내 가능합니다[1]. 배송비는 3천 원입니다[5]. 기타[0].", docs);

        assertThat(d.text()).isEqualTo("안녕하세요. 반품은 7일 이내 가능합니다[1]. 배송비는 3천 원입니다. 기타.");
        assertThat(d.citations()).singleElement().satisfies(c -> {
            assertThat(c.no()).isEqualTo(1);
            assertThat(c.code()).isEqualTo("P7");
            assertThat(c.url()).isEqualTo("https://x");
            assertThat(c.checkedOn()).isEqualTo("2026-12-01");
            assertThat(c.title()).isEqualTo("운영정책");
            assertThat(c.section()).isEqualTo("반품 기간");
            assertThat(c.snippet()).isEqualTo("수령 후 7일 이내 반품할 수 있습니다.");
        });
    }

    @Test
    @DisplayName("같은 번호를 여러 번 인용해도 citations에는 한 번, 번호 순으로")
    void duplicates() {
        Draft d = OpenAiService.cite("가[2]. 나[1]. 다[2].", docs);
        assertThat(d.text()).isEqualTo("가[2]. 나[1]. 다[2].");
        assertThat(d.citations()).extracting(Citation::no).containsExactly(1, 2);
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
    @DisplayName("snippet은 근거 본문 앞 200자까지, 잘리면 …. 펼치기용 text는 청크 전체")
    void snippetLimit() {
        Draft d = OpenAiService.cite("본문[1]", List.of(ev("c", "t", "s", "가".repeat(300))));
        assertThat(d.citations().get(0).snippet()).isEqualTo("가".repeat(200) + "…");
        assertThat(d.citations().get(0).text()).isEqualTo("가".repeat(300));
    }
}
