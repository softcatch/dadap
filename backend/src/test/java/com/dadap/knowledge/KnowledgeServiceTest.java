package com.dadap.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dadap.ai.AiService;
import com.dadap.common.Category;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class KnowledgeServiceTest {

    private final KnowledgeDocRepository repo = mock(KnowledgeDocRepository.class);
    private final VectorStore vectorStore = mock(VectorStore.class);
    private final AiService ai = mock(AiService.class);
    private final KnowledgeService service = new KnowledgeService(repo, vectorStore, ai);

    @BeforeEach
    void giveId() {
        when(repo.saveAndFlush(any())).thenAnswer(inv -> {
            KnowledgeDoc d = inv.getArgument(0);
            d.id = 7L;
            return d;
        });
    }

    @SuppressWarnings("unchecked")
    private List<Document> registered(String text) {
        KnowledgeDoc doc = service.register("운영정책", Category.RETURN, null, text);
        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        assertThat(doc.chunkCount).isEqualTo(captor.getValue().size());
        return captor.getValue();
    }

    @Test
    @DisplayName("#·## 제목으로 섹션을 나누고, 출처 주석은 빼고, ###는 본문으로 둔다")
    void splitsBySection() {
        List<Document> chunks = registered("""
            # 다답몰 운영정책
            <!-- source: (가상) | fetched: 2026-11-27 -->
            소개 문단.

            ## 배송 — 출고 시점
            오후 2시 이전 주문은 당일 출고합니다.
            ### 예외
            주말은 다음 영업일.
            """);

        assertThat(chunks).extracting(Document::getText).containsExactly(
            "[운영정책 > 다답몰 운영정책]\n소개 문단.",
            "[운영정책 > 배송 — 출고 시점]\n오후 2시 이전 주문은 당일 출고합니다.\n### 예외\n주말은 다음 영업일.");
        assertThat(chunks).extracting(d -> d.getMetadata().get("section"))
            .containsExactly("다답몰 운영정책", "배송 — 출고 시점");
        assertThat(chunks.get(1).getMetadata())
            .containsAllEntriesOf(Map.of("docId", 7, "title", "운영정책", "url", "", "checkedOn", "2026-11-27"));
    }

    @Test
    @DisplayName("예시 문의는 metadata(임베딩용)에만 넣고 본문(초안 근거)에는 넣지 않는다")
    void questionsInMetadata() {
        when(ai.questions("[운영정책 > 환불]\n환급은 3영업일 이내.")).thenReturn("환불 언제 돼요?");
        Document d = registered("## 환불\n환급은 3영업일 이내.").get(0);
        assertThat(d.getMetadata()).containsEntry("questions", "환불 언제 돼요?");
        assertThat(d.getText()).doesNotContain("환불 언제");
    }

    @Test
    @DisplayName("예시 문의 생성이 실패해도 조각은 질문 없이 등록한다")
    void questionsFail() {
        when(ai.questions(anyString())).thenThrow(new IllegalStateException("x"));
        assertThat(registered("## 환불\n본문").get(0).getMetadata()).containsEntry("questions", "");
    }

    @Test
    @DisplayName("제목이 없으면 섹션 이름은 문서 제목")
    void defaultSection() {
        assertThat(registered("본문만 있는 문서").get(0).getMetadata().get("section")).isEqualTo("운영정책");
    }

    @Test
    @DisplayName("800자를 넘는 섹션은 문단 경계에서 나누고, 한 문단은 쪼개지 않는다")
    void splitsLongSection() {
        String p = "가".repeat(300);
        List<Document> chunks = registered("## 긴 섹션\n" + String.join("\n\n", p, p, p, p) + "\n\n## 한 문단\n" + "나".repeat(1000));

        assertThat(chunks).extracting(Document::getText)
            .containsExactly("[운영정책 > 긴 섹션]\n" + p + "\n\n" + p, "[운영정책 > 긴 섹션]\n" + p + "\n\n" + p, "[운영정책 > 한 문단]\n" + "나".repeat(1000));
        assertThat(chunks).extracting(d -> d.getMetadata().get("section"))
            .containsExactly("긴 섹션", "긴 섹션", "한 문단");
    }

    @Test
    @DisplayName("제목·주석만 있고 본문이 없으면 400, VectorStore는 호출하지 않는다")
    void noBody() {
        assertThatThrownBy(() -> service.register("t", null, null, "# 제목\n<!-- source: x -->\n## 빈 섹션\n"))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(vectorStore, never()).add(any());
    }

    @Test
    @DisplayName("삭제는 docId 필터로 조각을 지우고 문서도 지운다")
    void delete() {
        when(repo.existsById(7L)).thenReturn(true);
        service.delete(7L);
        verify(vectorStore).delete("docId == 7");
        verify(repo).deleteById(7L);
    }

    @Test
    @DisplayName("없는 문서를 삭제하면 404, 아무것도 지우지 않는다")
    void deleteMissing() {
        assertThatThrownBy(() -> service.delete(99L))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(vectorStore, never()).delete(anyString());
        verify(repo, never()).deleteById(any());
    }
}
