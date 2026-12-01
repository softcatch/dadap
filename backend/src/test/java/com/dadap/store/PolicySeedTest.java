package com.dadap.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dadap.support.IntegrationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

class PolicySeedTest extends IntegrationTest {
    private static final Path FIXTURE = Path.of("src/test/resources/knowledge/stores");

    @Autowired StoreSeedLoader loader;
    @Autowired ProductRepository products;
    @Autowired PolicyRepository policies;
    @TempDir Path dir;

    @AfterEach
    void restore() throws Exception {
        loader.load(FIXTURE);
    }

    private List<String> codes(String model) {
        Product p = products.findAll().stream().filter(x -> x.model.equals(model)).findFirst().orElseThrow();
        return policies.findForNaverOrder(p).stream().map(x -> x.code).toList();
    }

    @Test
    @DisplayName("상품·스토어 공통·네이버 공통만 모두 나온다. 비슷한 모델과 다른 스토어는 섞이지 않는다")
    void onlyThisProduct() {
        assertThat(codes("FAN 1")).containsExactlyInAnyOrder("P7", "P8", "AL-FAN1-POT", "AL-WARRANTY", "ALPHA-NAVER-10000001", "ALPHA-NAVER-NOTE-1",
                "ALPHA-SUPPORT", "NP-RETURN");
        assertThat(codes("HEATER 2")).containsExactlyInAnyOrder("ALPHA-SUPPORT", "NP-RETURN");
        assertThat(codes("COOKER 9")).containsExactly("NP-RETURN");
    }

    @Test
    @DisplayName("네이버 문의에는 공식몰 조건이 나오지 않는다")
    void noOfficialMall() {
        assertThat(codes("FAN 1 Pro")).contains("AL-PRO-LITE", "AL-WARRANTY").doesNotContain("AL-PRO-MALL");
    }

    @Test
    @DisplayName("다시 읽으면 그대로, 바뀐 행만 변경, 사라진 행은 지우지 않고 사용 중지")
    void syncByHash() throws Exception {
        assertThat(loader.load(FIXTURE)).satisfies(r -> {
            assertThat(r.added() + r.changed() + r.retired()).isZero();
            assertThat(r.same()).isEqualTo(10);
        });
        for (Path f : Files.list(FIXTURE).toList()) Files.copy(f, dir.resolve(f.getFileName()));
        Path a = dir.resolve("alpha.md");
        Files.writeString(a, Files.readString(a).replace("구입일 기준 1년이다.", "구입일 기준 2년이다.").replaceAll("(?m)^\\| AL-PRO-LITE.*\\n", ""));
        assertThat(loader.load(dir)).isEqualTo(new StoreSeedLoader.Result(0, 1, 8, 1));
        assertThat(codes("FAN 1 Pro")).doesNotContain("AL-PRO-LITE");
        assertThat(policies.findAll()).anySatisfy(p -> {
            assertThat(p.code).isEqualTo("AL-PRO-LITE");
            assertThat(p.active).isFalse();
        });
    }

    @Test
    @DisplayName("문서 하나가 잘못되면 아무것도 바꾸지 않는다")
    void allOrNothing() throws Exception {
        for (Path f : Files.list(FIXTURE).toList()) Files.copy(f, dir.resolve(f.getFileName()));
        Files.writeString(dir.resolve("beta.md"), "# 베타\n\n| 모델명 또는 모델 코드 | 품목 |\n| --- | --- |\n| 하나 |\n");
        Path a = dir.resolve("alpha.md");
        Files.writeString(a, Files.readString(a).replace("구입일 기준 1년이다.", "구입일 기준 9년이다."));
        assertThatThrownBy(() -> loader.load(dir)).hasMessageContaining("beta.md");
        assertThat(policies.findAll()).noneMatch(p -> p.text.contains("9년"));
    }
}
