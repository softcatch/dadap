package com.dadap.knowledge;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.dadap.common.Category;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class KnowledgeControllerTest {

    private final KnowledgeService service = mock(KnowledgeService.class);
    private final KnowledgeController controller = new KnowledgeController(service);

    private static MockMultipartFile file(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, "text/plain", bytes);
    }

    private void assertBadRequest(MockMultipartFile f) {
        assertThatThrownBy(() -> controller.upload(f, "제목", null, null))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                e -> org.assertj.core.api.Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(service, never()).register(anyString(), any(), any(), anyString());
    }

    @ParameterizedTest
    @DisplayName(".md·.txt(대소문자 무관)는 제목·출처를 다듬어 등록한다")
    @ValueSource(strings = {"a.md", "b.txt", "C.MD"})
    void accepts(String name) throws Exception {
        controller.upload(file(name, "본문".getBytes(StandardCharsets.UTF_8)), "  제목  ", Category.ETC, " ");
        verify(service).register("제목", Category.ETC, null, "본문");
    }

    @ParameterizedTest
    @DisplayName(".md·.txt가 아니면 400")
    @ValueSource(strings = {"a.pdf", "a.md.exe", ""})
    void rejectsExtension(String name) {
        assertBadRequest(file(name, "본문".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    @DisplayName("빈(공백뿐인) 파일은 400")
    void rejectsBlank() {
        assertBadRequest(file("a.md", " \n\n ".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    @DisplayName("1MB 초과는 400, 딱 1MB는 통과")
    void rejectsOver1MB() throws Exception {
        assertBadRequest(file("a.md", "가".repeat(1024 * 1024).getBytes(StandardCharsets.UTF_8)));
        controller.upload(file("a.md", "a".repeat(1024 * 1024).getBytes(StandardCharsets.UTF_8)), "제목", null, null);
        verify(service).register(anyString(), any(), any(), anyString());
    }
}
